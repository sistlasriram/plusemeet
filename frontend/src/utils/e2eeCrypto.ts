import { phase5Api } from '../api/phase5Api';

const DB_NAME = 'pulsemeet_e2ee_v1';
const STORE_NAME = 'keys';
const PBKDF2_ITERATIONS = 250000;

interface EncryptedBackupEnvelope {
  v: number;
  kdf: string;
  iterations: number;
  saltB64: string;
  ivB64: string;
  ciphertextB64: string;
}

function openKeyDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1);
    req.onupgradeneeded = () => {
      if (!req.result.objectStoreNames.contains(STORE_NAME)) {
        req.result.createObjectStore(STORE_NAME);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function idbGet<T>(key: string): Promise<T | undefined> {
  const db = await openKeyDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readonly');
    const req = tx.objectStore(STORE_NAME).get(key);
    req.onsuccess = () => resolve(req.result as T | undefined);
    req.onerror = () => reject(req.error);
  });
}

async function idbPut(key: string, value: unknown): Promise<void> {
  const db = await openKeyDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, 'readwrite');
    const req = tx.objectStore(STORE_NAME).put(value, key);
    req.onsuccess = () => resolve();
    req.onerror = () => reject(req.error);
  });
}

function toBase64(buf: ArrayBuffer | Uint8Array): string {
  const bytes = buf instanceof Uint8Array ? buf : new Uint8Array(buf);
  let binary = '';
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function fromBase64(b64: string): Uint8Array {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

async function derivePassphraseAesKey(
  passphrase: string,
  salt: Uint8Array,
  iterations: number,
  usages: KeyUsage[]
): Promise<CryptoKey> {
  const keyMaterial = await window.crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(passphrase),
    'PBKDF2',
    false,
    ['deriveKey']
  );
  return window.crypto.subtle.deriveKey(
    {
      name: 'PBKDF2',
      salt: salt.buffer as ArrayBuffer,
      iterations,
      hash: 'SHA-256',
    },
    keyMaterial,
    { name: 'AES-GCM', length: 256 },
    false,
    usages
  );
}

export async function canExportLocalE2eeKey(userId: string): Promise<boolean> {
  if (typeof window === 'undefined' || !window.indexedDB) {
    return false;
  }
  const pair = await idbGet<CryptoKeyPair>(userId).catch(() => undefined);
  return Boolean(pair?.privateKey?.extractable);
}

export async function ensureE2eeKeyPair(userId: string): Promise<string | null> {
  if (typeof window === 'undefined' || !window.crypto?.subtle || !window.indexedDB) {
    return null;
  }

  let pair = await idbGet<CryptoKeyPair>(userId).catch(() => undefined);
  if (!pair?.privateKey || !pair?.publicKey) {
    pair = await window.crypto.subtle.generateKey(
      { name: 'ECDH', namedCurve: 'P-256' },
      true,
      ['deriveKey']
    );
    await idbPut(userId, pair);
  }

  const pubJwk = await window.crypto.subtle.exportKey('jwk', pair.publicKey);
  const jwkString = JSON.stringify(pubJwk);
  await phase5Api.uploadE2eePublicKey(jwkString).catch(() => {});
  return jwkString;
}

export async function createEncryptedKeyBackupPayload(
  userId: string,
  passphrase: string,
  rotateIfNonExtractable = false
): Promise<{ encryptedBackup: string; publicKeyJwk: string }> {
  if (!passphrase || passphrase.length < 8) {
    throw new Error('Passphrase must be at least 8 characters');
  }
  let pair = await idbGet<CryptoKeyPair>(userId).catch(() => undefined);
  if (!pair?.privateKey || !pair?.publicKey || (!pair.privateKey.extractable && rotateIfNonExtractable)) {
    pair = await window.crypto.subtle.generateKey(
      { name: 'ECDH', namedCurve: 'P-256' },
      true,
      ['deriveKey']
    );
    await idbPut(userId, pair);
  } else if (!pair.privateKey.extractable) {
    throw new Error(
      'Existing browser key is non-extractable. Enable key rotation to create a multi-device backup.'
    );
  }

  const privateJwk = await window.crypto.subtle.exportKey('jwk', pair.privateKey);
  const publicJwk = await window.crypto.subtle.exportKey('jwk', pair.publicKey);
  const publicKeyJwk = JSON.stringify(publicJwk);

  const salt = window.crypto.getRandomValues(new Uint8Array(16));
  const iv = window.crypto.getRandomValues(new Uint8Array(12));
  const wrappingKey = await derivePassphraseAesKey(passphrase, salt, PBKDF2_ITERATIONS, ['encrypt']);
  const payloadBytes = new TextEncoder().encode(JSON.stringify({ privateJwk, publicJwk }));
  const cipherBuf = await window.crypto.subtle.encrypt({ name: 'AES-GCM', iv }, wrappingKey, payloadBytes);

  const envelope: EncryptedBackupEnvelope = {
    v: 1,
    kdf: 'PBKDF2-SHA256',
    iterations: PBKDF2_ITERATIONS,
    saltB64: toBase64(salt),
    ivB64: toBase64(iv),
    ciphertextB64: toBase64(cipherBuf),
  };
  return {
    encryptedBackup: JSON.stringify(envelope),
    publicKeyJwk,
  };
}

export async function restoreEncryptedKeyBackupPayload(
  userId: string,
  encryptedBackupJson: string,
  passphrase: string
): Promise<string> {
  if (!passphrase) {
    throw new Error('Passphrase is required to unlock your backup');
  }
  const envelope = JSON.parse(encryptedBackupJson) as EncryptedBackupEnvelope;
  const salt = fromBase64(envelope.saltB64);
  const iv = fromBase64(envelope.ivB64);
  const ciphertext = fromBase64(envelope.ciphertextB64);
  const wrappingKey = await derivePassphraseAesKey(
    passphrase,
    salt,
    envelope.iterations || PBKDF2_ITERATIONS,
    ['decrypt']
  );

  let plainBuf: ArrayBuffer;
  try {
    plainBuf = await window.crypto.subtle.decrypt(
      { name: 'AES-GCM', iv: iv.buffer as ArrayBuffer },
      wrappingKey,
      ciphertext.buffer as ArrayBuffer
    );
  } catch {
    throw new Error('Incorrect passphrase or corrupted E2EE backup');
  }

  const parsed = JSON.parse(new TextDecoder().decode(plainBuf)) as {
    privateJwk: JsonWebKey;
    publicJwk: JsonWebKey;
  };
  const privateKey = await window.crypto.subtle.importKey(
    'jwk',
    parsed.privateJwk,
    { name: 'ECDH', namedCurve: 'P-256' },
    true,
    ['deriveKey']
  );
  const publicKey = await window.crypto.subtle.importKey(
    'jwk',
    parsed.publicJwk,
    { name: 'ECDH', namedCurve: 'P-256' },
    true,
    []
  );

  await idbPut(userId, { privateKey, publicKey });
  const publicKeyJwk = JSON.stringify(parsed.publicJwk);
  await phase5Api.uploadE2eePublicKey(publicKeyJwk).catch(() => {});
  return publicKeyJwk;
}

async function deriveAesKey(userId: string, peerPublicKeyJwk: string): Promise<CryptoKey> {
  const pair = await idbGet<CryptoKeyPair>(userId);
  if (!pair?.privateKey) {
    throw new Error('Local E2EE private key missing in IndexedDB');
  }
  const peerJwk = JSON.parse(peerPublicKeyJwk) as JsonWebKey;
  const peerPubKey = await window.crypto.subtle.importKey(
    'jwk',
    peerJwk,
    { name: 'ECDH', namedCurve: 'P-256' },
    false,
    []
  );
  return window.crypto.subtle.deriveKey(
    { name: 'ECDH', public: peerPubKey },
    pair.privateKey,
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt']
  );
}

export async function encryptForPeer(
  userId: string,
  peerPublicKeyJwk: string,
  plaintext: string
): Promise<{ ciphertextB64: string; ivB64: string }> {
  const aesKey = await deriveAesKey(userId, peerPublicKeyJwk);
  const iv = window.crypto.getRandomValues(new Uint8Array(12));
  const encoded = new TextEncoder().encode(plaintext);
  const cipherBuf = await window.crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    aesKey,
    encoded
  );
  return {
    ciphertextB64: toBase64(cipherBuf),
    ivB64: toBase64(iv),
  };
}

export async function decryptFromPeer(
  userId: string,
  peerPublicKeyJwk: string,
  ciphertextB64: string,
  ivB64: string
): Promise<string> {
  try {
    const aesKey = await deriveAesKey(userId, peerPublicKeyJwk);
    const iv = fromBase64(ivB64);
    const cipherBytes = fromBase64(ciphertextB64);
    const plainBuf = await window.crypto.subtle.decrypt(
      { name: 'AES-GCM', iv: iv.buffer as ArrayBuffer },
      aesKey,
      cipherBytes.buffer as ArrayBuffer
    );
    return new TextDecoder().decode(plainBuf);
  } catch {
    return '[Encrypted message — key unavailable on this device]';
  }
}
