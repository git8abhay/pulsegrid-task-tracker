import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Check,
  CheckCircle2,
  Copy,
  Eye,
  EyeOff,
  FolderKanban,
  MailCheck,
  Pencil,
  Save,
  Search,
  ShieldAlert,
  Trash2,
  UserPlus,
  Users,
  Wand2,
} from 'lucide-react';
import { AppShell } from '../components/layout/AppShell';
import { RoleBadge, UserAvatar } from '../components/ui/Badges';
import { Modal } from '../components/ui/Modal';
import { useAuth } from '../context/AuthContext';
import api, {
  extractApiErrorMessage,
  notifyAlertsChanged,
  notifyDashboardChanged,
  notifyProjectsChanged,
} from '../lib/api';
import { Link } from '../lib/router';
import type {
  CreateUserPayload,
  CreateUserResponse,
  ProjectSummary,
  Role,
  TeamMemberOverview,
  UpdateUserPayload,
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
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [searchQuery, setSearchQuery] = useState('');

  // Add Member modal state
  const [modalOpen, setModalOpen] = useState(false);
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState<Role>('MEMBER');
  const [password, setPassword] = useState('');
  const [createProjectIds, setCreateProjectIds] = useState<string[]>([]);
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [createdResult, setCreatedResult] = useState<{
    response: CreateUserResponse;
    rawPassword: string;
  } | null>(null);
  const [copied, setCopied] = useState(false);

  // Edit Member modal state
  const [editingMember, setEditingMember] = useState<TeamMemberOverview | null>(null);
  const [editName, setEditName] = useState('');
  const [editRole, setEditRole] = useState<Role>('MEMBER');
  const [editProjectIds, setEditProjectIds] = useState<string[]>([]);
  const [savingEdit, setSavingEdit] = useState(false);
  const [editError, setEditError] = useState<string | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deletingMember, setDeletingMember] = useState(false);

  const loadTeam = useCallback(async () => {
    if (!isManager) return;
    setLoading(true);
    setError(null);
    try {
      const [teamRes, projRes] = await Promise.all([
        api.get<TeamMemberOverview[]>('/users/team'),
        api.get<ProjectSummary[]>('/projects'),
      ]);
      setMembers(teamRes.data);
      setProjects(
        [...projRes.data].sort((a, b) => a.projectKey.localeCompare(b.projectKey))
      );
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
            Only workspace managers can view the full team provisioning directory and manage members.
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
    setCreateProjectIds([]);
    setShowPassword(false);
    setSubmitError(null);
    setCreatedResult(null);
    setCopied(false);
    setModalOpen(true);
  };

  const toggleCreateProject = (projectId: string) => {
    setCreateProjectIds((prev) =>
      prev.includes(projectId) ? prev.filter((id) => id !== projectId) : [...prev, projectId]
    );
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
        projectIds: createProjectIds,
      };
      const { data } = await api.post<CreateUserResponse>('/users', payload);
      setCreatedResult({ response: data, rawPassword: trimmedPassword });
      await loadTeam();
      notifyProjectsChanged();
      notifyDashboardChanged();
      notifyAlertsChanged();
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

  const openEditMemberModal = (member: TeamMemberOverview) => {
    setEditingMember(member);
    setEditName(member.fullName);
    setEditRole(member.role);
    const keySet = new Set(member.assignedProjectKeys);
    setEditProjectIds(projects.filter((p) => keySet.has(p.projectKey)).map((p) => p.id));
    setEditError(null);
    setConfirmDelete(false);
  };

  const toggleEditProject = (projectId: string) => {
    setEditProjectIds((prev) =>
      prev.includes(projectId) ? prev.filter((id) => id !== projectId) : [...prev, projectId]
    );
  };

  const handleSaveEditMember = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingMember || !editName.trim()) return;
    setSavingEdit(true);
    setEditError(null);
    try {
      const payload: UpdateUserPayload = {
        name: editName.trim(),
        role: editRole,
        projectIds: editProjectIds,
      };
      await api.put<TeamMemberOverview>(`/users/${editingMember.id}`, payload);
      setEditingMember(null);
      await loadTeam();
      notifyProjectsChanged();
      notifyDashboardChanged();
      notifyAlertsChanged();
    } catch (err) {
      setEditError(extractApiErrorMessage(err, 'Failed to update team member.'));
    } finally {
      setSavingEdit(false);
    }
  };

  const handleDeleteMember = async () => {
    if (!editingMember || editingMember.id === user?.id) return;
    setDeletingMember(true);
    setEditError(null);
    try {
      await api.delete(`/users/${editingMember.id}`);
      setEditingMember(null);
      setConfirmDelete(false);
      await loadTeam();
      notifyProjectsChanged();
      notifyDashboardChanged();
      notifyAlertsChanged();
    } catch (err) {
      setEditError(extractApiErrorMessage(err, 'Failed to delete team member.'));
    } finally {
      setDeletingMember(false);
    }
  };

  const inputClass =
    'w-full rounded-lg border border-line bg-surface px-3 py-1.5 text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors';

  const editingSelf = editingMember?.id === user?.id;

  return (
    <AppShell
      title="Team"
      subtitle="Manage workspace members, roles, project assignments, and onboarding"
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
                  <th className="px-4 py-2.5 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line text-xs">
                {loading ? (
                  <tr>
                    <td colSpan={6} className="px-4 py-10 text-center text-ink-secondary">
                      Loading workspace team...
                    </td>
                  </tr>
                ) : filteredMembers.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="px-4 py-10 text-center text-ink-secondary">
                      No team members match your search.
                    </td>
                  </tr>
                ) : (
                  filteredMembers.map((member) => {
                    const isSelf = member.id === user?.id;
                    return (
                      <tr key={member.id} className="hover:bg-surface-hover/60 transition-colors">
                        <td className="px-4 py-3 whitespace-nowrap">
                          <div className="flex items-center gap-2.5">
                            <UserAvatar user={member} size="sm" />
                            <div className="flex items-center gap-1.5">
                              <span className="font-medium text-ink">{member.fullName}</span>
                              {isSelf && (
                                <span className="font-mono text-[10px] px-1.5 py-0.5 rounded bg-surface-subtle border border-line text-ink-muted">
                                  YOU
                                </span>
                              )}
                            </div>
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
                        <td className="px-4 py-3 text-right whitespace-nowrap">
                          <button
                            type="button"
                            onClick={() => openEditMemberModal(member)}
                            aria-label={`Edit ${member.fullName}`}
                            className="inline-flex items-center gap-1 rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink hover:bg-surface-hover hover:border-line-strong transition-colors"
                          >
                            <Pencil className="h-3 w-3 text-ink-muted" />
                            Edit
                          </button>
                        </td>
                      </tr>
                    );
                  })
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
            : 'Create an account, assign initial projects, and send login credentials'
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

            {/* Assign to Projects Multi-Select Checkboxes */}
            <div>
              <div className="flex items-center justify-between mb-1.5">
                <span className="text-xs font-medium text-ink-secondary flex items-center gap-1.5">
                  <FolderKanban className="h-3.5 w-3.5 text-ink-muted" />
                  Assign to Projects ({createProjectIds.length})
                </span>
                {projects.length > 0 && (
                  <button
                    type="button"
                    onClick={() =>
                      setCreateProjectIds(
                        createProjectIds.length === projects.length
                          ? []
                          : projects.map((p) => p.id)
                      )
                    }
                    className="text-[11px] font-medium text-accent hover:underline"
                  >
                    {createProjectIds.length === projects.length ? 'Clear all' : 'Select all'}
                  </button>
                )}
              </div>
              {projects.length === 0 ? (
                <div className="rounded-lg border border-line bg-surface-subtle/50 px-3 py-2 text-xs text-ink-muted">
                  No active projects available.
                </div>
              ) : (
                <div className="max-h-36 overflow-y-auto rounded-lg border border-line divide-y divide-line">
                  {projects.map((project) => {
                    const checked = createProjectIds.includes(project.id);
                    return (
                      <label
                        key={project.id}
                        className="flex items-center justify-between gap-2 px-3 py-2 text-xs cursor-pointer hover:bg-surface-hover transition-colors"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <input
                            type="checkbox"
                            checked={checked}
                            onChange={() => toggleCreateProject(project.id)}
                            className="rounded border-line-strong text-accent focus:ring-accent/30"
                          />
                          <span className="font-mono font-semibold text-ink shrink-0">
                            {project.projectKey}
                          </span>
                          <span className="text-ink-secondary truncate">{project.name}</span>
                        </div>
                      </label>
                    );
                  })}
                </div>
              )}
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

      {/* Edit Member Modal */}
      <Modal
        open={editingMember !== null}
        onClose={() => {
          if (!savingEdit && !deletingMember) {
            setEditingMember(null);
            setConfirmDelete(false);
          }
        }}
        title="Edit Team Member"
        subtitle={editingMember ? editingMember.email : undefined}
        maxWidthClass="max-w-md"
      >
        {editingMember && (
          <form onSubmit={handleSaveEditMember} className="space-y-4">
            {editError && (
              <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
                <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                <span>{editError}</span>
              </div>
            )}

            <div>
              <label htmlFor="edit-member-name" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Full Name
              </label>
              <input
                id="edit-member-name"
                type="text"
                required
                maxLength={120}
                value={editName}
                onChange={(e) => setEditName(e.target.value)}
                className={`${inputClass} text-sm`}
              />
            </div>

            <div>
              <label htmlFor="edit-member-role" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Role
              </label>
              <select
                id="edit-member-role"
                value={editRole}
                disabled={editingSelf}
                onChange={(e) => setEditRole(e.target.value as Role)}
                className={`${inputClass} text-xs disabled:opacity-60 disabled:cursor-not-allowed`}
              >
                <option value="MEMBER">Member (Project-scoped delivery access)</option>
                <option value="MANAGER">Manager (Full portfolio &amp; roster control)</option>
              </select>
              {editingSelf && (
                <p className="text-[11px] text-ink-muted mt-1">
                  You cannot demote your own active manager account.
                </p>
              )}
            </div>

            <div>
              <div className="flex items-center justify-between mb-1.5">
                <span className="text-xs font-medium text-ink-secondary flex items-center gap-1.5">
                  <FolderKanban className="h-3.5 w-3.5 text-ink-muted" />
                  Assigned Projects ({editProjectIds.length})
                </span>
                {projects.length > 0 && (
                  <button
                    type="button"
                    onClick={() =>
                      setEditProjectIds(
                        editProjectIds.length === projects.length ? [] : projects.map((p) => p.id)
                      )
                    }
                    className="text-[11px] font-medium text-accent hover:underline"
                  >
                    {editProjectIds.length === projects.length ? 'Clear all' : 'Select all'}
                  </button>
                )}
              </div>
              <p className="text-[11px] text-ink-muted mb-2">
                Removing a project immediately revokes member access and unassigns their tasks in that project.
              </p>

              {projects.length === 0 ? (
                <div className="rounded-lg border border-line bg-surface-subtle/50 px-3 py-2 text-xs text-ink-muted">
                  No active projects available.
                </div>
              ) : (
                <div className="max-h-44 overflow-y-auto rounded-lg border border-line divide-y divide-line">
                  {projects.map((project) => {
                    const checked = editProjectIds.includes(project.id);
                    return (
                      <label
                        key={project.id}
                        className="flex items-center justify-between gap-2 px-3 py-2 text-xs cursor-pointer hover:bg-surface-hover transition-colors"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <input
                            type="checkbox"
                            checked={checked}
                            onChange={() => toggleEditProject(project.id)}
                            className="rounded border-line-strong text-accent focus:ring-accent/30"
                          />
                          <span className="font-mono font-semibold text-ink shrink-0">
                            {project.projectKey}
                          </span>
                          <span className="text-ink-secondary truncate">{project.name}</span>
                        </div>
                      </label>
                    );
                  })}
                </div>
              )}
            </div>

            {!editingSelf && (
              <div className="rounded-xl border border-rose-200/80 dark:border-rose-800/50 bg-rose-50/40 dark:bg-rose-950/20 p-3 space-y-2">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-1.5 text-xs font-semibold text-rose-700 dark:text-rose-300">
                    <AlertTriangle className="h-3.5 w-3.5 shrink-0" />
                    <span>Danger Zone</span>
                  </div>
                  {!confirmDelete && (
                    <button
                      type="button"
                      onClick={() => setConfirmDelete(true)}
                      className="inline-flex items-center gap-1 rounded-lg border border-rose-200 dark:border-rose-800/60 bg-surface px-2.5 py-1 text-xs font-medium text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950/50 transition-colors"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Delete Member
                    </button>
                  )}
                </div>

                {confirmDelete && (
                  <div className="pt-1 space-y-2">
                    <p className="text-[11px] text-rose-700 dark:text-rose-300 leading-snug">
                      Permanently delete <strong>{editingMember.fullName}</strong>? They will be removed from all projects and unassigned from all tasks.
                    </p>
                    <div className="flex items-center justify-end gap-2">
                      <button
                        type="button"
                        disabled={deletingMember}
                        onClick={() => setConfirmDelete(false)}
                        className="rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink-secondary hover:text-ink transition-colors"
                      >
                        Cancel
                      </button>
                      <button
                        type="button"
                        disabled={deletingMember}
                        onClick={() => void handleDeleteMember()}
                        className="inline-flex items-center gap-1 rounded-lg bg-rose-600 px-3 py-1 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50 transition-colors"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        {deletingMember ? 'Deleting...' : 'Confirm Delete'}
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}

            <div className="pt-3 border-t border-line flex justify-end gap-2">
              <button
                type="button"
                disabled={savingEdit || deletingMember}
                onClick={() => setEditingMember(null)}
                className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={savingEdit || deletingMember || !editName.trim()}
                className="inline-flex items-center gap-1.5 rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-50 transition-colors"
              >
                <Save className="h-3.5 w-3.5" />
                {savingEdit ? 'Saving...' : 'Save Changes'}
              </button>
            </div>
          </form>
        )}
      </Modal>
    </AppShell>
  );
}
