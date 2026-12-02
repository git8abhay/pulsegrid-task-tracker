import React, { useEffect, useState } from 'react';
import {
  ArrowRight,
  Eye,
  EyeOff,
  Layers,
  Lock,
  Mail,
  ShieldCheck,
  UserCheck,
} from 'lucide-react';
import { ThemeToggle } from '../components/ui/ThemeToggle';
import { useAuth } from '../context/AuthContext';
import { extractApiErrorMessage } from '../lib/api';

function readInviteEmailFromUrl(): string {
  const value = new URLSearchParams(window.location.search).get('email');
  return value ? value.trim() : '';
}

export function LoginPage() {
  const { login } = useAuth();
  const [email, setEmail] = useState(() => readInviteEmailFromUrl());
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const syncFromQuery = () => {
      const invited = readInviteEmailFromUrl();
      if (invited) {
        setEmail(invited);
      }
    };
    window.addEventListener('popstate', syncFromQuery);
    return () => window.removeEventListener('popstate', syncFromQuery);
  }, []);

  const handleAutofill = (demoEmail: string, demoPassword: string) => {
    setEmail(demoEmail);
    setPassword(demoPassword);
    setError(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await login(email.trim(), password);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Invalid email or password.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-canvas text-ink relative flex flex-col justify-center px-4 py-10 sm:px-6 lg:px-8 overflow-x-hidden">
      {/* Subtle warm radial glow */}
      <div
        aria-hidden="true"
        className="pointer-events-none fixed inset-0 overflow-hidden"
      >
        <div className="absolute -top-32 right-0 h-96 w-96 rounded-full bg-amber-400/10 dark:bg-amber-500/10 blur-3xl" />
        <div className="absolute -bottom-32 left-0 h-96 w-96 rounded-full bg-orange-400/10 dark:bg-amber-700/10 blur-3xl" />
      </div>

      {/* Top-Right Theme Toggle */}
      <div className="fixed top-4 right-4 sm:top-6 sm:right-6 z-20">
        <ThemeToggle showLabel />
      </div>

      <div className="relative z-10 max-w-md w-full mx-auto">
        <div className="rounded-2xl border border-line bg-surface shadow-elevated p-6 sm:p-8">
          <div className="flex items-center gap-3 mb-6">
            <div className="h-10 w-10 rounded-xl bg-accent text-white flex items-center justify-center shadow-sm shrink-0">
              <Layers className="h-5 w-5" />
            </div>
            <div>
              <h1 className="text-lg font-semibold tracking-tight text-ink leading-none">
                PulseGrid
              </h1>
              <p className="text-xs text-ink-secondary mt-1">
                Sign in to your workspace
              </p>
            </div>
          </div>

          {error && (
            <div
              role="alert"
              className="mb-4 rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3.5 py-2.5 text-xs text-rose-700 dark:text-rose-300"
            >
              {error}
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div>
              <label
                htmlFor="login-email"
                className="block text-xs font-medium text-ink-secondary mb-1.5"
              >
                Email
              </label>
              <div className="relative">
                <Mail className="h-4 w-4 text-ink-muted absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
                <input
                  id="login-email"
                  type="email"
                  required
                  autoComplete="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="name@pulsegrid.io"
                  className="w-full rounded-lg border border-line bg-surface pl-9 pr-3 py-2.5 text-sm text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-all"
                />
              </div>
            </div>

            <div>
              <label
                htmlFor="login-password"
                className="block text-xs font-medium text-ink-secondary mb-1.5"
              >
                Password
              </label>
              <div className="relative">
                <Lock className="h-4 w-4 text-ink-muted absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  required
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full rounded-lg border border-line bg-surface pl-9 pr-10 py-2.5 text-sm text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-all"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  title={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute right-2 top-1/2 -translate-y-1/2 p-1.5 rounded-md text-ink-muted hover:text-ink hover:bg-surface-hover focus:outline-none focus:ring-2 focus:ring-accent/30 transition-colors"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" />
                  ) : (
                    <Eye className="h-4 w-4" />
                  )}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full inline-flex items-center justify-center gap-2 rounded-lg bg-accent px-4 py-2.5 text-sm font-medium text-white shadow-sm hover:bg-accent-hover disabled:opacity-50 focus:outline-none focus:ring-2 focus:ring-accent/40 transition-all"
            >
              {submitting ? 'Signing in...' : 'Sign in'}
              {!submitting && <ArrowRight className="h-4 w-4" />}
            </button>
          </form>

          <div className="mt-6 pt-5 border-t border-line">
            <p className="text-[11px] font-semibold uppercase tracking-wider text-ink-muted mb-2.5">
              One-Click Demo Autofill
            </p>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              <button
                type="button"
                onClick={() => handleAutofill('abhay@pulsegrid.io', 'Manager@123')}
                className="group flex items-start gap-2.5 rounded-xl border border-line bg-surface-chrome/60 px-3 py-2.5 text-left transition-all duration-150 hover:-translate-y-0.5 hover:border-amber-400/70 dark:hover:border-amber-500/50 hover:bg-accent-soft focus:outline-none focus:ring-2 focus:ring-accent/30"
              >
                <ShieldCheck className="h-4 w-4 text-amber-700 dark:text-amber-400 mt-0.5 shrink-0" />
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <span className="text-xs font-semibold text-ink">Demo Manager</span>
                    <span className="font-mono text-[10px] text-amber-900 bg-amber-100/90 border border-amber-300/80 dark:text-amber-300 dark:bg-amber-500/15 dark:border-amber-500/30 rounded px-1 py-0.2">
                      MANAGER
                    </span>
                  </div>
                  <p className="text-[11px] font-medium text-ink-secondary truncate mt-0.5">
                    Abhay Chauhan
                  </p>
                  <p className="font-mono text-[11px] text-ink-muted truncate">
                    abhay@pulsegrid.io
                  </p>
                </div>
              </button>

              <button
                type="button"
                onClick={() => handleAutofill('yash@pulsegrid.io', 'Member@123')}
                className="group flex items-start gap-2.5 rounded-xl border border-line bg-surface-chrome/60 px-3 py-2.5 text-left transition-all duration-150 hover:-translate-y-0.5 hover:border-teal-400/70 dark:hover:border-teal-500/50 hover:bg-teal-50/70 dark:hover:bg-teal-950/35 focus:outline-none focus:ring-2 focus:ring-teal-500/30"
              >
                <UserCheck className="h-4 w-4 text-teal-700 dark:text-teal-400 mt-0.5 shrink-0" />
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <span className="text-xs font-semibold text-ink">Demo Member</span>
                    <span className="font-mono text-[10px] text-teal-800 bg-teal-50 border border-teal-200 dark:text-teal-300 dark:bg-teal-950/55 dark:border-teal-800/60 rounded px-1 py-0.2">
                      MEMBER
                    </span>
                  </div>
                  <p className="text-[11px] font-medium text-ink-secondary truncate mt-0.5">
                    Yash Gupta
                  </p>
                  <p className="font-mono text-[11px] text-ink-muted truncate">
                    yash@pulsegrid.io
                  </p>
                </div>
              </button>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
