import { FormEvent, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { Copy, KeyRound, MailCheck } from 'lucide-react';
import { authApi } from '../api/authApi';
import { extractApiErrorMessage } from '../api/httpClient';
import { ThemeTogglePill } from '../components/ThemeTogglePill';
import { useAuthStore } from '../store/authStore';

interface VerifyLocationState {
  devOtp?: string | null;
  info?: string | null;
}

export function VerifyOtpPage() {
  const [searchParams] = useSearchParams();
  const location = useLocation();
  const navigate = useNavigate();
  const setAuth = useAuthStore((s) => s.setAuth);

  const navState = (location.state as VerifyLocationState | null) ?? null;

  const [email, setEmail] = useState(searchParams.get('email') ?? '');
  const [otp, setOtp] = useState('');
  const [devOtp, setDevOtp] = useState<string | null>(navState?.devOtp ?? null);
  const [loading, setLoading] = useState(false);
  const [resending, setResending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(navState?.info ?? null);

  async function handleVerify(e: FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    setInfo(null);
    try {
      const auth = await authApi.verifyOtp({ email: email.trim(), otp: otp.trim() });
      setAuth(auth);
      navigate('/', { replace: true });
    } catch (err: unknown) {
      setError(extractApiErrorMessage(err, 'Verification failed'));
    } finally {
      setLoading(false);
    }
  }

  async function handleResend() {
    if (!email.trim()) {
      setError('Enter your email address first');
      return;
    }
    setResending(true);
    setError(null);
    setInfo(null);
    try {
      const res = await authApi.resendOtp(email.trim());
      setInfo(res.message);
      if (res.devOtp) {
        setDevOtp(res.devOtp);
      }
    } catch (err: unknown) {
      setError(extractApiErrorMessage(err, 'Could not resend code'));
    } finally {
      setResending(false);
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-light-background dark:bg-dark-background px-4 py-8">
      <div className="w-full max-w-md rounded-card border border-black/10 dark:border-white/[0.08] bg-light-surface dark:bg-dark-surface p-8 shadow-[0_0_32px_rgba(255,122,69,0.08)]">
        <div className="mb-6 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-md bg-light-raised dark:bg-dark-raised border border-black/10 dark:border-white/[0.08] text-ember shadow-[0_0_20px_rgba(255,122,69,0.18)]">
              <MailCheck className="h-5 w-5" />
            </div>
            <div>
              <h1 className="font-headline text-xl font-bold text-light-on-surface dark:text-dark-on-surface">
                Verify Your Email
              </h1>
              <p className="text-xs text-light-muted dark:text-dark-muted">
                A dynamic 6-digit OTP was generated for your account.
              </p>
            </div>
          </div>
          <ThemeTogglePill />
        </div>

        {devOtp ? (
          <div className="mb-4 rounded-xl border border-teal/35 bg-teal/10 px-4 py-3">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-xs font-medium text-light-secondary dark:text-teal">
                <KeyRound className="h-4 w-4" />
                <span>Your Live Dynamic OTP</span>
              </div>
              <button
                type="button"
                onClick={() => setOtp(devOtp)}
                className="inline-flex items-center gap-1 rounded-lg border border-teal/40 bg-teal/15 px-2.5 py-1 text-xs font-medium text-light-secondary dark:text-teal hover:bg-teal/25 transition"
              >
                <Copy className="h-3 w-3" />
                Use OTP
              </button>
            </div>
            <p
              data-testid="live-dev-otp"
              className="mt-2 text-center font-mono text-2xl font-bold tracking-[0.45em] text-light-secondary dark:text-teal"
            >
              {devOtp}
            </p>
          </div>
        ) : (
          <div className="mb-4 rounded-xl border border-teal/30 bg-teal/10 px-3.5 py-2.5 text-xs text-light-on-surface dark:text-dark-on-surface">
            <p>
              Need a fresh verification code right here? Click{' '}
              <button
                type="button"
                onClick={handleResend}
                disabled={resending}
                className="font-semibold text-ember underline hover:brightness-110 disabled:opacity-50"
              >
                Generate &amp; Show New OTP
              </button>
              {import.meta.env.DEV && (
                <>
                  {' '}
                  or open{' '}
                  <a
                    href="http://localhost:8025"
                    target="_blank"
                    rel="noreferrer"
                    className="font-semibold text-teal underline"
                  >
                    MailHog Inbox (:8025)
                  </a>
                </>
              )}
              .
            </p>
          </div>
        )}

        <form onSubmit={handleVerify} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-light-on-surface dark:text-dark-on-surface mb-1">
              Email
            </label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="w-full rounded-xl border border-light-outline dark:border-dark-outline bg-light-raised dark:bg-dark-background px-3.5 py-2.5 text-sm text-light-on-surface dark:text-dark-on-surface focus:border-ember focus:outline-none"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-light-on-surface dark:text-dark-on-surface mb-1">
              6-Digit Code
            </label>
            <input
              type="text"
              required
              pattern="\d{6}"
              maxLength={6}
              value={otp}
              onChange={(e) => setOtp(e.target.value.replace(/\D/g, '').slice(0, 6))}
              placeholder="••••••"
              className="w-full rounded-xl border border-light-outline dark:border-dark-outline bg-light-raised dark:bg-dark-background px-3.5 py-2.5 text-center text-lg tracking-[0.4em] font-mono text-light-on-surface dark:text-dark-on-surface focus:border-ember focus:outline-none"
            />
          </div>

          {error && (
            <p className="rounded-xl border border-danger/35 bg-danger/10 px-3.5 py-2.5 text-sm text-danger">
              {error}
            </p>
          )}
          {info && (
            <p className="rounded-xl border border-teal/35 bg-teal/10 px-3.5 py-2.5 text-sm text-light-secondary dark:text-teal">
              {info}
            </p>
          )}

          <button
            type="submit"
            disabled={loading}
            className="w-full rounded-xl bg-light-primary dark:bg-dark-primary py-2.5 font-label text-sm font-semibold text-light-on-primary dark:text-dark-on-primary shadow-[0_0_24px_rgba(255,122,69,0.22)] hover:brightness-110 disabled:opacity-50 transition"
          >
            {loading ? 'Verifying...' : 'Verify & Continue'}
          </button>
        </form>

        <div className="mt-5 flex items-center justify-between text-sm">
          <button
            type="button"
            onClick={handleResend}
            disabled={resending}
            className="text-ember hover:brightness-110 disabled:opacity-50"
          >
            {resending ? 'Sending...' : 'Resend code'}
          </button>
          <Link to="/login" className="text-light-muted dark:text-dark-muted hover:text-ember">
            Back to login
          </Link>
        </div>
      </div>
    </div>
  );
}
