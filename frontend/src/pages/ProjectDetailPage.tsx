import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Archive,
  ArchiveRestore,
  ArrowLeft,
  Link2,
  Pencil,
  Plus,
  Trash2,
  UserPlus,
  Users,
} from 'lucide-react';
import { AppShell } from '../components/layout/AppShell';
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
import api, { extractApiErrorMessage, notifyAlertsChanged, notifyDashboardChanged } from '../lib/api';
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

  const availableUsersToAdd = useMemo(() => {
    if (!project) return [];
    const memberIds = new Set(project.members.map((m) => m.userId));
    return allUsers.filter((u) => !memberIds.has(u.id));
  }, [project, allUsers]);

  const filteredTasks = useMemo(() => {
    if (statusFilter === 'ALL') return tasks;
    return tasks.filter((t) => t.status === statusFilter);
  }, [tasks, statusFilter]);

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
      notifyDashboardChanged();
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
    } catch (err) {
      setCreateTaskError(extractApiErrorMessage(err, 'Could not create task.'));
    } finally {
      setCreatingTask(false);
    }
  };

  return (
    <AppShell
      title={project ? `${project.projectKey} · ${project.name}` : 'Project Detail'}
      subtitle={project?.description ?? 'Project overview, members, and task roster'}
    >
      <div className="space-y-5">
        <div className="flex items-center justify-between gap-3">
          <Link
            to="/projects"
            className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-600 hover:text-slate-900"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Projects
          </Link>
        </div>

        {error && (
          <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700">
            {error}
          </div>
        )}

        {actionError && (
          <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-2.5 text-xs text-rose-700">
            {actionError}
          </div>
        )}

        {loading && !project ? (
          <div className="rounded-lg border border-slate-200 bg-white p-8 text-center text-xs text-slate-500">
            Loading project workspace...
          </div>
        ) : project ? (
          <>
            {/* Project Header Card */}
            <section className="rounded-lg border border-slate-200 bg-white p-5">
              <div className="flex flex-col md:flex-row md:items-start md:justify-between gap-4">
                <div className="min-w-0">
                  <div className="flex items-center gap-2 flex-wrap">
                    <span className="font-mono text-xs font-semibold px-2 py-0.5 rounded border border-slate-200 bg-slate-50 text-slate-800">
                      {project.projectKey}
                    </span>
                    {project.archived && (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded border border-amber-200 bg-amber-50 font-mono text-[11px] font-medium text-amber-700">
                        <Archive className="h-3 w-3" />
                        ARCHIVED
                      </span>
                    )}
                    <span className="font-mono text-[11px] text-slate-400">
                      {project.totalTasks} tasks · {project.members.length} members
                    </span>
                  </div>

                  <h2 className="mt-2 text-lg font-semibold text-slate-900">{project.name}</h2>
                  {project.description && (
                    <p className="mt-1 text-xs text-slate-600 max-w-3xl">{project.description}</p>
                  )}

                  <div className="mt-3 flex items-center gap-2 text-xs text-slate-500">
                    <span>Owner:</span>
                    <UserAvatar user={project.owner} size="xs" />
                    <span className="font-medium text-slate-800">{project.owner.fullName}</span>
                  </div>
                </div>

                {isManager && (
                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={() => void openEditModal()}
                      className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                      Edit Project
                    </button>

                    <button
                      type="button"
                      disabled={togglingArchive}
                      onClick={() => void handleToggleArchive()}
                      className={`inline-flex items-center gap-1.5 rounded-md border px-3 py-1.5 text-xs font-medium disabled:opacity-50 ${
                        project.archived
                          ? 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                          : 'border-amber-200 bg-amber-50 text-amber-800 hover:bg-amber-100'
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

            {/* Two-column body: Task List + Members Panel */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
              {/* Project Task List */}
              <section className="lg:col-span-8 rounded-lg border border-slate-200 bg-white overflow-hidden">
                <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between gap-3 flex-wrap">
                  <div className="flex items-center gap-2 flex-wrap">
                    <h3 className="text-sm font-semibold text-slate-900">Project Tasks</h3>
                    <span className="font-mono text-xs text-slate-400">({filteredTasks.length})</span>
                  </div>

                  <button
                    type="button"
                    onClick={openCreateTaskModal}
                    className="inline-flex items-center gap-1.5 rounded-md bg-slate-900 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    Create Task
                  </button>
                </div>

                {/* Status filter pills */}
                <div className="px-4 py-2 bg-slate-50 border-b border-slate-200 flex items-center gap-1.5 overflow-x-auto">
                  <button
                    type="button"
                    onClick={() => setStatusFilter('ALL')}
                    className={`px-2.5 py-1 rounded-md text-xs font-medium whitespace-nowrap ${
                      statusFilter === 'ALL'
                        ? 'bg-slate-900 text-white'
                        : 'text-slate-600 hover:bg-slate-200/70'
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
                        className={`px-2.5 py-1 rounded-md text-xs font-medium whitespace-nowrap ${
                          active
                            ? 'bg-slate-900 text-white'
                            : 'text-slate-600 hover:bg-slate-200/70'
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
                      <tr className="bg-white border-b border-slate-200 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                        <th className="px-4 py-2.5">Key</th>
                        <th className="px-4 py-2.5">Title</th>
                        <th className="px-4 py-2.5">Status</th>
                        <th className="px-4 py-2.5">Priority</th>
                        <th className="px-4 py-2.5">Due Date</th>
                        <th className="px-4 py-2.5 text-right">Assignees</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100 text-xs">
                      {filteredTasks.length === 0 ? (
                        <tr>
                          <td colSpan={6} className="px-4 py-8 text-center text-slate-500">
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
                              className="cursor-pointer hover:bg-slate-50/70"
                            >
                              <td className="px-4 py-2.5 font-mono font-medium text-slate-800 whitespace-nowrap">
                                {task.taskKey}
                              </td>
                              <td className="px-4 py-2.5 min-w-[200px]">
                                <div className="font-medium text-slate-900">{task.title}</div>
                                {unfinishedBlockers.length > 0 && (
                                  <div className="mt-1 inline-flex items-center gap-1 text-[11px] text-rose-700 font-mono">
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
                                        ? 'text-rose-700 font-semibold'
                                        : 'text-slate-600'
                                    }
                                  >
                                    {task.dueDate}
                                  </span>
                                ) : (
                                  <span className="text-slate-400">—</span>
                                )}
                              </td>
                              <td className="px-4 py-2.5 text-right">
                                {task.assignees.length === 0 ? (
                                  <span className="text-slate-400">Unassigned</span>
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
              </section>

              {/* Project Members Panel */}
              <aside className="lg:col-span-4 rounded-lg border border-slate-200 bg-white overflow-hidden">
                <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <Users className="h-4 w-4 text-slate-500" />
                    <h3 className="text-sm font-semibold text-slate-900">Project Members</h3>
                    <span className="font-mono text-xs text-slate-500">
                      ({project.members.length})
                    </span>
                  </div>
                  {isManager && (
                    <button
                      type="button"
                      onClick={() => void openAddMemberModal()}
                      className="inline-flex items-center gap-1 rounded-md bg-slate-900 px-2.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 shrink-0"
                    >
                      <UserPlus className="h-3.5 w-3.5" />
                      Add Member
                    </button>
                  )}
                </div>

                <ul className="divide-y divide-slate-100">
                  {project.members.map((member) => {
                    const isOwner = member.userId === project.owner.id;
                    return (
                      <li
                        key={member.userId}
                        className="px-4 py-2.5 flex items-center justify-between gap-2"
                      >
                        <div className="flex items-center gap-2.5 min-w-0">
                          <UserAvatar user={member} size="sm" />
                          <div className="min-w-0">
                            <div className="flex items-center gap-1.5 flex-wrap">
                              <span className="text-xs font-medium text-slate-900 truncate">
                                {member.fullName}
                              </span>
                              {isOwner && (
                                <span className="font-mono text-[10px] px-1.5 py-0.2 rounded bg-slate-100 border border-slate-200 text-slate-600">
                                  OWNER
                                </span>
                              )}
                            </div>
                            <p className="text-[11px] text-slate-500 truncate">{member.email}</p>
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
                              className="p-1 rounded text-slate-400 hover:text-rose-600 hover:bg-rose-50"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </li>
                    );
                  })}
                </ul>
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
              <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                <span>{addMemberError}</span>
              </div>
            )}

            <div>
              <label htmlFor="add-member-select" className="block text-xs font-medium text-slate-700 mb-1">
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
                className="w-full rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs text-slate-900 focus:outline-none focus:border-slate-400 disabled:opacity-60"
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

            <div className="pt-2 border-t border-slate-100 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setAddMemberOpen(false)}
                className="rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={!selectedUserId || addingMember || loadingUsers}
                className="inline-flex items-center gap-1.5 rounded-md bg-slate-900 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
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
              <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                <span>{editProjectError}</span>
              </div>
            )}

            <div>
              <label htmlFor="edit-proj-name" className="block text-xs font-medium text-slate-700 mb-1">
                Project Name
              </label>
              <input
                id="edit-proj-name"
                type="text"
                required
                maxLength={160}
                value={editName}
                onChange={(e) => setEditName(e.target.value)}
                className="w-full rounded-md border border-slate-200 px-3 py-1.5 text-sm text-slate-900 focus:outline-none focus:border-slate-400"
              />
            </div>

            <div>
              <label htmlFor="edit-proj-desc" className="block text-xs font-medium text-slate-700 mb-1">
                Description
              </label>
              <textarea
                id="edit-proj-desc"
                rows={3}
                value={editDescription}
                onChange={(e) => setEditDescription(e.target.value)}
                className="w-full rounded-md border border-slate-200 px-3 py-2 text-xs text-slate-900 focus:outline-none focus:border-slate-400"
              />
            </div>

            <div>
              <label htmlFor="edit-proj-owner" className="block text-xs font-medium text-slate-700 mb-1">
                Project Owner
              </label>
              <select
                id="edit-proj-owner"
                value={editOwnerId}
                onChange={(e) => setEditOwnerId(e.target.value)}
                className="w-full rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs text-slate-900 focus:outline-none focus:border-slate-400"
              >
                {allUsers.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.fullName} ({u.role})
                  </option>
                ))}
              </select>
            </div>

            <div className="pt-2 border-t border-slate-100 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setEditOpen(false)}
                className="rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={savingProject}
                className="rounded-md bg-slate-900 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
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
                <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                  <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                  <span>{removeMemberError}</span>
                </div>
              )}

              <div className="rounded-md border border-amber-200 bg-amber-50 p-3 flex items-start gap-2.5">
                <AlertTriangle className="h-4 w-4 text-amber-700 mt-0.5 shrink-0" />
                <div className="text-xs text-amber-900 space-y-1">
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
                  className="rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  disabled={removingMember}
                  onClick={() => void handleConfirmRemoveMember()}
                  className="rounded-md bg-rose-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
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
            <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
              <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
              <span>{createTaskError}</span>
            </div>
          )}

          <div>
            <label htmlFor="task-title" className="block text-xs font-medium text-slate-700 mb-1">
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
              className="w-full rounded-md border border-slate-200 px-3 py-1.5 text-sm text-slate-900 focus:outline-none focus:border-slate-400"
            />
          </div>

          <div>
            <label htmlFor="task-desc" className="block text-xs font-medium text-slate-700 mb-1">
              Description
            </label>
            <textarea
              id="task-desc"
              rows={3}
              value={taskDescription}
              onChange={(e) => setTaskDescription(e.target.value)}
              placeholder="Acceptance criteria and technical notes..."
              className="w-full rounded-md border border-slate-200 px-3 py-2 text-xs text-slate-900 focus:outline-none focus:border-slate-400"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="task-priority" className="block text-xs font-medium text-slate-700 mb-1">
                Priority
              </label>
              <select
                id="task-priority"
                value={taskPriority}
                onChange={(e) => setTaskPriority(e.target.value as TaskPriority)}
                className="w-full rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs text-slate-900 focus:outline-none focus:border-slate-400"
              >
                <option value="LOW">LOW</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </select>
            </div>

            <div>
              <label htmlFor="task-due" className="block text-xs font-medium text-slate-700 mb-1">
                Due Date
              </label>
              <input
                id="task-due"
                type="date"
                value={taskDueDate}
                onChange={(e) => setTaskDueDate(e.target.value)}
                className="w-full rounded-md border border-slate-200 px-3 py-1.5 font-mono text-xs text-slate-900 focus:outline-none focus:border-slate-400"
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <span className="text-xs font-medium text-slate-700">
                Assignees (Project Members Only)
              </span>
              <span className="font-mono text-[11px] text-slate-400">
                {taskAssigneeIds.length} selected
              </span>
            </div>
            <div className="max-h-36 overflow-y-auto rounded-md border border-slate-200 divide-y divide-slate-100">
              {project && project.members.length === 0 ? (
                <div className="px-3 py-2.5 text-xs text-slate-500">
                  No project members yet. Add members to assign tasks.
                </div>
              ) : (
                project?.members.map((member) => {
                  const checked = taskAssigneeIds.includes(member.userId);
                  return (
                    <label
                      key={member.userId}
                      className="flex items-center justify-between gap-2 px-3 py-2 text-xs hover:bg-slate-50 cursor-pointer"
                    >
                      <div className="flex items-center gap-2 min-w-0">
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => toggleAssigneeSelection(member.userId)}
                          className="rounded border-slate-300 text-slate-900 focus:ring-0"
                        />
                        <UserAvatar user={member} size="xs" />
                        <span className="font-medium text-slate-800 truncate">{member.fullName}</span>
                      </div>
                      <span className="font-mono text-[10px] text-slate-400">{member.role}</span>
                    </label>
                  );
                })
              )}
            </div>
          </div>

          <div className="pt-2 border-t border-slate-100 flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setCreateTaskOpen(false)}
              className="rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={creatingTask}
              className="rounded-md bg-slate-900 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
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
