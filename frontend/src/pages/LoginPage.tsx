import React, { useState } from 'react';
import {
  ArrowRight,
  CheckCircle2,
  Eye,
  EyeOff,
  Layers,
  Lock,
  Mail,
  ShieldCheck,
  Sparkles,
  UserCheck,
} from 'lucide-react';
import { ThemeToggle } from '../components/ui/ThemeToggle';
import { useAuth } from '../context/AuthContext';
import { extractApiErrorMessage } from '../lib/api';

export function LoginPage() {
  const { login } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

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

      <div className="relative z-10 w-full max-w-4xl mx-auto">
        <div className="grid grid-cols-1 lg:grid-cols-12 rounded-2xl border border-line bg-surface shadow-elevated overflow-hidden">
          {/* Left Brand / Overview Panel */}
          <div className="lg:col-span-5 bg-surface-chrome border-b lg:border-b-0 lg:border-r border-line p-6 sm:p-8 flex flex-col justify-between gap-6">
            <div>
              <div className="flex items-center gap-3">
                <div className="h-10 w-10 rounded-xl bg-accent text-white flex items-center justify-center shadow-sm">
                  <Layers className="h-5 w-5" />
                </div>
                <div>
                  <h1 className="text-lg font-semibold tracking-tight text-ink leading-none">
                    PulseGrid
                  </h1>
                  <p className="font-mono text-[11px] text-ink-muted mt-1">
                    Agency Delivery Suite
                  </p>
                </div>
              </div>

              <h2 className="mt-7 text-xl sm:text-2xl font-semibold tracking-tight text-ink leading-snug">
                Calm clarity across every client project.
              </h2>
              <p className="mt-2.5 text-xs sm:text-sm text-ink-secondary leading-relaxed">
                Track portfolio health, unblock dependencies, and balance team capacity without noise.
              </p>

              <ul className="mt-6 space-y-2.5 text-xs text-ink-secondary">
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="h-4 w-4 text-accent shrink-0 mt-0.5" />
                  <span>Role-scoped portfolio &amp; member workload analytics</span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="h-4 w-4 text-accent shrink-0 mt-0.5" />
                  <span>Cycle-safe blocker graphs &amp; append-only audit logs</span>
                </li>
                <li className="flex items-start gap-2">
                  <CheckCircle2 className="h-4 w-4 text-accent shrink-0 mt-0.5" />
                  <span>Real-time overdue alerts &amp; multi-select bulk actions</span>
                </li>
              </ul>
            </div>

            <div className="pt-4 border-t border-line flex items-center justify-between text-[11px] text-ink-muted font-mono">
              <span>RBAC · JWT Auth</span>
              <span className="inline-flex items-center gap-1 text-accent-text">
                <Sparkles className="h-3 w-3" />
                Warm Studio UI
              </span>
            </div>
          </div>

          {/* Right Form Panel */}
          <div className="lg:col-span-7 p-6 sm:p-8 flex flex-col justify-center">
            <div className="mb-6">
              <h2 className="text-base sm:text-lg font-semibold text-ink">Sign in to workspace</h2>
              <p className="text-xs text-ink-secondary mt-1">
                Enter your agency credentials or select a demo account below.
              </p>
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
                  onClick={() => handleAutofill('manager@pulsegrid.io', 'Manager@123')}
                  className="group flex items-start gap-2.5 rounded-xl border border-line bg-surface-chrome/60 px-3.5 py-2.5 text-left transition-all duration-150 hover:-translate-y-0.5 hover:border-amber-400/70 dark:hover:border-amber-500/50 hover:bg-accent-soft focus:outline-none focus:ring-2 focus:ring-accent/30"
                >
                  <ShieldCheck className="h-4 w-4 text-amber-700 dark:text-amber-400 mt-0.5 shrink-0" />
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <span className="text-xs font-semibold text-ink">Demo Manager</span>
                      <span className="font-mono text-[10px] text-amber-900 bg-amber-100/90 border border-amber-300/80 dark:text-amber-300 dark:bg-amber-500/15 dark:border-amber-500/30 rounded px-1.5 py-0.2">
                        MANAGER
                      </span>
                    </div>
                    <p className="font-mono text-[11px] text-ink-secondary truncate mt-0.5">
                      manager@pulsegrid.io
                    </p>
                  </div>
                </button>

                <button
                  type="button"
                  onClick={() => handleAutofill('priya@pulsegrid.io', 'Member@123')}
                  className="group flex items-start gap-2.5 rounded-xl border border-line bg-surface-chrome/60 px-3.5 py-2.5 text-left transition-all duration-150 hover:-translate-y-0.5 hover:border-teal-400/70 dark:hover:border-teal-500/50 hover:bg-teal-50/70 dark:hover:bg-teal-950/35 focus:outline-none focus:ring-2 focus:ring-teal-500/30"
                >
                  <UserCheck className="h-4 w-4 text-teal-700 dark:text-teal-400 mt-0.5 shrink-0" />
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5">
                      <span className="text-xs font-semibold text-ink">Demo Member</span>
                      <span className="font-mono text-[10px] text-teal-800 bg-teal-50 border border-teal-200 dark:text-teal-300 dark:bg-teal-950/55 dark:border-teal-800/60 rounded px-1.5 py-0.2">
                        MEMBER
                      </span>
                    </div>
                    <p className="font-mono text-[11px] text-ink-secondary truncate mt-0.5">
                      priya@pulsegrid.io
                    </p>
                  </div>
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
