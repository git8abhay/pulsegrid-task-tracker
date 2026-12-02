import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Archive,
  ArchiveRestore,
  ArrowLeft,
  Columns3,
  LayoutList,
  Link2,
  Pencil,
  Plus,
  Trash2,
  UserPlus,
  Users,
} from 'lucide-react';
import { AppShell } from '../components/layout/AppShell';
import { KanbanBoard } from '../components/tasks/KanbanBoard';
import { TaskDetailDrawer } from '../components/tasks/TaskDetailDrawer';
import {
  ALL_TASK_STATUSES,
  PriorityBadge,
  RoleBadge,
  StatusBadge,
  UserAvatar,
  getStatusLabel,
} from '../components/ui/Badges';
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
  CreateTaskPayload,
  ProjectDetail,
  ProjectMember,
  TaskItem,
  TaskPriority,
  TaskStatus,
  UpdateProjectPayload,
  UserSummary,
} from '../types/api';

export function ProjectDetailPage({ projectId }: { projectId: string }) {
  const { user } = useAuth();
  const isManager = user?.role === 'MANAGER';

  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [tasks, setTasks] = useState<TaskItem[]>([]);
  const [allUsers, setAllUsers] = useState<UserSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);

  const [statusFilter, setStatusFilter] = useState<TaskStatus | 'ALL'>('ALL');
  const [viewMode, setViewMode] = useState<'list' | 'board'>('list');
  const [boardError, setBoardError] = useState<string | null>(null);
  const [movingTaskId, setMovingTaskId] = useState<string | null>(null);

  // Edit Project modal state
  const [editOpen, setEditOpen] = useState(false);
  const [editName, setEditName] = useState('');
  const [editDescription, setEditDescription] = useState('');
  const [editOwnerId, setEditOwnerId] = useState('');
  const [savingProject, setSavingProject] = useState(false);
  const [editProjectError, setEditProjectError] = useState<string | null>(null);

  // Archive/Restore state
  const [togglingArchive, setTogglingArchive] = useState(false);

  // Add/Remove Member state
  const [addMemberOpen, setAddMemberOpen] = useState(false);
  const [loadingUsers, setLoadingUsers] = useState(false);
  const [selectedUserId, setSelectedUserId] = useState('');
  const [addingMember, setAddingMember] = useState(false);
  const [addMemberError, setAddMemberError] = useState<string | null>(null);
  const [memberToRemove, setMemberToRemove] = useState<ProjectMember | null>(null);
  const [removingMember, setRemovingMember] = useState(false);
  const [removeMemberError, setRemoveMemberError] = useState<string | null>(null);

  // Create Task modal state
  const [createTaskOpen, setCreateTaskOpen] = useState(false);
  const [taskTitle, setTaskTitle] = useState('');
  const [taskDescription, setTaskDescription] = useState('');
  const [taskPriority, setTaskPriority] = useState<TaskPriority>('MEDIUM');
  const [taskDueDate, setTaskDueDate] = useState('');
  const [taskAssigneeIds, setTaskAssigneeIds] = useState<string[]>([]);
  const [creatingTask, setCreatingTask] = useState(false);
  const [createTaskError, setCreateTaskError] = useState<string | null>(null);

  // Task detail drawer state
  const [activeTaskId, setActiveTaskId] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [projRes, tasksRes] = await Promise.all([
        api.get<ProjectDetail>(`/projects/${projectId}`),
        api.get<TaskItem[]>(`/projects/${projectId}/tasks`),
      ]);
      setProject(projRes.data);
      setTasks(tasksRes.data);

      if (isManager) {
        const usersRes = await api.get<UserSummary[]>('/users');
        setAllUsers(usersRes.data);
      }
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to load project details.'));
    } finally {
      setLoading(false);
    }
  }, [projectId, isManager]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const taskIdParam = params.get('taskId');
    if (taskIdParam) {
      setActiveTaskId(taskIdParam);
    }
    const handleOpenTask = (e: Event) => {
      const detail = (e as CustomEvent<{ taskId?: string }>).detail;
      if (detail?.taskId) {
        setActiveTaskId(detail.taskId);
      }
    };
    window.addEventListener('pulsegrid:open-task', handleOpenTask);
    return () => window.removeEventListener('pulsegrid:open-task', handleOpenTask);
  }, [projectId]);

  const availableUsersToAdd = useMemo(() => {
    if (!project) return [];
    const memberIds = new Set(project.members.map((m) => m.userId));
    return allUsers.filter((u) => !memberIds.has(u.id));
  }, [project, allUsers]);

  const filteredTasks = useMemo(() => {
    if (statusFilter === 'ALL') return tasks;
    return tasks.filter((t) => t.status === statusFilter);
  }, [tasks, statusFilter]);

  const handleMoveBoardTask = async (task: TaskItem, targetStatus: TaskStatus) => {
    const previousTasks = tasks;
    setBoardError(null);
    setMovingTaskId(task.id);
    setTasks((prev) =>
      prev.map((item) => (item.id === task.id ? { ...item, status: targetStatus } : item))
    );

    try {
      const { data } = await api.put<TaskItem>(`/tasks/${task.id}`, {
        title: task.title,
        description: task.description ?? null,
        priority: task.priority,
        dueDate: task.dueDate ?? null,
        status: targetStatus,
        assigneeIds: task.assignees.map((a) => a.id),
      });
      setTasks((prev) => prev.map((item) => (item.id === task.id ? data : item)));
      const refreshedProject = await api.get<ProjectDetail>(`/projects/${projectId}`);
      setProject(refreshedProject.data);
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setTasks(previousTasks);
      setBoardError(extractApiErrorMessage(err, `Failed to move ${task.taskKey} to ${getStatusLabel(targetStatus)}.`));
    } finally {
      setMovingTaskId(null);
    }
  };

  const openEditModal = async () => {
    if (!project) return;
    setEditName(project.name);
    setEditDescription(project.description ?? '');
    setEditOwnerId(project.owner.id);
    setEditProjectError(null);
    setActionError(null);
    setEditOpen(true);

    try {
      const usersRes = await api.get<UserSummary[]>('/users');
      setAllUsers(usersRes.data);
    } catch (err) {
      setEditProjectError(extractApiErrorMessage(err, 'Failed to load staff directory.'));
    }
  };

  const handleSaveProject = async (e: React.FormEvent) => {
    e.preventDefault();
    setEditProjectError(null);
    setActionError(null);
    setSavingProject(true);
    try {
      const payload: UpdateProjectPayload = {
        name: editName.trim(),
        description: editDescription.trim() || undefined,
        ownerId: editOwnerId || undefined,
      };
      await api.put<ProjectDetail>(`/projects/${projectId}`, payload);
      setEditOpen(false);
      await loadData();
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setEditProjectError(extractApiErrorMessage(err, 'Failed to update project.'));
    } finally {
      setSavingProject(false);
    }
  };

  const handleToggleArchive = async () => {
    if (!project) return;
    setActionError(null);
    setTogglingArchive(true);
    try {
      const endpoint = project.archived
        ? `/projects/${projectId}/restore`
        : `/projects/${projectId}/archive`;
      await api.patch<ProjectDetail>(endpoint);
      await loadData();
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setActionError(extractApiErrorMessage(err, 'Failed to update project archive status.'));
    } finally {
      setTogglingArchive(false);
    }
  };

  const openAddMemberModal = async () => {
    setSelectedUserId('');
    setAddMemberError(null);
    setActionError(null);
    setAddMemberOpen(true);
    setLoadingUsers(true);
    try {
      const usersRes = await api.get<UserSummary[]>('/users');
      setAllUsers(usersRes.data);
    } catch (err) {
      setAddMemberError(extractApiErrorMessage(err, 'Failed to load staff directory.'));
    } finally {
      setLoadingUsers(false);
    }
  };

  const handleAddMember = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedUserId) return;
    setAddMemberError(null);
    setActionError(null);
    setAddingMember(true);
    try {
      await api.post<ProjectDetail>(`/projects/${projectId}/members`, {
        userId: selectedUserId,
      });
      const refreshedProject = await api.get<ProjectDetail>(`/projects/${projectId}`);
      setProject(refreshedProject.data);
      setSelectedUserId('');
      setAddMemberOpen(false);
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setAddMemberError(extractApiErrorMessage(err, 'Failed to add member.'));
    } finally {
      setAddingMember(false);
    }
  };

  const handleConfirmRemoveMember = async () => {
    if (!memberToRemove) return;
    setRemoveMemberError(null);
    setActionError(null);
    setRemovingMember(true);
    try {
      await api.delete<ProjectDetail>(
        `/projects/${projectId}/members/${memberToRemove.userId}`
      );
      setMemberToRemove(null);
      await loadData();
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setRemoveMemberError(extractApiErrorMessage(err, 'Failed to remove project member.'));
    } finally {
      setRemovingMember(false);
    }
  };

  const openCreateTaskModal = () => {
    setTaskTitle('');
    setTaskDescription('');
    setTaskPriority('MEDIUM');
    setTaskDueDate('');
    setTaskAssigneeIds([]);
    setCreateTaskError(null);
    setCreateTaskOpen(true);
  };

  const toggleAssigneeSelection = (memberId: string) => {
    setTaskAssigneeIds((prev) =>
      prev.includes(memberId) ? prev.filter((id) => id !== memberId) : [...prev, memberId]
    );
  };

  const handleCreateTask = async (e: React.FormEvent) => {
    e.preventDefault();
    setCreateTaskError(null);
    setCreatingTask(true);
    try {
      const payload: CreateTaskPayload = {
        title: taskTitle.trim(),
        description: taskDescription.trim() || undefined,
        priority: taskPriority,
        dueDate: taskDueDate || null,
        assigneeIds: taskAssigneeIds,
      };
      await api.post<TaskItem>(`/projects/${projectId}/tasks`, payload);
      setCreateTaskOpen(false);
      await loadData();
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setCreateTaskError(extractApiErrorMessage(err, 'Could not create task.'));
    } finally {
      setCreatingTask(false);
    }
  };

  const inputClass =
    'w-full rounded-lg border border-line bg-surface px-3 py-1.5 text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors';

  return (
    <AppShell
      title={project ? `${project.projectKey} · ${project.name}` : 'Project Detail'}
      subtitle={project?.description ?? 'Project overview, members, and task roster'}
    >
      <div className="space-y-5">
        <div className="flex items-center justify-between gap-3">
          <Link
            to="/projects"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-ink-secondary hover:text-accent transition-colors"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Projects
          </Link>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-3 text-xs text-rose-700 dark:text-rose-300">
            {error}
          </div>
        )}

        {actionError && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-2.5 text-xs text-rose-700 dark:text-rose-300">
            {actionError}
          </div>
        )}

        {loading && !project ? (
          <div className="rounded-xl border border-line bg-surface p-8 text-center text-xs text-ink-secondary shadow-card">
            Loading project workspace...
          </div>
        ) : project ? (
          <>
            {/* Project Header Card */}
            <section className="rounded-xl border border-line bg-surface p-5 shadow-card">
              <div className="flex flex-col md:flex-row md:items-start md:justify-between gap-4">
                <div className="min-w-0">
                  <div className="flex items-center gap-2 flex-wrap">
                    <span className="font-mono text-xs font-semibold px-2 py-0.5 rounded-md border border-line bg-surface-subtle text-ink">
                      {project.projectKey}
                    </span>
                    {project.archived && (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md border border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-700/60 dark:bg-amber-950/50 dark:text-amber-300 font-mono text-[11px] font-medium">
                        <Archive className="h-3 w-3" />
                        ARCHIVED
                      </span>
                    )}
                    <span className="font-mono text-[11px] text-ink-muted">
                      {project.totalTasks} tasks · {project.members.length} members
                    </span>
                  </div>

                  <h2 className="mt-2 text-lg font-semibold text-ink">{project.name}</h2>
                  {project.description && (
                    <p className="mt-1 text-xs text-ink-secondary max-w-3xl">{project.description}</p>
                  )}

                  <div className="mt-3 flex items-center gap-2 text-xs text-ink-secondary">
                    <span>Owner:</span>
                    <UserAvatar user={project.owner} size="xs" />
                    <span className="font-medium text-ink">{project.owner.fullName}</span>
                  </div>
                </div>

                {isManager && (
                  <div className="flex items-center gap-2 flex-wrap shrink-0">
                    <button
                      type="button"
                      onClick={() => void openEditModal()}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink hover:bg-surface-hover hover:border-line-strong transition-colors"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                      Edit Project
                    </button>

                    <button
                      type="button"
                      disabled={togglingArchive}
                      onClick={() => void handleToggleArchive()}
                      className={`inline-flex items-center gap-1.5 rounded-lg border px-3 py-1.5 text-xs font-medium disabled:opacity-50 transition-colors ${
                        project.archived
                          ? 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100 dark:border-emerald-800/60 dark:bg-emerald-950/50 dark:text-emerald-300 dark:hover:bg-emerald-900/50'
                          : 'border-amber-200 bg-amber-50 text-amber-800 hover:bg-amber-100 dark:border-amber-700/60 dark:bg-amber-950/50 dark:text-amber-300 dark:hover:bg-amber-900/50'
                      }`}
                    >
                      {project.archived ? (
                        <>
                          <ArchiveRestore className="h-3.5 w-3.5" />
                          {togglingArchive ? 'Restoring...' : 'Restore Project'}
                        </>
                      ) : (
                        <>
                          <Archive className="h-3.5 w-3.5" />
                          {togglingArchive ? 'Archiving...' : 'Archive Project'}
                        </>
                      )}
                    </button>
                  </div>
                )}
              </div>
            </section>

            {/* Two-column body: Task List + Members Panel (Board expands to full width) */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
              {/* Project Tasks */}
              <section
                className={`${
                  viewMode === 'board' ? 'lg:col-span-12' : 'lg:col-span-8'
                } rounded-xl border border-line bg-surface shadow-card overflow-hidden`}
              >
                <div className="px-4 py-3 border-b border-line flex items-center justify-between gap-3 flex-wrap">
                  <div className="flex items-center gap-2 flex-wrap">
                    <h3 className="text-sm font-semibold text-ink">Project Tasks</h3>
                    <span className="font-mono text-xs text-ink-muted">
                      ({viewMode === 'board' ? tasks.length : filteredTasks.length})
                    </span>
                  </div>

                  <div className="flex items-center gap-2 flex-wrap">
                    <div
                      role="group"
                      aria-label="Task view mode"
                      className="inline-flex items-center rounded-lg border border-line bg-surface-chrome/70 p-0.5"
                    >
                      <button
                        type="button"
                        onClick={() => setViewMode('list')}
                        aria-pressed={viewMode === 'list'}
                        className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium transition-colors ${
                          viewMode === 'list'
                            ? 'bg-surface text-ink shadow-card border border-line'
                            : 'text-ink-secondary hover:text-ink'
                        }`}
                      >
                        <LayoutList className="h-3.5 w-3.5" />
                        List
                      </button>
                      <button
                        type="button"
                        onClick={() => setViewMode('board')}
                        aria-pressed={viewMode === 'board'}
                        className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium transition-colors ${
                          viewMode === 'board'
                            ? 'bg-surface text-ink shadow-card border border-line'
                            : 'text-ink-secondary hover:text-ink'
                        }`}
                      >
                        <Columns3 className="h-3.5 w-3.5" />
                        Board
                      </button>
                    </div>

                    <button
                      type="button"
                      onClick={openCreateTaskModal}
                      className="inline-flex items-center gap-1.5 rounded-lg bg-accent px-3 py-1.5 text-xs font-medium text-white shadow-sm hover:bg-accent-hover transition-colors focus:outline-none focus:ring-2 focus:ring-accent/40"
                    >
                      <Plus className="h-3.5 w-3.5" />
                      Create Task
                    </button>
                  </div>
                </div>

                {viewMode === 'board' ? (
                  <div className="p-3 sm:p-4">
                    <KanbanBoard
                      tasks={tasks}
                      onSelectTask={(id) => setActiveTaskId(id)}
                      onMoveTask={handleMoveBoardTask}
                      transitionError={boardError}
                      onDismissError={() => setBoardError(null)}
                      movingTaskId={movingTaskId}
                    />
                  </div>
                ) : (
                  <>
                    {/* Status filter pills */}
                    <div className="px-4 py-2 bg-surface-chrome/60 border-b border-line flex items-center gap-1.5 overflow-x-auto">
                      <button
                        type="button"
                        onClick={() => setStatusFilter('ALL')}
                        className={`px-2.5 py-1 rounded-lg text-xs font-medium whitespace-nowrap transition-colors ${
                          statusFilter === 'ALL'
                            ? 'bg-accent text-white shadow-sm'
                            : 'text-ink-secondary hover:text-ink hover:bg-surface-hover'
                        }`}
                      >
                        All ({tasks.length})
                      </button>
                      {ALL_TASK_STATUSES.map((status) => {
                        const count = project.taskCounts[status] ?? 0;
                        const active = statusFilter === status;
                        return (
                          <button
                            key={status}
                            type="button"
                            onClick={() => setStatusFilter(status)}
                            className={`px-2.5 py-1 rounded-lg text-xs font-medium whitespace-nowrap transition-colors ${
                              active
                                ? 'bg-accent text-white shadow-sm'
                                : 'text-ink-secondary hover:text-ink hover:bg-surface-hover'
                            }`}
                          >
                            {getStatusLabel(status)} ({count})
                          </button>
                        );
                      })}
                    </div>

                    <div className="overflow-x-auto">
                      <table className="w-full text-left border-collapse">
                        <thead>
                          <tr className="bg-surface border-b border-line text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                            <th className="px-4 py-2.5">Key</th>
                            <th className="px-4 py-2.5">Title</th>
                            <th className="px-4 py-2.5">Status</th>
                            <th className="px-4 py-2.5">Priority</th>
                            <th className="px-4 py-2.5">Due Date</th>
                            <th className="px-4 py-2.5 text-right">Assignees</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-line text-xs">
                          {filteredTasks.length === 0 ? (
                            <tr>
                              <td colSpan={6} className="px-4 py-8 text-center text-ink-secondary">
                                No tasks match this filter in {project.projectKey}.
                              </td>
                            </tr>
                          ) : (
                            filteredTasks.map((task) => {
                              const unfinishedBlockers = task.blockers.filter(
                                (b) => b.status !== 'DONE'
                              );
                              return (
                                <tr
                                  key={task.id}
                                  onClick={() => setActiveTaskId(task.id)}
                                  className="cursor-pointer hover:bg-surface-hover transition-colors"
                                >
                                  <td className="px-4 py-2.5 font-mono font-semibold text-ink whitespace-nowrap">
                                    {task.taskKey}
                                  </td>
                                  <td className="px-4 py-2.5 min-w-[200px]">
                                    <div className="font-medium text-ink">{task.title}</div>
                                    {unfinishedBlockers.length > 0 && (
                                      <div className="mt-1 inline-flex items-center gap-1 text-[11px] text-rose-700 dark:text-rose-300 font-mono">
                                        <Link2 className="h-3 w-3" />
                                        Blocked by {unfinishedBlockers.map((b) => b.taskKey).join(', ')}
                                      </div>
                                    )}
                                  </td>
                                  <td className="px-4 py-2.5">
                                    <StatusBadge status={task.status} />
                                  </td>
                                  <td className="px-4 py-2.5">
                                    <PriorityBadge priority={task.priority} />
                                  </td>
                                  <td className="px-4 py-2.5 font-mono whitespace-nowrap">
                                    {task.dueDate ? (
                                      <span
                                        className={
                                          task.overdue
                                            ? 'text-rose-700 dark:text-rose-400 font-semibold'
                                            : 'text-ink-secondary'
                                        }
                                      >
                                        {task.dueDate}
                                      </span>
                                    ) : (
                                      <span className="text-ink-muted">—</span>
                                    )}
                                  </td>
                                  <td className="px-4 py-2.5 text-right">
                                    {task.assignees.length === 0 ? (
                                      <span className="text-ink-muted">Unassigned</span>
                                    ) : (
                                      <div className="inline-flex items-center -space-x-1 justify-end">
                                        {task.assignees.map((assignee) => (
                                          <UserAvatar key={assignee.id} user={assignee} size="xs" />
                                        ))}
                                      </div>
                                    )}
                                  </td>
                                </tr>
                              );
                            })
                          )}
                        </tbody>
                      </table>
                    </div>
                  </>
                )}
              </section>

              {/* Project Members Panel */}
              <aside
                className={`${
                  viewMode === 'board' ? 'lg:col-span-12' : 'lg:col-span-4'
                } rounded-xl border border-line bg-surface shadow-card overflow-hidden`}
              >
                <div className="px-4 py-3 border-b border-line flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <Users className="h-4 w-4 text-ink-muted" />
                    <h3 className="text-sm font-semibold text-ink">Project Members</h3>
                    <span className="font-mono text-xs text-ink-muted">
                      ({project.members.length})
                    </span>
                  </div>
                  {isManager && (
                    <button
                      type="button"
                      onClick={() => void openAddMemberModal()}
                      className="inline-flex items-center gap-1 rounded-lg bg-accent px-2.5 py-1.5 text-xs font-medium text-white shadow-sm hover:bg-accent-hover transition-colors shrink-0"
                    >
                      <UserPlus className="h-3.5 w-3.5" />
                      Add Member
                    </button>
                  )}
                </div>

                {project.members.length === 0 ? (
                  <div className="px-4 py-6 text-center text-xs text-ink-secondary">
                    No members assigned to this project yet.
                  </div>
                ) : (
                  <ul className="divide-y divide-line">
                    {project.members.map((member) => {
                      const isOwner = member.userId === project.owner.id;
                      return (
                        <li
                          key={member.userId}
                          className="px-4 py-2.5 flex items-center justify-between gap-2 hover:bg-surface-hover/50 transition-colors"
                        >
                          <div className="flex items-center gap-2.5 min-w-0">
                            <UserAvatar user={member} size="sm" />
                            <div className="min-w-0">
                              <div className="flex items-center gap-1.5 flex-wrap">
                                <span className="text-xs font-medium text-ink truncate">
                                  {member.fullName}
                                </span>
                                {isOwner && (
                                  <span className="font-mono text-[10px] px-1.5 py-0.5 rounded bg-surface-subtle border border-line text-ink-secondary">
                                    OWNER
                                  </span>
                                )}
                              </div>
                              <p className="text-[11px] text-ink-secondary truncate">{member.email}</p>
                            </div>
                          </div>

                          <div className="flex items-center gap-2 shrink-0">
                            <RoleBadge role={member.role} />
                            {isManager && !isOwner && (
                              <button
                                type="button"
                                onClick={() => {
                                  setRemoveMemberError(null);
                                  setMemberToRemove(member);
                                }}
                                title={`Remove ${member.fullName} from project`}
                                aria-label={`Remove ${member.fullName}`}
                                className="p-1 rounded-md text-ink-muted hover:text-rose-600 dark:hover:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/50 transition-colors"
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                              </button>
                            )}
                          </div>
                        </li>
                      );
                    })}
                  </ul>
                )}
              </aside>
            </div>
          </>
        ) : null}
      </div>

      {/* Add Member Modal (Manager Only) */}
      {isManager && (
        <Modal
          open={addMemberOpen}
          onClose={() => setAddMemberOpen(false)}
          title="Add Project Member"
          subtitle={
            project
              ? `Grant a staff member access to ${project.projectKey} · ${project.name}`
              : undefined
          }
          maxWidthClass="max-w-md"
        >
          <form onSubmit={handleAddMember} className="space-y-4">
            {addMemberError && (
              <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
                <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                <span>{addMemberError}</span>
              </div>
            )}

            <div>
              <label htmlFor="add-member-select" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Staff Member
              </label>
              <select
                id="add-member-select"
                aria-label="Select user to add"
                value={selectedUserId}
                disabled={loadingUsers}
                onChange={(e) => {
                  setSelectedUserId(e.target.value);
                  setAddMemberError(null);
                }}
                className={`${inputClass} text-xs disabled:opacity-60`}
              >
                <option value="">
                  {loadingUsers
                    ? 'Loading staff directory...'
                    : availableUsersToAdd.length === 0
                      ? 'All staff users are already project members'
                      : 'Select staff member...'}
                </option>
                {availableUsersToAdd.map((candidate) => (
                  <option key={candidate.id} value={candidate.id}>
                    {candidate.fullName} ({candidate.role}) · {candidate.email}
                  </option>
                ))}
              </select>
            </div>

            <div className="pt-3 border-t border-line flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setAddMemberOpen(false)}
                className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={!selectedUserId || addingMember || loadingUsers}
                className="inline-flex items-center gap-1.5 rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-50 transition-colors"
              >
                <UserPlus className="h-3.5 w-3.5" />
                {addingMember ? 'Adding...' : 'Add Member'}
              </button>
            </div>
          </form>
        </Modal>
      )}

      {/* Edit Project Modal (Manager Only) */}
      {isManager && (
        <Modal
          open={editOpen}
          onClose={() => setEditOpen(false)}
          title="Edit Project"
          subtitle={project ? `Updating metadata for ${project.projectKey}` : undefined}
        >
          <form onSubmit={handleSaveProject} className="space-y-4">
            {editProjectError && (
              <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
                <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                <span>{editProjectError}</span>
              </div>
            )}

            <div>
              <label htmlFor="edit-proj-name" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Project Name
              </label>
              <input
                id="edit-proj-name"
                type="text"
                required
                maxLength={160}
                value={editName}
                onChange={(e) => setEditName(e.target.value)}
                className={`${inputClass} text-sm`}
              />
            </div>

            <div>
              <label htmlFor="edit-proj-desc" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Description
              </label>
              <textarea
                id="edit-proj-desc"
                rows={3}
                value={editDescription}
                onChange={(e) => setEditDescription(e.target.value)}
                className={`${inputClass} py-2 text-xs`}
              />
            </div>

            <div>
              <label htmlFor="edit-proj-owner" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Project Owner
              </label>
              <select
                id="edit-proj-owner"
                value={editOwnerId}
                onChange={(e) => setEditOwnerId(e.target.value)}
                className={`${inputClass} text-xs`}
              >
                {allUsers.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.fullName} ({u.role})
                  </option>
                ))}
              </select>
            </div>

            <div className="pt-3 border-t border-line flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setEditOpen(false)}
                className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={savingProject}
                className="rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-50 transition-colors"
              >
                {savingProject ? 'Saving...' : 'Save Changes'}
              </button>
            </div>
          </form>
        </Modal>
      )}

      {/* Member Removal Cascade Warning Modal (Manager Only) */}
      {isManager && (
        <Modal
          open={Boolean(memberToRemove)}
          onClose={() => setMemberToRemove(null)}
          title="Remove Project Member"
          maxWidthClass="max-w-md"
        >
          {memberToRemove && project && (
            <div className="space-y-4">
              {removeMemberError && (
                <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
                  <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                  <span>{removeMemberError}</span>
                </div>
              )}

              <div className="rounded-lg border border-amber-200 bg-amber-50 dark:border-amber-700/60 dark:bg-amber-950/40 p-3 flex items-start gap-2.5">
                <AlertTriangle className="h-4 w-4 text-amber-700 dark:text-amber-400 mt-0.5 shrink-0" />
                <div className="text-xs text-amber-900 dark:text-amber-200 space-y-1">
                  <p className="font-semibold">Cascading task unassignment warning</p>
                  <p>
                    Removing <span className="font-semibold">{memberToRemove.fullName}</span> from{' '}
                    <span className="font-mono font-semibold">{project.projectKey}</span> will
                    automatically unassign them from all tasks in this project and append{' '}
                    <span className="font-mono">UNASSIGNED</span> entries to each task&apos;s audit log.
                  </p>
                </div>
              </div>

              <div className="flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setMemberToRemove(null)}
                  className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={removingMember}
                  onClick={() => void handleConfirmRemoveMember()}
                  className="rounded-lg bg-rose-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50 transition-colors"
                >
                  {removingMember ? 'Removing...' : 'Confirm Remove'}
                </button>
              </div>
            </div>
          )}
        </Modal>
      )}

      {/* Create Task Modal (Project Members Only for Assignees) */}
      <Modal
        open={createTaskOpen}
        onClose={() => setCreateTaskOpen(false)}
        title="Create Task"
        subtitle={
          project
            ? `Starts in BACKLOG under ${project.projectKey}. Assignees are restricted to project members.`
            : undefined
        }
      >
        <form onSubmit={handleCreateTask} className="space-y-4">
          {createTaskError && (
            <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
              <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
              <span>{createTaskError}</span>
            </div>
          )}

          <div>
            <label htmlFor="task-title" className="block text-xs font-medium text-ink-secondary mb-1.5">
              Title
            </label>
            <input
              id="task-title"
              type="text"
              required
              maxLength={255}
              value={taskTitle}
              onChange={(e) => setTaskTitle(e.target.value)}
              placeholder="Implement reconciliation webhook retry"
              className={`${inputClass} text-sm`}
            />
          </div>

          <div>
            <label htmlFor="task-desc" className="block text-xs font-medium text-ink-secondary mb-1.5">
              Description
            </label>
            <textarea
              id="task-desc"
              rows={3}
              value={taskDescription}
              onChange={(e) => setTaskDescription(e.target.value)}
              placeholder="Acceptance criteria and technical notes..."
              className={`${inputClass} py-2 text-xs`}
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="task-priority" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Priority
              </label>
              <select
                id="task-priority"
                value={taskPriority}
                onChange={(e) => setTaskPriority(e.target.value as TaskPriority)}
                className={`${inputClass} text-xs`}
              >
                <option value="LOW">LOW</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </select>
            </div>

            <div>
              <label htmlFor="task-due" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Due Date
              </label>
              <input
                id="task-due"
                type="date"
                value={taskDueDate}
                onChange={(e) => setTaskDueDate(e.target.value)}
                className={`${inputClass} font-mono text-xs`}
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <span className="text-xs font-medium text-ink-secondary">
                Assignees (Project Members Only)
              </span>
              <span className="font-mono text-[11px] text-ink-muted">
                {taskAssigneeIds.length} selected
              </span>
            </div>
            <div className="max-h-36 overflow-y-auto rounded-lg border border-line divide-y divide-line">
              {project && project.members.length === 0 ? (
                <div className="px-3 py-2.5 text-xs text-ink-secondary">
                  No project members yet. Add members to assign tasks.
                </div>
              ) : (
                project?.members.map((member) => {
                  const checked = taskAssigneeIds.includes(member.userId);
                  return (
                    <label
                      key={member.userId}
                      className="flex items-center justify-between gap-2 px-3 py-2 text-xs hover:bg-surface-hover cursor-pointer transition-colors"
                    >
                      <div className="flex items-center gap-2 min-w-0">
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => toggleAssigneeSelection(member.userId)}
                          className="rounded border-line-strong text-accent focus:ring-accent/30"
                        />
                        <UserAvatar user={member} size="xs" />
                        <span className="font-medium text-ink truncate">{member.fullName}</span>
                      </div>
                      <span className="font-mono text-[10px] text-ink-muted">{member.role}</span>
                    </label>
                  );
                })
              )}
            </div>
          </div>

          <div className="pt-3 border-t border-line flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setCreateTaskOpen(false)}
              className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={creatingTask}
              className="rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-50 transition-colors"
            >
              {creatingTask ? 'Creating...' : 'Create Task'}
            </button>
          </div>
        </form>
      </Modal>

      <TaskDetailDrawer
        taskId={activeTaskId}
        open={Boolean(activeTaskId)}
        onClose={() => setActiveTaskId(null)}
        onSelectTask={(nextId) => setActiveTaskId(nextId)}
        onTaskUpdated={() => void loadData()}
        onTaskDeleted={() => void loadData()}
      />
    </AppShell>
  );
}
