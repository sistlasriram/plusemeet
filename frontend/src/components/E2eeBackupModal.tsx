import { FormEvent, useEffect, useState } from 'react';
import { KeyRound, RefreshCw, ShieldCheck, Upload, X } from 'lucide-react';
import { phase5Api } from '../api/phase5Api';
import { useAuthStore } from '../store/authStore';
import { useChatStore } from '../store/chatStore';
import {
  canExportLocalE2eeKey,
  createEncryptedKeyBackupPayload,
  restoreEncryptedKeyBackupPayload,
} from '../utils/e2eeCrypto';

interface E2eeBackupModalProps {
  open: boolean;
  initialMode?: 'backup' | 'restore';
  onClose: () => void;
}

export function E2eeBackupModal({
  open,
  initialMode = 'backup',
  onClose,
}: E2eeBackupModalProps) {
  const user = useAuthStore((s) => s.user);
  const setUser = useAuthStore((s) => s.setUser);
  const redecryptActiveChat = useChatStore((s) => s.redecryptActiveChat);

  const [mode, setMode] = useState<'backup' | 'restore'>(initialMode);
  const [passphrase, setPassphrase] = useState('');
  const [confirmPassphrase, setConfirmPassphrase] = useState('');
  const [canExportLocal, setCanExportLocal] = useState(true);
  const [rotateKey, setRotateKey] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  useEffect(() => {
    setMode(initialMode);
    setError(null);
    setSuccess(null);
    setPassphrase('');
    setConfirmPassphrase('');
    if (open && user?.id) {
      void canExportLocalE2eeKey(user.id).then((ok) => setCanExportLocal(ok));
    }
  }, [open, initialMode, user?.id]);

  if (!open || !user) return null;

  async function handleBackup(e: FormEvent) {
    e.preventDefault();
    if (!user) return;
    setError(null);
    setSuccess(null);
    if (passphrase.length < 8) {
      setError('Recovery passphrase must be at least 8 characters.');
      return;
    }
    if (passphrase !== confirmPassphrase) {
      setError('Passphrases do not match.');
      return;
    }
    setBusy(true);
    try {
      const { encryptedBackup, publicKeyJwk } = await createEncryptedKeyBackupPayload(
        user.id,
        passphrase,
        rotateKey
      );
      const updatedUser = await phase5Api.saveE2eeKeyBackup(encryptedBackup, publicKeyJwk);
      setUser(updatedUser);
      setCanExportLocal(true);
      setPassphrase('');
      setConfirmPassphrase('');
      setSuccess(
        'Encrypted private key backup saved. Only your passphrase can decrypt it.'
      );
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Failed to back up E2EE key');
    } finally {
      setBusy(false);
    }
  }

  async function handleRestore(e: FormEvent) {
    e.preventDefault();
    if (!user) return;
    setError(null);
    setSuccess(null);
    if (!passphrase) {
      setError('Enter your recovery passphrase.');
      return;
    }
    setBusy(true);
    try {
      const backup = await phase5Api.getE2eeKeyBackup();
      const restoredPubJwk = await restoreEncryptedKeyBackupPayload(
        user.id,
        backup.encryptedBackup,
        passphrase
      );
      setUser({ ...user, publicKeyJwk: restoredPubJwk, hasE2eeKeyBackup: true });
      await redecryptActiveChat();
      setPassphrase('');
      setSuccess(
        'E2EE private key restored to this browser. Encrypted chat history decrypted.'
      );
    } catch (err: unknown) {
      const apiMsg = (err as { response?: { data?: { message?: string } } })?.response?.data
        ?.message;
      setError(apiMsg ?? (err instanceof Error ? err.message : 'Failed to restore E2EE key'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/75 p-4 backdrop-blur-sm">
      <div className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-2xl">
        <div className="mb-4 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <ShieldCheck className="h-5 w-5 text-emerald-400" />
            <h2 className="text-lg font-semibold text-slate-100">E2EE Key Backup</h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-800 hover:text-slate-200"
            aria-label="Close E2EE backup modal"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <p className="mb-4 rounded-xl border border-slate-800 bg-slate-950/70 px-3 py-2 text-xs text-slate-400">
          Your private ECDH key is wrapped locally with PBKDF2-SHA256 (250,000 iterations) +
          AES-GCM 256 before leaving this browser. PulseMeet never sees your passphrase.
        </p>

        <div className="mb-4 grid grid-cols-2 gap-1 rounded-xl bg-slate-950 p-1">
          <button
            type="button"
            onClick={() => {
              setMode('backup');
              setError(null);
              setSuccess(null);
            }}
            className={`flex items-center justify-center gap-1.5 rounded-lg py-1.5 text-xs font-medium transition ${
              mode === 'backup'
                ? 'bg-emerald-600 text-white'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Upload className="h-3.5 w-3.5" />
            {user.hasE2eeKeyBackup ? 'Update Backup' : 'Create Backup'}
          </button>
          <button
            type="button"
            onClick={() => {
              setMode('restore');
              setError(null);
              setSuccess(null);
            }}
            className={`flex items-center justify-center gap-1.5 rounded-lg py-1.5 text-xs font-medium transition ${
              mode === 'restore'
                ? 'bg-emerald-600 text-white'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Restore on Device
          </button>
        </div>

        {mode === 'backup' ? (
          <form onSubmit={handleBackup} className="space-y-3">
            <div>
              <label className="mb-1 block text-xs font-medium text-slate-300">
                Recovery Passphrase (min 8 chars)
              </label>
              <input
                type="password"
                required
                minLength={8}
                value={passphrase}
                onChange={(e) => setPassphrase(e.target.value)}
                placeholder="Enter a strong recovery passphrase"
                className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-xs font-medium text-slate-300">
                Confirm Passphrase
              </label>
              <input
                type="password"
                required
                minLength={8}
                value={confirmPassphrase}
                onChange={(e) => setConfirmPassphrase(e.target.value)}
                placeholder="Re-enter passphrase"
                className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
              />
            </div>

            {!canExportLocal && (
              <label className="flex items-start gap-2 rounded-lg border border-amber-500/30 bg-amber-500/10 p-2.5 text-xs text-amber-200">
                <input
                  type="checkbox"
                  checked={rotateKey}
                  onChange={(e) => setRotateKey(e.target.checked)}
                  className="mt-0.5"
                />
                <span>
                  This browser holds a legacy non-extractable key. Check to generate a new
                  backupable key pair (applies to future encrypted messages).
                </span>
              </label>
            )}

            {error && (
              <p className="rounded-lg border border-red-500/30 bg-red-500/10 px-3 py-2 text-xs text-red-300">
                {error}
              </p>
            )}
            {success && (
              <p className="rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-3 py-2 text-xs text-emerald-300">
                {success}
              </p>
            )}

            <button
              type="submit"
              disabled={busy}
              className="flex w-full items-center justify-center gap-2 rounded-lg bg-emerald-600 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-500 disabled:opacity-50"
            >
              <KeyRound className="h-4 w-4" />
              {busy ? 'Encrypting & Saving...' : 'Encrypt & Save Key Backup'}
            </button>
          </form>
        ) : (
          <form onSubmit={handleRestore} className="space-y-3">
            <p className="text-xs text-slate-400">
              {user.hasE2eeKeyBackup
                ? 'Enter your recovery passphrase to restore your E2EE private key onto this browser and decrypt past direct messages.'
                : 'No cloud key backup is saved on your account yet.'}
            </p>
            <div>
              <label className="mb-1 block text-xs font-medium text-slate-300">
                Recovery Passphrase
              </label>
              <input
                type="password"
                required
                value={passphrase}
                onChange={(e) => setPassphrase(e.target.value)}
                placeholder="Enter your recovery passphrase"
                className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm text-slate-100 focus:border-emerald-500 focus:outline-none"
              />
            </div>

            {error && (
              <p className="rounded-lg border border-red-500/30 bg-red-500/10 px-3 py-2 text-xs text-red-300">
                {error}
              </p>
            )}
            {success && (
              <p className="rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-3 py-2 text-xs text-emerald-300">
                {success}
              </p>
            )}

            <button
              type="submit"
              disabled={busy || !user.hasE2eeKeyBackup}
              className="flex w-full items-center justify-center gap-2 rounded-lg bg-emerald-600 px-4 py-2 text-sm font-medium text-white hover:bg-emerald-500 disabled:opacity-50"
            >
              <RefreshCw className="h-4 w-4" />
              {busy ? 'Restoring & Decrypting...' : 'Unlock & Restore Key'}
            </button>
          </form>
        )}
      </div>
    </div>
  );
}
