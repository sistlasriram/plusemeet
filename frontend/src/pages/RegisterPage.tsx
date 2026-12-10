import { FormEvent, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { authApi } from '../api/authApi';
import { extractApiErrorMessage } from '../api/httpClient';
import { ThemeTogglePill } from '../components/ThemeTogglePill';

export function RegisterPage() {
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const res = await authApi.register({
        name: name.trim(),
        email: email.trim(),
        password,
      });
      navigate(`/verify-otp?email=${encodeURIComponent(email.trim())}`, {
        state: {
          devOtp: res.devOtp ?? null,
          info: res.message,
        },
      });
    } catch (err: unknown) {
      setError(extractApiErrorMessage(err, 'Registration failed'));
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-light-background dark:bg-dark-background px-4 py-8">
      <div className="w-full max-w-md rounded-card border border-black/10 dark:border-white/[0.08] bg-light-surface dark:bg-dark-surface p-8 shadow-[0_0_32px_rgba(255,122,69,0.08)]">
        <div className="mb-6 flex items-center justify-between gap-3">
          <Link to="/welcome" className="flex items-center gap-3 group">
            <div className="flex h-10 w-10 items-center justify-center rounded-md bg-light-raised dark:bg-dark-raised border border-black/10 dark:border-white/[0.08] shadow-[0_0_20px_rgba(255,122,69,0.18)]">
              <svg
                className="w-5 h-5 text-ember"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="1.75"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M4 12a8 8 0 0 1 8-8h0a8 8 0 0 1 8 8v3a4 4 0 0 1-4 4h-1" />
                <path d="M8 12v3" />
                <path d="M12 9v9" />
                <path d="M16 11v4" />
              </svg>
            </div>
            <div>
              <h1 className="font-headline text-xl font-bold text-light-on-surface dark:text-dark-on-surface group-hover:text-ember transition">
                Create Account
              </h1>
              <p className="text-xs text-light-muted dark:text-dark-muted">
                Join Murmur for real-time chat &amp; video
              </p>
            </div>
          </Link>
          <ThemeTogglePill />
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-light-on-surface dark:text-dark-on-surface mb-1">
              Full Name
            </label>
            <input
              type="text"
              required
              minLength={2}
              maxLength={80}
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Alice Johnson"
              className="w-full rounded-xl border border-light-outline dark:border-dark-outline bg-light-raised dark:bg-dark-background px-3.5 py-2.5 text-sm text-light-on-surface dark:text-dark-on-surface focus:border-ember focus:outline-none"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-light-on-surface dark:text-dark-on-surface mb-1">
              Email
            </label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="alice@example.com"
              className="w-full rounded-xl border border-light-outline dark:border-dark-outline bg-light-raised dark:bg-dark-background px-3.5 py-2.5 text-sm text-light-on-surface dark:text-dark-on-surface focus:border-ember focus:outline-none"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-light-on-surface dark:text-dark-on-surface mb-1">
              Password
            </label>
            <input
              type="password"
              required
              minLength={8}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="At least 8 characters"
              className="w-full rounded-xl border border-light-outline dark:border-dark-outline bg-light-raised dark:bg-dark-background px-3.5 py-2.5 text-sm text-light-on-surface dark:text-dark-on-surface focus:border-ember focus:outline-none"
            />
          </div>

          {error && (
            <p className="rounded-xl border border-danger/35 bg-danger/10 px-3.5 py-2.5 text-sm text-danger">
              {error}
            </p>
          )}

          <button
            type="submit"
            disabled={loading}
            className="w-full rounded-xl bg-light-primary dark:bg-dark-primary py-2.5 font-label text-sm font-semibold text-light-on-primary dark:text-dark-on-primary shadow-[0_0_24px_rgba(255,122,69,0.22)] hover:brightness-110 disabled:opacity-50 transition"
          >
            {loading ? 'Creating account...' : 'Create Account'}
          </button>
        </form>

        <p className="mt-6 text-center text-sm text-light-muted dark:text-dark-muted">
          Already have an account?{' '}
          <Link to="/login" className="font-medium text-ember hover:brightness-110">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  );
}
