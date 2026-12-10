import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../api/phase5Api', () => ({
  phase5Api: {
    uploadE2eePublicKey: vi.fn().mockResolvedValue({}),
  },
}));

import {
  createEncryptedKeyBackupPayload,
  decryptFromPeer,
  encryptForPeer,
  ensureE2eeKeyPair,
  restoreEncryptedKeyBackupPayload,
} from '../utils/e2eeCrypto';

function installInMemoryIndexedDb() {
  const store = new Map<string, unknown>();
  const fakeDb = {
    objectStoreNames: { contains: () => true },
    createObjectStore: () => ({}),
    transaction: () => ({
      objectStore: () => ({
        get: (key: string) => {
          const req: { result?: unknown; onsuccess?: () => void; onerror?: () => void } = {};
          queueMicrotask(() => {
            req.result = store.get(key);
            req.onsuccess?.();
          });
          return req;
        },
        put: (value: unknown, key: string) => {
          const req: { onsuccess?: () => void; onerror?: () => void } = {};
          queueMicrotask(() => {
            store.set(key, value);
            req.onsuccess?.();
          });
          return req;
        },
      }),
    }),
  };

  Object.defineProperty(window, 'indexedDB', {
    configurable: true,
    value: {
      open: () => {
        const req: {
          result?: unknown;
          onupgradeneeded?: () => void;
          onsuccess?: () => void;
          onerror?: () => void;
        } = { result: fakeDb };
        queueMicrotask(() => {
          req.onupgradeneeded?.();
          req.onsuccess?.();
        });
        return req;
      },
    },
  });

  return store;
}

describe('e2eeCrypto multi-device passphrase backup', () => {
  beforeEach(() => {
    if (!window.crypto?.subtle && globalThis.crypto?.subtle) {
      Object.defineProperty(window, 'crypto', {
        configurable: true,
        value: globalThis.crypto,
      });
    }
  });

  it('backs up ECDH key with PBKDF2+AES-GCM and restores onto a fresh device to decrypt past messages', async () => {
    const deviceAStore = installInMemoryIndexedDb();
    const alicePubJwk = await ensureE2eeKeyPair('alice');
    expect(alicePubJwk).toBeTruthy();

    // Generate peer (Bob) key pair on another store
    const bobStore = installInMemoryIndexedDb();
    const bobPubJwk = await ensureE2eeKeyPair('bob');
    expect(bobPubJwk).toBeTruthy();

    // Switch back to Alice's store to encrypt a message for Bob and create Alice's backup
    installInMemoryIndexedDb();
    const alicePair = deviceAStore.get('alice');
    expect(alicePair).toBeDefined();

    // Restore Alice store directly into active indexedDB
    const freshStore = installInMemoryIndexedDb();
    freshStore.set('alice', alicePair);

    const { ciphertextB64, ivB64 } = await encryptForPeer('alice', bobPubJwk!, 'Secret history');
    const { encryptedBackup, publicKeyJwk } = await createEncryptedKeyBackupPayload(
      'alice',
      'StrongPassphrase!123'
    );
    expect(publicKeyJwk).toBe(alicePubJwk);

    // Simulate a brand new browser (empty IndexedDB)
    installInMemoryIndexedDb();

    // Wrong passphrase fails cleanly
    await expect(
      restoreEncryptedKeyBackupPayload('alice', encryptedBackup, 'WrongPass!')
    ).rejects.toThrow(/Incorrect passphrase/i);

    // Correct passphrase restores private key and allows decrypting historical message
    await restoreEncryptedKeyBackupPayload('alice', encryptedBackup, 'StrongPassphrase!123');
    const decrypted = await decryptFromPeer('alice', bobPubJwk!, ciphertextB64, ivB64);
    expect(decrypted).toBe('Secret history');

    // Also verify Bob can decrypt with his own store
    const bobCleanStore = installInMemoryIndexedDb();
    bobCleanStore.set('bob', bobStore.get('bob'));
    expect(await decryptFromPeer('bob', alicePubJwk!, ciphertextB64, ivB64)).toBe('Secret history');
  });
});
