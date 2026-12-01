import React, { useCallback, useEffect, useState } from 'react';
import { AlertCircle, Archive, ArrowUpRight, FolderKanban, Plus, Users } from 'lucide-react';
import { AppShell } from '../components/layout/AppShell';
import { ALL_TASK_STATUSES, STATUS_BAR_COLORS, UserAvatar } from '../components/ui/Badges';
import { Modal } from '../components/ui/Modal';
import { useAuth } from '../context/AuthContext';
import api, {
  PROJECTS_REFRESH_EVENT,
  extractApiErrorMessage,
  notifyAlertsChanged,
  notifyDashboardChanged,
  notifyProjectsChanged,
} from '../lib/api';
import { useRouter } from '../lib/router';
import type { CreateProjectPayload, ProjectSummary, UserSummary } from '../types/api';

export function ProjectsPage() {
  const { user } = useAuth();
  const { navigate } = useRouter();
  const isManager = user?.role === 'MANAGER';

  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [createOpen, setCreateOpen] = useState(false);
  const [users, setUsers] = useState<UserSummary[]>([]);
  const [loadingUsers, setLoadingUsers] = useState(false);
  const [projectKey, setProjectKey] = useState('');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [ownerId, setOwnerId] = useState('');
  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  const loadProjects = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const { data } = await api.get<ProjectSummary[]>('/projects', {
        params: isManager && includeArchived ? { includeArchived: true } : undefined,
      });
      setProjects(data);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to load projects.'));
    } finally {
      setLoading(false);
    }
  }, [isManager, includeArchived]);

  useEffect(() => {
    void loadProjects();
  }, [loadProjects]);

  useEffect(() => {
    const handleRefreshProjects = () => {
      void loadProjects();
    };
    window.addEventListener(PROJECTS_REFRESH_EVENT, handleRefreshProjects);
    return () => window.removeEventListener(PROJECTS_REFRESH_EVENT, handleRefreshProjects);
  }, [loadProjects]);

  const openCreateModal = async () => {
    setProjectKey('');
    setName('');
    setDescription('');
    setOwnerId(user?.id ?? '');
    setCreateError(null);
    setCreateOpen(true);
    setLoadingUsers(true);

    try {
      const { data } = await api.get<UserSummary[]>('/users');
      setUsers(data);
      if (!user?.id && data.length > 0) {
        setOwnerId(data[0].id);
      }
    } catch (err) {
      setCreateError(extractApiErrorMessage(err, 'Failed to load staff directory.'));
    } finally {
      setLoadingUsers(false);
    }
  };

  const handleCreateProject = async (e: React.FormEvent) => {
    e.preventDefault();
    setCreateError(null);
    setCreating(true);
    try {
      const payload: CreateProjectPayload = {
        projectKey: projectKey.trim().toUpperCase(),
        name: name.trim(),
        description: description.trim() || undefined,
        ownerId: ownerId || user?.id || undefined,
      };
      await api.post('/projects', payload);
      setCreateOpen(false);
      await loadProjects();
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setCreateError(extractApiErrorMessage(err, 'Could not create project.'));
    } finally {
      setCreating(false);
    }
  };

  const inputClass =
    'w-full rounded-lg border border-line bg-surface px-3 py-1.5 text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors';

  return (
    <AppShell
      title="Projects"
      subtitle={
        isManager
          ? 'Manage client retainers, ownership, and project membership'
          : 'Projects assigned to you'
      }
    >
      <div className="space-y-4">
        <div className="flex items-center justify-between gap-3 flex-wrap">
          <div className="flex items-center gap-3">
            <span className="font-mono text-xs text-ink-secondary">
              {projects.length} {projects.length === 1 ? 'project' : 'projects'}
            </span>

            {isManager && (
              <label className="inline-flex items-center gap-2 rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs text-ink-secondary cursor-pointer select-none shadow-card hover:bg-surface-hover hover:border-line-strong transition-colors">
                <input
                  type="checkbox"
                  checked={includeArchived}
                  onChange={(e) => setIncludeArchived(e.target.checked)}
                  className="rounded border-line-strong text-accent focus:ring-accent/30"
                />
                Include Archived
              </label>
            )}
          </div>

          {isManager && (
            <button
              type="button"
              onClick={() => void openCreateModal()}
              className="inline-flex items-center gap-1.5 rounded-lg bg-accent px-3 py-1.5 text-xs font-medium text-white shadow-sm hover:bg-accent-hover transition-colors focus:outline-none focus:ring-2 focus:ring-accent/40"
            >
              <Plus className="h-3.5 w-3.5" />
              New Project
            </button>
          )}
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-3 text-xs text-rose-700 dark:text-rose-300">
            {error}
          </div>
        )}

        {loading && projects.length === 0 ? (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {[1, 2, 3].map((n) => (
              <div
                key={n}
                className="h-44 rounded-xl border border-line bg-surface p-4 animate-pulse shadow-card"
              />
            ))}
          </div>
        ) : projects.length === 0 ? (
          <div className="rounded-xl border border-line bg-surface p-8 text-center shadow-card">
            <FolderKanban className="h-8 w-8 text-ink-muted mx-auto mb-2" />
            <p className="text-sm font-medium text-ink">No projects visible</p>
            <p className="text-xs text-ink-secondary mt-1">
              {isManager
                ? 'Create a new client project to start tracking tasks.'
                : 'Ask a manager to add you as a member of an active project.'}
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {projects.map((project) => (
              <button
                key={project.id}
                type="button"
                onClick={() => navigate(`/projects/${project.id}`)}
                className={`group text-left rounded-xl border bg-surface p-4 shadow-card flex flex-col justify-between transition-all duration-150 hover:-translate-y-0.5 hover:border-accent/60 hover:shadow-elevated focus:outline-none focus:ring-2 focus:ring-accent/30 ${
                  project.archived ? 'border-line bg-surface-subtle/40 opacity-85' : 'border-line'
                }`}
              >
                <div>
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-xs font-semibold px-2 py-0.5 rounded-md border border-line bg-surface-subtle text-ink">
                        {project.projectKey}
                      </span>
                      {project.archived && (
                        <span className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded-md border border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-700/60 dark:bg-amber-950/50 dark:text-amber-300 font-mono text-[10px] font-medium">
                          <Archive className="h-2.5 w-2.5" />
                          ARCHIVED
                        </span>
                      )}
                    </div>
                    <ArrowUpRight className="h-4 w-4 text-ink-muted group-hover:text-accent transition-colors shrink-0" />
                  </div>

                  <h3 className="mt-2.5 text-sm font-semibold text-ink group-hover:text-accent transition-colors">
                    {project.name}
                  </h3>
                  <p className="mt-1 text-xs text-ink-secondary line-clamp-2 min-h-[32px]">
                    {project.description || 'No project description provided.'}
                  </p>
                </div>

                <div className="mt-4 pt-3 border-t border-line space-y-2.5">
                  {/* Status mini-bar */}
                  <div className="h-1.5 w-full rounded-full bg-surface-subtle overflow-hidden flex">
                    {project.totalTasks > 0 &&
                      ALL_TASK_STATUSES.map((status) => {
                        const count = project.taskCounts[status] ?? 0;
                        if (count === 0) return null;
                        return (
                          <div
                            key={status}
                            style={{ width: `${(count / project.totalTasks) * 100}%` }}
                            className={`${STATUS_BAR_COLORS[status]} h-full`}
                          />
                        );
                      })}
                  </div>

                  <div className="flex items-center justify-between gap-2 text-xs text-ink-secondary">
                    <div className="flex items-center gap-1.5 min-w-0">
                      <UserAvatar user={project.owner} size="xs" />
                      <span className="truncate text-[11px]">{project.owner.fullName}</span>
                    </div>

                    <div className="flex items-center gap-3 font-mono text-[11px] text-ink-muted shrink-0">
                      <span className="inline-flex items-center gap-1">
                        <Users className="h-3 w-3 text-ink-muted" />
                        {project.memberCount}
                      </span>
                      <span>{project.totalTasks} tasks</span>
                    </div>
                  </div>
                </div>
              </button>
            ))}
          </div>
        )}
      </div>

      {/* Manager-only New Project Modal */}
      {isManager && (
        <Modal
          open={createOpen}
          onClose={() => setCreateOpen(false)}
          title="New Project"
          subtitle="Creates a client project with a unique uppercase key prefix for task numbering."
        >
          <form onSubmit={handleCreateProject} className="space-y-4">
            {createError && (
              <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
                <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                <span>{createError}</span>
              </div>
            )}

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              <div>
                <label htmlFor="proj-key" className="block text-xs font-medium text-ink-secondary mb-1.5">
                  Project Key
                </label>
                <input
                  id="proj-key"
                  type="text"
                  required
                  maxLength={10}
                  value={projectKey}
                  onChange={(e) => setProjectKey(e.target.value.toUpperCase())}
                  placeholder="FIN-CORE"
                  className={`${inputClass} font-mono text-xs uppercase`}
                />
              </div>

              <div className="sm:col-span-2">
                <label htmlFor="proj-name" className="block text-xs font-medium text-ink-secondary mb-1.5">
                  Project Name
                </label>
                <input
                  id="proj-name"
                  type="text"
                  required
                  maxLength={160}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="FinTech Core Ledger"
                  className={`${inputClass} text-sm`}
                />
              </div>
            </div>

            <div>
              <label htmlFor="proj-desc" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Description
              </label>
              <textarea
                id="proj-desc"
                rows={3}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Scope, client deliverables, or SLA notes..."
                className={`${inputClass} py-2 text-xs`}
              />
            </div>

            <div>
              <label htmlFor="proj-owner" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Project Owner
              </label>
              <select
                id="proj-owner"
                value={ownerId}
                disabled={loadingUsers}
                onChange={(e) => setOwnerId(e.target.value)}
                className={`${inputClass} text-xs disabled:opacity-60`}
              >
                {users.length === 0 && (
                  <option value={user?.id ?? ''}>
                    {loadingUsers ? 'Loading staff directory...' : user ? `${user.fullName} (${user.role})` : 'Select owner...'}
                  </option>
                )}
                {users.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.fullName} ({u.role})
                  </option>
                ))}
              </select>
            </div>

            <div className="pt-3 border-t border-line flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setCreateOpen(false)}
                className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={creating}
                className="rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-50 transition-colors"
              >
                {creating ? 'Creating...' : 'Create Project'}
              </button>
            </div>
          </form>
        </Modal>
      )}
    </AppShell>
  );
}
