import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  Check,
  CheckCircle2,
  Copy,
  Eye,
  EyeOff,
  MailCheck,
  Search,
  ShieldAlert,
  UserPlus,
  Users,
  Wand2,
} from 'lucide-react';
import { AppShell } from '../components/layout/AppShell';
import { RoleBadge, UserAvatar } from '../components/ui/Badges';
import { Modal } from '../components/ui/Modal';
import { useAuth } from '../context/AuthContext';
import api, { extractApiErrorMessage, notifyDashboardChanged } from '../lib/api';
import { Link } from '../lib/router';
import type {
  CreateUserPayload,
  CreateUserResponse,
  Role,
  TeamMemberOverview,
} from '../types/api';

function generateTemporaryPassword(): string {
  const digits = Math.floor(1000 + Math.random() * 9000);
  const prefixes = ['Pulse', 'Grid', 'Spark', 'Amber'];
  const prefix = prefixes[Math.floor(Math.random() * prefixes.length)];
  return `${prefix}@${digits}`;
}

export function TeamPage() {
  const { user } = useAuth();
  const isManager = user?.role === 'MANAGER';

  const [members, setMembers] = useState<TeamMemberOverview[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');

  // Add Member modal state
  const [modalOpen, setModalOpen] = useState(false);
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState<Role>('MEMBER');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [createdResult, setCreatedResult] = useState<{
    response: CreateUserResponse;
    rawPassword: string;
  } | null>(null);
  const [copied, setCopied] = useState(false);

  const loadTeam = useCallback(async () => {
    if (!isManager) return;
    setLoading(true);
    setError(null);
    try {
      const { data } = await api.get<TeamMemberOverview[]>('/users/team');
      setMembers(data);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to load workspace team directory.'));
    } finally {
      setLoading(false);
    }
  }, [isManager]);

  useEffect(() => {
    void loadTeam();
  }, [loadTeam]);

  const filteredMembers = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return members;
    return members.filter(
      (m) =>
        m.fullName.toLowerCase().includes(q) ||
        m.email.toLowerCase().includes(q) ||
        m.role.toLowerCase().includes(q)
    );
  }, [members, searchQuery]);

  if (!isManager) {
    return (
      <AppShell title="Team" subtitle="Manager-only workspace directory">
        <div className="rounded-xl border border-line bg-surface p-8 text-center shadow-card max-w-md mx-auto mt-8">
          <ShieldAlert className="h-8 w-8 text-amber-600 dark:text-amber-400 mx-auto mb-3" />
          <h2 className="text-sm font-semibold text-ink">Manager Access Required</h2>
          <p className="text-xs text-ink-secondary mt-1">
            Only workspace managers can view the full team provisioning directory and add new members.
          </p>
          <Link
            to="/dashboard"
            className="mt-4 inline-flex items-center justify-center rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover transition-colors"
          >
            Back to Dashboard
          </Link>
        </div>
      </AppShell>
    );
  }

  const openAddMemberModal = () => {
    setFullName('');
    setEmail('');
    setRole('MEMBER');
    setPassword(generateTemporaryPassword());
    setShowPassword(false);
    setSubmitError(null);
    setCreatedResult(null);
    setCopied(false);
    setModalOpen(true);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitError(null);
    setSubmitting(true);
    const trimmedPassword = password;
    try {
      const payload: CreateUserPayload = {
        name: fullName.trim(),
        email: email.trim(),
        password: trimmedPassword,
        role,
      };
      const { data } = await api.post<CreateUserResponse>('/users', payload);
      setCreatedResult({ response: data, rawPassword: trimmedPassword });
      await loadTeam();
      notifyDashboardChanged();
    } catch (err) {
      setSubmitError(extractApiErrorMessage(err, 'Failed to provision team member.'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleCopyCredentials = async () => {
    if (!createdResult) return;
    const loginUrl = `${window.location.origin}/login`;
    const text = [
      'PulseGrid Workspace Login Credentials',
      `Name: ${createdResult.response.name}`,
      `Role: ${createdResult.response.role}`,
      `Login URL: ${loginUrl}`,
      `Email: ${createdResult.response.email}`,
      `Password: ${createdResult.rawPassword}`,
    ].join('\n');

    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2500);
    } catch {
      // Fallback ignored if clipboard blocked
    }
  };

  const inputClass =
    'w-full rounded-lg border border-line bg-surface px-3 py-1.5 text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors';

  return (
    <AppShell
      title="Team"
      subtitle="Manage workspace members, roles, project capacity, and onboarding"
    >
      <div className="space-y-5">
        {/* Top Action & Search Bar */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="flex items-center gap-3 flex-1 min-w-0">
            <div className="relative flex-1 max-w-sm">
              <Search className="h-3.5 w-3.5 text-ink-muted absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                data-search-input="true"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Search team by name, email, or role... (/)"
                aria-label="Search team members"
                className="w-full rounded-lg border border-line bg-surface pl-8 pr-3 py-1.5 text-xs text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors"
              />
            </div>
            <span className="font-mono text-xs text-ink-muted hidden sm:inline">
              {members.length} members
            </span>
          </div>

          <button
            type="button"
            onClick={openAddMemberModal}
            className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-accent px-3.5 py-2 text-xs font-medium text-white shadow-sm hover:bg-accent-hover transition-colors focus:outline-none focus:ring-2 focus:ring-accent/40 shrink-0"
          >
            <UserPlus className="h-3.5 w-3.5" />
            Add Member
          </button>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-3 text-xs text-rose-700 dark:text-rose-300 flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {/* Team Directory Table */}
        <section className="rounded-xl border border-line bg-surface shadow-card overflow-hidden">
          <div className="px-4 py-3 border-b border-line bg-surface-chrome/50 flex items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Users className="h-4 w-4 text-ink-muted" />
              <h2 className="text-sm font-semibold text-ink">Workspace Roster</h2>
              <span className="font-mono text-xs text-ink-muted">({filteredMembers.length})</span>
            </div>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-surface border-b border-line text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                  <th className="px-4 py-2.5">Name</th>
                  <th className="px-4 py-2.5">Email</th>
                  <th className="px-4 py-2.5">Role</th>
                  <th className="px-4 py-2.5">Assigned Projects</th>
                  <th className="px-4 py-2.5 text-right">Active Tasks</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line text-xs">
                {loading ? (
                  <tr>
                    <td colSpan={5} className="px-4 py-10 text-center text-ink-secondary">
                      Loading workspace team...
                    </td>
                  </tr>
                ) : filteredMembers.length === 0 ? (
                  <tr>
                    <td colSpan={5} className="px-4 py-10 text-center text-ink-secondary">
                      No team members match your search.
                    </td>
                  </tr>
                ) : (
                  filteredMembers.map((member) => (
                    <tr key={member.id} className="hover:bg-surface-hover/60 transition-colors">
                      <td className="px-4 py-3 whitespace-nowrap">
                        <div className="flex items-center gap-2.5">
                          <UserAvatar user={member} size="sm" />
                          <span className="font-medium text-ink">{member.fullName}</span>
                        </div>
                      </td>
                      <td className="px-4 py-3 font-mono text-ink-secondary whitespace-nowrap">
                        {member.email}
                      </td>
                      <td className="px-4 py-3 whitespace-nowrap">
                        <RoleBadge role={member.role} />
                      </td>
                      <td className="px-4 py-3">
                        {member.assignedProjectKeys.length === 0 ? (
                          <span className="text-ink-muted">
                            {member.role === 'MANAGER' ? 'All portfolio projects' : 'None assigned'}
                          </span>
                        ) : (
                          <div className="flex items-center gap-1.5 flex-wrap">
                            {member.assignedProjectKeys.map((key) => (
                              <span
                                key={key}
                                className="inline-flex items-center px-1.5 py-0.5 rounded border border-line bg-surface-subtle font-mono text-[11px] text-ink-secondary"
                              >
                                {key}
                              </span>
                            ))}
                          </div>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right whitespace-nowrap">
                        <span className="inline-flex items-center justify-center min-w-[26px] px-2 py-0.5 rounded-md border border-line bg-surface-subtle font-mono text-[11px] font-semibold text-ink">
                          {member.activeTaskCount}
                        </span>
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>
      </div>

      {/* Add Member Onboarding Modal */}
      <Modal
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={createdResult ? 'Team Member Provisioned' : 'Add Team Member'}
        subtitle={
          createdResult
            ? `${createdResult.response.name} can sign in immediately`
            : 'Create an account and send workspace login credentials'
        }
        maxWidthClass="max-w-md"
      >
        {createdResult ? (
          <div className="space-y-4">
            {createdResult.response.emailSent ? (
              <div className="rounded-xl border border-emerald-200 bg-emerald-50 dark:border-emerald-800/60 dark:bg-emerald-950/40 p-4 space-y-2">
                <div className="flex items-center gap-2 text-emerald-800 dark:text-emerald-300 font-semibold text-xs">
                  <MailCheck className="h-4 w-4 shrink-0" />
                  <span>Welcome email sent</span>
                </div>
                <p className="text-xs text-emerald-700 dark:text-emerald-300/90 leading-relaxed">
                  Welcome email with login credentials sent to{' '}
                  <span className="font-mono font-semibold">{createdResult.response.email}</span>.
                </p>
              </div>
            ) : (
              <div className="rounded-xl border border-amber-200 bg-amber-50/70 dark:border-amber-500/30 dark:bg-amber-950/25 p-4 space-y-3">
                <div className="flex items-start gap-2 text-amber-900 dark:text-amber-300 text-xs">
                  <CheckCircle2 className="h-4 w-4 mt-0.5 shrink-0" />
                  <div>
                    <p className="font-semibold">Account created — share credentials manually</p>
                    <p className="text-[11px] text-amber-800/90 dark:text-amber-300/80 mt-0.5">
                      {createdResult.response.message}
                    </p>
                  </div>
                </div>

                <div className="rounded-lg border border-line bg-surface p-3 space-y-1.5 text-xs">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-ink-secondary">Email</span>
                    <span className="font-mono font-medium text-ink">
                      {createdResult.response.email}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-ink-secondary">Role</span>
                    <RoleBadge role={createdResult.response.role} />
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-ink-secondary">Temporary Password</span>
                    <span className="font-mono font-semibold text-ink">
                      {createdResult.rawPassword}
                    </span>
                  </div>
                </div>

                <button
                  type="button"
                  onClick={() => void handleCopyCredentials()}
                  className="w-full inline-flex items-center justify-center gap-1.5 rounded-lg border border-line-strong bg-surface px-3 py-1.5 text-xs font-medium text-ink hover:bg-surface-hover transition-colors"
                >
                  {copied ? (
                    <>
                      <Check className="h-3.5 w-3.5 text-emerald-600 dark:text-emerald-400" />
                      Copied Credentials!
                    </>
                  ) : (
                    <>
                      <Copy className="h-3.5 w-3.5 text-accent" />
                      Copy Credentials
                    </>
                  )}
                </button>
              </div>
            )}

            <div className="pt-2 border-t border-line flex justify-end gap-2">
              <button
                type="button"
                onClick={openAddMemberModal}
                className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink hover:bg-surface-hover transition-colors"
              >
                Add Another
              </button>
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                className="rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover transition-colors"
              >
                Done
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4">
            {submitError && (
              <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
                <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                <span>{submitError}</span>
              </div>
            )}

            <div>
              <label htmlFor="team-full-name" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Full Name
              </label>
              <input
                id="team-full-name"
                type="text"
                required
                maxLength={120}
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="e.g. Ria Sharma"
                className={`${inputClass} text-sm`}
              />
            </div>

            <div>
              <label htmlFor="team-email" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Email Address
              </label>
              <input
                id="team-email"
                type="email"
                required
                maxLength={255}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="ria@pulsegrid.io"
                className={`${inputClass} text-sm`}
              />
            </div>

            <div>
              <label htmlFor="team-role" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Role
              </label>
              <select
                id="team-role"
                value={role}
                onChange={(e) => setRole(e.target.value as Role)}
                className={`${inputClass} text-xs`}
              >
                <option value="MEMBER">Member (Project-scoped delivery access)</option>
                <option value="MANAGER">Manager (Full portfolio &amp; roster control)</option>
              </select>
            </div>

            <div>
              <div className="flex items-center justify-between mb-1.5">
                <label htmlFor="team-password" className="block text-xs font-medium text-ink-secondary">
                  Temporary Password
                </label>
                <button
                  type="button"
                  onClick={() => setPassword(generateTemporaryPassword())}
                  className="inline-flex items-center gap-1 text-[11px] font-medium text-accent hover:underline"
                >
                  <Wand2 className="h-3 w-3" />
                  Generate
                </button>
              </div>
              <div className="relative">
                <input
                  id="team-password"
                  type={showPassword ? 'text' : 'password'}
                  required
                  minLength={8}
                  maxLength={128}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Minimum 8 characters"
                  className={`${inputClass} pr-9 font-mono text-xs`}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  title={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute right-2 top-1/2 -translate-y-1/2 p-1 rounded text-ink-muted hover:text-ink"
                >
                  {showPassword ? <EyeOff className="h-3.5 w-3.5" /> : <Eye className="h-3.5 w-3.5" />}
                </button>
              </div>
            </div>

            <div className="pt-3 border-t border-line flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submitting || !fullName.trim() || !email.trim() || password.length < 8}
                className="inline-flex items-center gap-1.5 rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-50 transition-colors"
              >
                <UserPlus className="h-3.5 w-3.5" />
                {submitting ? 'Provisioning...' : 'Create & Send Invite'}
              </button>
            </div>
          </form>
        )}
      </Modal>
    </AppShell>
  );
}
