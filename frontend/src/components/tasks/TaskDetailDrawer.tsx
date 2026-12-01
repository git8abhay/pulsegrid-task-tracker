import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  ArrowRight,
  Check,
  Link2,
  Lock,
  MessageSquarePlus,
  Plus,
  Save,
  ShieldAlert,
  Trash2,
  Unlock,
  X,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import api, { extractApiErrorMessage, notifyAlertsChanged, notifyDashboardChanged } from '../../lib/api';
import { Link } from '../../lib/router';
import type {
  PagedResponse,
  ProjectDetail,
  TaskActivityLog,
  TaskItem,
  TaskPriority,
  TaskStatus,
  UpdateTaskPayload,
} from '../../types/api';
import {
  ALL_TASK_PRIORITIES,
  PriorityBadge,
  StatusBadge,
  UserAvatar,
  getPriorityLabel,
  getStatusLabel,
} from '../ui/Badges';

interface TaskDetailDrawerProps {
  taskId: string | null;
  open: boolean;
  onClose: () => void;
  onSelectTask?: (taskId: string) => void;
  onTaskUpdated?: () => void;
  onTaskDeleted?: () => void;
}

function formatTimestamp(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function TaskDetailDrawer({
  taskId,
  open,
  onClose,
  onSelectTask,
  onTaskUpdated,
  onTaskDeleted,
}: TaskDetailDrawerProps) {
  const { user } = useAuth();
  const isManager = user?.role === 'MANAGER';

  const [task, setTask] = useState<TaskItem | null>(null);
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [projectTasks, setProjectTasks] = useState<TaskItem[]>([]);
  const [timeline, setTimeline] = useState<TaskActivityLog[]>([]);

  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);

  // Editable form fields
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [priority, setPriority] = useState<TaskPriority>('MEDIUM');
  const [dueDate, setDueDate] = useState('');
  const [assigneeIds, setAssigneeIds] = useState<string[]>([]);

  // Mutation states
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);
  const [saveSuccess, setSaveSuccess] = useState(false);

  const [transitioningTo, setTransitioningTo] = useState<TaskStatus | null>(null);
  const [transitionError, setTransitionError] = useState<string | null>(null);

  const [selectedBlockerId, setSelectedBlockerId] = useState('');
  const [addingBlocker, setAddingBlocker] = useState(false);
  const [removingBlockerId, setRemovingBlockerId] = useState<string | null>(null);
  const [blockerError, setBlockerError] = useState<string | null>(null);

  const [commentText, setCommentText] = useState('');
  const [postingComment, setPostingComment] = useState(false);
  const [commentError, setCommentError] = useState<string | null>(null);

  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  const syncFormFromTask = useCallback((loaded: TaskItem) => {
    setTitle(loaded.title);
    setDescription(loaded.description ?? '');
    setPriority(loaded.priority);
    setDueDate(loaded.dueDate ?? '');
    setAssigneeIds(loaded.assignees.map((a) => a.id));
  }, []);

  const loadDrawerData = useCallback(
    async (targetId: string) => {
      setLoading(true);
      setLoadError(null);
      setSaveError(null);
      setSaveSuccess(false);
      setTransitionError(null);
      setBlockerError(null);
      setCommentError(null);
      setDeleteError(null);
      setConfirmDelete(false);

      try {
        const [taskRes, timelineRes] = await Promise.all([
          api.get<TaskItem>(`/tasks/${targetId}`),
          api.get<TaskActivityLog[]>(`/tasks/${targetId}/timeline`),
        ]);
        const loadedTask = taskRes.data;
        setTask(loadedTask);
        syncFormFromTask(loadedTask);
        setTimeline(timelineRes.data);

        const [projRes, projTasksRes] = await Promise.all([
          api.get<ProjectDetail>(`/projects/${loadedTask.projectId}`),
          api.get<PagedResponse<TaskItem>>('/tasks', {
            params: { projectId: loadedTask.projectId, size: 100 },
          }),
        ]);
        setProject(projRes.data);
        setProjectTasks(projTasksRes.data.content);
        setSelectedBlockerId('');
      } catch (err) {
        setLoadError(extractApiErrorMessage(err, 'Failed to load task details.'));
      } finally {
        setLoading(false);
      }
    },
    [syncFormFromTask]
  );

  useEffect(() => {
    if (open && taskId) {
      void loadDrawerData(taskId);
    }
  }, [open, taskId, loadDrawerData]);

  useEffect(() => {
    if (!open) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, onClose]);

  const refreshTaskAndTimeline = useCallback(async (targetId: string, projectIdForRefresh?: string) => {
    const [taskRes, timelineRes] = await Promise.all([
      api.get<TaskItem>(`/tasks/${targetId}`),
      api.get<TaskActivityLog[]>(`/tasks/${targetId}/timeline`),
    ]);
    const refreshedTask = taskRes.data;
    setTask(refreshedTask);
    setTimeline(timelineRes.data);

    const pid = projectIdForRefresh ?? refreshedTask.projectId;
    if (pid) {
      const [projRes, projTasksRes] = await Promise.all([
        api.get<ProjectDetail>(`/projects/${pid}`),
        api.get<PagedResponse<TaskItem>>('/tasks', {
          params: { projectId: pid, size: 100 },
        }),
      ]);
      setProject(projRes.data);
      setProjectTasks(projTasksRes.data.content);
    }
    return refreshedTask;
  }, []);

  const isDirty = useMemo(() => {
    if (!task) return false;
    const currentAssignees = [...assigneeIds].sort().join(',');
    const originalAssignees = task.assignees
      .map((a) => a.id)
      .sort()
      .join(',');
    return (
      title.trim() !== task.title ||
      (description.trim() || '') !== (task.description ?? '') ||
      priority !== task.priority ||
      (dueDate || '') !== (task.dueDate ?? '') ||
      currentAssignees !== originalAssignees
    );
  }, [task, title, description, priority, dueDate, assigneeIds]);

  const unfinishedBlockers = useMemo(
    () => (task ? task.blockers.filter((b) => b.status !== 'DONE') : []),
    [task]
  );

  const blockerCandidates = useMemo(() => {
    if (!task) return [];
    const existingBlockerIds = new Set(task.blockers.map((b) => b.id));
    return projectTasks.filter((t) => t.id !== task.id && !existingBlockerIds.has(t.id));
  }, [task, projectTasks]);

  if (!open || !taskId) {
    return null;
  }

  const toggleAssignee = (memberId: string) => {
    setAssigneeIds((prev) =>
      prev.includes(memberId) ? prev.filter((id) => id !== memberId) : [...prev, memberId]
    );
  };

  const handleSaveFields = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!task) return;
    setSaving(true);
    setSaveError(null);
    setTransitionError(null);
    setSaveSuccess(false);
    try {
      const payload: UpdateTaskPayload = {
        title: title.trim(),
        description: description.trim() || null,
        priority,
        dueDate: dueDate || null,
        status: task.status,
        assigneeIds,
      };
      await api.put<TaskItem>(`/tasks/${task.id}`, payload);
      const refreshed = await refreshTaskAndTimeline(task.id, task.projectId);
      syncFormFromTask(refreshed);
      setSaveSuccess(true);
      onTaskUpdated?.();
      notifyAlertsChanged();
      notifyDashboardChanged();
    } catch (err) {
      setSaveError(extractApiErrorMessage(err, 'Failed to update task.'));
    } finally {
      setSaving(false);
    }
  };

  const handleStatusTransition = async (targetStatus: TaskStatus) => {
    if (!task) return;
    setTransitioningTo(targetStatus);
    setTransitionError(null);
    setSaveError(null);
    setSaveSuccess(false);
    try {
      const payload: UpdateTaskPayload = {
        title: title.trim() || task.title,
        description: description.trim() || null,
        priority,
        dueDate: dueDate || null,
        status: targetStatus,
        assigneeIds,
      };
      await api.put<TaskItem>(`/tasks/${task.id}`, payload);
      const refreshed = await refreshTaskAndTimeline(task.id, task.projectId);
      syncFormFromTask(refreshed);
      onTaskUpdated?.();
      notifyAlertsChanged();
      notifyDashboardChanged();
    } catch (err) {
      setTransitionError(extractApiErrorMessage(err, 'Status transition rejected by server.'));
    } finally {
      setTransitioningTo(null);
    }
  };

  const handleAddBlocker = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!task || !selectedBlockerId) return;
    setAddingBlocker(true);
    setBlockerError(null);
    try {
      await api.post(`/tasks/${task.id}/blockers/${selectedBlockerId}`);
      await refreshTaskAndTimeline(task.id, task.projectId);
      setSelectedBlockerId('');
      onTaskUpdated?.();
      notifyAlertsChanged();
      notifyDashboardChanged();
    } catch (err) {
      setBlockerError(extractApiErrorMessage(err, 'Could not add blocking dependency.'));
    } finally {
      setAddingBlocker(false);
    }
  };

  const handleRemoveBlocker = async (blockingTaskId: string) => {
    if (!task) return;
    setRemovingBlockerId(blockingTaskId);
    setBlockerError(null);
    try {
      await api.delete(`/tasks/${task.id}/blockers/${blockingTaskId}`);
      await refreshTaskAndTimeline(task.id, task.projectId);
      onTaskUpdated?.();
      notifyAlertsChanged();
      notifyDashboardChanged();
    } catch (err) {
      setBlockerError(extractApiErrorMessage(err, 'Could not remove blocking dependency.'));
    } finally {
      setRemovingBlockerId(null);
    }
  };

  const handleAddComment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!task || !commentText.trim()) return;
    setPostingComment(true);
    setCommentError(null);
    try {
      await api.post<TaskActivityLog>(`/tasks/${task.id}/comments`, {
        commentText: commentText.trim(),
      });
      await refreshTaskAndTimeline(task.id, task.projectId);
      setCommentText('');
      onTaskUpdated?.();
    } catch (err) {
      setCommentError(extractApiErrorMessage(err, 'Failed to post comment.'));
    } finally {
      setPostingComment(false);
    }
  };

  const handleDeleteTask = async () => {
    if (!task || !isManager) return;
    setDeleting(true);
    setDeleteError(null);
    try {
      await api.delete(`/tasks/${task.id}`);
      notifyAlertsChanged();
      notifyDashboardChanged();
      onTaskDeleted?.();
      onClose();
    } catch (err) {
      setDeleteError(extractApiErrorMessage(err, 'Failed to delete task.'));
      setConfirmDelete(false);
    } finally {
      setDeleting(false);
    }
  };

  const showDisabledDoneForBlockers =
    task !== null &&
    task.status === 'IN_REVIEW' &&
    unfinishedBlockers.length > 0 &&
    !task.allowedTransitions.includes('DONE');

  const unfinishedBlockerTooltip = `Blocked by unfinished tasks: ${unfinishedBlockers
    .map((b) => b.taskKey)
    .join(', ')}`;

  return (
    <div className="fixed inset-0 z-50 flex justify-end">
      <div className="fixed inset-0 bg-slate-900/30" onClick={onClose} aria-hidden="true" />

      <aside
        role="dialog"
        aria-modal="true"
        aria-label={task ? `Task ${task.taskKey}` : 'Task Detail'}
        className="relative z-10 w-full max-w-2xl bg-white border-l border-slate-200 h-full flex flex-col"
      >
        {/* Top Drawer Header */}
        <div className="px-5 py-3.5 border-b border-slate-200 flex items-center justify-between gap-3 shrink-0 bg-white">
          <div className="flex items-center gap-2.5 min-w-0 flex-wrap">
            {task ? (
              <>
                <span className="font-mono text-xs font-semibold px-2 py-0.5 rounded border border-slate-200 bg-slate-50 text-slate-900">
                  {task.taskKey}
                </span>
                <Link
                  to={`/projects/${task.projectId}`}
                  onClick={onClose}
                  className="text-xs font-medium text-slate-600 hover:text-slate-900 hover:underline truncate"
                >
                  {task.projectKey} · {task.projectName}
                </Link>
                {task.overdue && (
                  <span className="font-mono text-[10px] font-semibold px-1.5 py-0.5 rounded border border-rose-200 bg-rose-50 text-rose-700">
                    OVERDUE
                  </span>
                )}
              </>
            ) : (
              <span className="text-sm font-semibold text-slate-900">Task Detail</span>
            )}
          </div>

          <div className="flex items-center gap-1.5 shrink-0">
            {task && isManager && !confirmDelete && (
              <button
                type="button"
                onClick={() => setConfirmDelete(true)}
                className="inline-flex items-center gap-1 rounded-md border border-rose-200 bg-white px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
                Delete Task
              </button>
            )}

            <button
              type="button"
              onClick={onClose}
              aria-label="Close task drawer"
              className="p-1.5 rounded-md text-slate-500 hover:text-slate-800 hover:bg-slate-100"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        {/* Delete confirmation banner (Manager only) */}
        {confirmDelete && task && isManager && (
          <div className="px-5 py-2.5 bg-rose-50 border-b border-rose-200 flex items-center justify-between gap-3 shrink-0">
            <span className="text-xs font-medium text-rose-900">
              Permanently delete <span className="font-mono font-semibold">{task.taskKey}</span> and
              its audit timeline?
            </span>
            <div className="flex items-center gap-2 shrink-0">
              <button
                type="button"
                onClick={() => setConfirmDelete(false)}
                disabled={deleting}
                className="rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => void handleDeleteTask()}
                disabled={deleting}
                className="rounded-md bg-rose-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-rose-700 disabled:opacity-50"
              >
                {deleting ? 'Deleting...' : 'Confirm Delete'}
              </button>
            </div>
          </div>
        )}

        {/* Drawer Body */}
        <div className="flex-1 overflow-y-auto p-5 space-y-6">
          {loading && !task ? (
            <div className="py-16 text-center text-xs text-slate-500">
              Loading task details, dependencies, and timeline...
            </div>
          ) : loadError ? (
            <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700">
              {loadError}
            </div>
          ) : task ? (
            <>
              {deleteError && (
                <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                  <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                  <span>{deleteError}</span>
                </div>
              )}

              {/* State Machine & Legal Transitions */}
              <section className="rounded-lg border border-slate-200 bg-slate-50/70 p-4 space-y-3">
                <div className="flex items-center justify-between gap-3 flex-wrap">
                  <div className="flex items-center gap-2.5">
                    <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      Current Status
                    </span>
                    <StatusBadge status={task.status} />
                    {task.status === 'BLOCKED' && task.previousStatusBeforeBlock && (
                      <span className="text-[11px] text-slate-500 font-mono">
                        (was {getStatusLabel(task.previousStatusBeforeBlock)})
                      </span>
                    )}
                  </div>

                  <span className="font-mono text-[11px] text-slate-400">
                    Updated {formatTimestamp(task.updatedAt)}
                  </span>
                </div>

                {transitionError && (
                  <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                    <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                    <span>{transitionError}</span>
                  </div>
                )}

                <div className="flex items-center gap-2 flex-wrap">
                  <span className="text-[11px] font-medium text-slate-500 mr-1">
                    Legal transitions:
                  </span>
                  {task.allowedTransitions.map((targetStatus) => {
                    const isUnblock = task.status === 'BLOCKED';
                    const isDoneBlocked =
                      targetStatus === 'DONE' && unfinishedBlockers.length > 0;
                    const busy = transitioningTo === targetStatus;

                    const label = isUnblock
                      ? `Unblock -> ${getStatusLabel(targetStatus)}`
                      : `Move to ${getStatusLabel(targetStatus)}`;

                    const buttonClasses =
                      targetStatus === 'BLOCKED'
                        ? 'border-rose-200 bg-rose-50 text-rose-700 hover:bg-rose-100'
                        : isUnblock
                          ? 'border-indigo-200 bg-indigo-50 text-indigo-700 hover:bg-indigo-100'
                          : targetStatus === 'DONE'
                            ? 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                            : 'border-slate-200 bg-white text-slate-800 hover:bg-slate-100';

                    return (
                      <button
                        key={targetStatus}
                        type="button"
                        disabled={isDoneBlocked || transitioningTo !== null}
                        title={isDoneBlocked ? unfinishedBlockerTooltip : undefined}
                        onClick={() => void handleStatusTransition(targetStatus)}
                        className={`inline-flex items-center gap-1.5 rounded-md border px-2.5 py-1 text-xs font-medium transition-colors disabled:opacity-50 disabled:cursor-not-allowed ${buttonClasses}`}
                      >
                        {isUnblock && <Unlock className="h-3 w-3" />}
                        {busy ? 'Updating...' : label}
                      </button>
                    );
                  })}

                  {showDisabledDoneForBlockers && (
                    <button
                      type="button"
                      disabled
                      title={unfinishedBlockerTooltip}
                      className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-400 cursor-not-allowed"
                    >
                      <Lock className="h-3 w-3" />
                      Move to Done
                    </button>
                  )}
                </div>

                {showDisabledDoneForBlockers && (
                  <p className="text-[11px] text-rose-700 font-mono">
                    Cannot move to Done while blocked by unfinished tasks:{' '}
                    {unfinishedBlockers.map((b) => b.taskKey).join(', ')}
                  </p>
                )}
              </section>

              {/* Editable Task Details Form */}
              <form onSubmit={handleSaveFields} className="space-y-4">
                {saveError && (
                  <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                    <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                    <span>{saveError}</span>
                  </div>
                )}

                {saveSuccess && (
                  <div className="rounded-md border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-700 flex items-center gap-1.5">
                    <Check className="h-3.5 w-3.5" />
                    Changes saved and recorded in timeline.
                  </div>
                )}

                <div>
                  <label
                    htmlFor="drawer-task-title"
                    className="block text-xs font-medium text-slate-700 mb-1"
                  >
                    Title
                  </label>
                  <input
                    id="drawer-task-title"
                    type="text"
                    required
                    maxLength={255}
                    value={title}
                    onChange={(e) => {
                      setTitle(e.target.value);
                      setSaveSuccess(false);
                    }}
                    className="w-full rounded-md border border-slate-200 px-3 py-1.5 text-sm font-medium text-slate-900 focus:outline-none focus:border-slate-400"
                  />
                </div>

                <div>
                  <label
                    htmlFor="drawer-task-desc"
                    className="block text-xs font-medium text-slate-700 mb-1"
                  >
                    Description
                  </label>
                  <textarea
                    id="drawer-task-desc"
                    rows={3}
                    value={description}
                    onChange={(e) => {
                      setDescription(e.target.value);
                      setSaveSuccess(false);
                    }}
                    placeholder="Acceptance criteria, links, or technical notes..."
                    className="w-full rounded-md border border-slate-200 px-3 py-2 text-xs text-slate-900 focus:outline-none focus:border-slate-400"
                  />
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label
                      htmlFor="drawer-task-priority"
                      className="block text-xs font-medium text-slate-700 mb-1"
                    >
                      Priority
                    </label>
                    <select
                      id="drawer-task-priority"
                      value={priority}
                      onChange={(e) => {
                        setPriority(e.target.value as TaskPriority);
                        setSaveSuccess(false);
                      }}
                      className="w-full rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs text-slate-900 focus:outline-none focus:border-slate-400"
                    >
                      {ALL_TASK_PRIORITIES.map((p) => (
                        <option key={p} value={p}>
                          {getPriorityLabel(p)}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div>
                    <label
                      htmlFor="drawer-task-due"
                      className="block text-xs font-medium text-slate-700 mb-1"
                    >
                      Due Date
                    </label>
                    <div className="flex items-center gap-1.5">
                      <input
                        id="drawer-task-due"
                        type="date"
                        value={dueDate}
                        onChange={(e) => {
                          setDueDate(e.target.value);
                          setSaveSuccess(false);
                        }}
                        className="flex-1 rounded-md border border-slate-200 px-3 py-1.5 font-mono text-xs text-slate-900 focus:outline-none focus:border-slate-400"
                      />
                      {dueDate && (
                        <button
                          type="button"
                          onClick={() => {
                            setDueDate('');
                            setSaveSuccess(false);
                          }}
                          title="Clear due date"
                          className="rounded-md border border-slate-200 px-2 py-1.5 text-xs text-slate-500 hover:bg-slate-50"
                        >
                          Clear
                        </button>
                      )}
                    </div>
                  </div>
                </div>

                {/* Assignees restricted to project members */}
                <div>
                  <div className="flex items-center justify-between mb-1.5">
                    <span className="text-xs font-medium text-slate-700">
                      Assignees (Project Members Only)
                    </span>
                    <span className="font-mono text-[11px] text-slate-400">
                      {assigneeIds.length} assigned
                    </span>
                  </div>
                  <div className="max-h-36 overflow-y-auto rounded-md border border-slate-200 divide-y divide-slate-100">
                    {project?.members.map((member) => {
                      const checked = assigneeIds.includes(member.userId);
                      return (
                        <label
                          key={member.userId}
                          className="flex items-center justify-between gap-2 px-3 py-2 text-xs hover:bg-slate-50 cursor-pointer"
                        >
                          <div className="flex items-center gap-2 min-w-0">
                            <input
                              type="checkbox"
                              checked={checked}
                              onChange={() => {
                                toggleAssignee(member.userId);
                                setSaveSuccess(false);
                              }}
                              className="rounded border-slate-300 text-slate-900 focus:ring-0"
                            />
                            <UserAvatar user={member} size="xs" />
                            <span className="font-medium text-slate-800 truncate">
                              {member.fullName}
                            </span>
                          </div>
                          <span className="font-mono text-[10px] text-slate-400">
                            {member.role}
                          </span>
                        </label>
                      );
                    })}
                  </div>
                </div>

                <div className="flex items-center justify-between gap-3 pt-1">
                  <div className="font-mono text-[11px] text-slate-400">
                    Created {formatTimestamp(task.createdAt)}
                    {task.completedAt && ` · Completed ${formatTimestamp(task.completedAt)}`}
                  </div>
                  <button
                    type="submit"
                    disabled={!isDirty || saving || !title.trim()}
                    className="inline-flex items-center gap-1.5 rounded-md bg-slate-900 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-40"
                  >
                    <Save className="h-3.5 w-3.5" />
                    {saving ? 'Saving...' : 'Save Changes'}
                  </button>
                </div>
              </form>

              {/* Blockers Section */}
              <section className="pt-4 border-t border-slate-200 space-y-3">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <Link2 className="h-4 w-4 text-slate-500" />
                    <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                      Blocking Dependencies ({task.blockers.length})
                    </h3>
                  </div>
                  <span className="text-[11px] text-slate-400">Same project · DFS cycle-safe</span>
                </div>

                {blockerError && (
                  <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                    <ShieldAlert className="h-4 w-4 mt-0.5 shrink-0" />
                    <span>{blockerError}</span>
                  </div>
                )}

                {task.blockers.length === 0 ? (
                  <div className="rounded-md border border-slate-200 bg-slate-50/70 px-3 py-2.5 text-xs text-slate-500">
                    No blocking tasks. Add a prerequisite task below if this item depends on another
                    task in {task.projectKey}.
                  </div>
                ) : (
                  <ul className="rounded-md border border-slate-200 divide-y divide-slate-100">
                    {task.blockers.map((blocker) => (
                      <li
                        key={blocker.id}
                        className="px-3 py-2 flex items-center justify-between gap-2 text-xs"
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          {onSelectTask ? (
                            <button
                              type="button"
                              onClick={() => onSelectTask(blocker.id)}
                              className="font-mono font-semibold text-slate-900 hover:underline shrink-0"
                            >
                              {blocker.taskKey}
                            </button>
                          ) : (
                            <span className="font-mono font-semibold text-slate-900 shrink-0">
                              {blocker.taskKey}
                            </span>
                          )}
                          <span className="text-slate-700 truncate">{blocker.title}</span>
                        </div>

                        <div className="flex items-center gap-2 shrink-0">
                          <StatusBadge status={blocker.status} />
                          <PriorityBadge priority={blocker.priority} />
                          <button
                            type="button"
                            disabled={removingBlockerId === blocker.id}
                            onClick={() => void handleRemoveBlocker(blocker.id)}
                            title={`Remove blocker ${blocker.taskKey}`}
                            aria-label={`Remove blocker ${blocker.taskKey}`}
                            className="p-1 rounded text-slate-400 hover:text-rose-600 hover:bg-rose-50 disabled:opacity-40"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </li>
                    ))}
                  </ul>
                )}

                <form onSubmit={handleAddBlocker} className="flex items-center gap-2">
                  <select
                    aria-label="Add blocking task"
                    value={selectedBlockerId}
                    onChange={(e) => {
                      setSelectedBlockerId(e.target.value);
                      setBlockerError(null);
                    }}
                    className="flex-1 min-w-0 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-800 focus:outline-none focus:border-slate-400"
                  >
                    <option value="">
                      {blockerCandidates.length === 0
                        ? `No other tasks available in ${task.projectKey}`
                        : `Select a blocking task in ${task.projectKey}...`}
                    </option>
                    {blockerCandidates.map((candidate) => (
                      <option key={candidate.id} value={candidate.id}>
                        {candidate.taskKey} · {candidate.title} ({getStatusLabel(candidate.status)})
                      </option>
                    ))}
                  </select>
                  <button
                    type="submit"
                    disabled={!selectedBlockerId || addingBlocker}
                    className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40 shrink-0"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    {addingBlocker ? 'Adding...' : 'Add Blocker'}
                  </button>
                </form>
              </section>

              {/* Append-Only Activity Timeline */}
              <section className="pt-4 border-t border-slate-200 space-y-3">
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-600">
                    Activity Timeline ({timeline.length})
                  </h3>
                  <span className="font-mono text-[10px] text-slate-400">
                    APPEND-ONLY AUDIT LOG
                  </span>
                </div>

                <div className="space-y-3">
                  {timeline.map((entry) => (
                    <TimelineRow key={entry.id} entry={entry} />
                  ))}
                </div>

                <form onSubmit={handleAddComment} className="pt-2 space-y-2">
                  {commentError && (
                    <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
                      <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
                      <span>{commentError}</span>
                    </div>
                  )}
                  <div className="flex gap-2 items-start">
                    <textarea
                      rows={2}
                      value={commentText}
                      onChange={(e) => setCommentText(e.target.value)}
                      placeholder="Write an immutable comment on this task..."
                      aria-label="Add comment"
                      className="flex-1 rounded-md border border-slate-200 px-3 py-2 text-xs text-slate-900 placeholder:text-slate-400 focus:outline-none focus:border-slate-400"
                    />
                    <button
                      type="submit"
                      disabled={!commentText.trim() || postingComment}
                      className="inline-flex items-center gap-1.5 rounded-md bg-slate-900 px-3 py-2 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-40 shrink-0"
                    >
                      <MessageSquarePlus className="h-3.5 w-3.5" />
                      {postingComment ? 'Posting...' : 'Comment'}
                    </button>
                  </div>
                </form>
              </section>
            </>
          ) : null}
        </div>
      </aside>
    </div>
  );
}

function TimelineRow({ entry }: { entry: TaskActivityLog }) {
  return (
    <div className="flex items-start gap-2.5 text-xs">
      <div className="mt-0.5">
        <UserAvatar user={entry.actor} size="xs" />
      </div>

      <div className="flex-1 min-w-0">
        <div className="flex items-baseline justify-between gap-2 flex-wrap">
          <div className="text-slate-700 leading-snug">
            <span className="font-semibold text-slate-900">{entry.actor.fullName}</span>{' '}
            <TimelineSummary entry={entry} />
          </div>
          <span className="font-mono text-[10px] text-slate-400 shrink-0">
            {formatTimestamp(entry.createdAt)}
          </span>
        </div>

        {entry.eventType === 'COMMENT' && entry.commentText && (
          <div className="mt-1.5 rounded-md border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-800 whitespace-pre-wrap leading-relaxed">
            {entry.commentText}
          </div>
        )}
      </div>
    </div>
  );
}

function TimelineSummary({ entry }: { entry: TaskActivityLog }) {
  switch (entry.eventType) {
    case 'CREATED':
      return <span>created this task</span>;
    case 'STATUS_CHANGED':
      return (
        <span className="inline-flex items-center gap-1 flex-wrap">
          <span>changed status</span>
          <span className="font-mono text-[11px] px-1.5 py-0.2 rounded bg-slate-100 text-slate-700">
            {entry.oldValue}
          </span>
          <ArrowRight className="h-3 w-3 text-slate-400 inline" />
          <span className="font-mono text-[11px] px-1.5 py-0.2 rounded bg-slate-900 text-white">
            {entry.newValue}
          </span>
        </span>
      );
    case 'FIELD_CHANGED':
      return (
        <span className="inline-flex items-center gap-1 flex-wrap">
          <span>
            updated <span className="font-mono font-medium text-slate-900">{entry.fieldName}</span>
          </span>
          <span className="font-mono text-[11px] px-1.5 py-0.2 rounded bg-slate-100 text-slate-600 line-through max-w-[160px] truncate">
            {entry.oldValue ?? 'empty'}
          </span>
          <ArrowRight className="h-3 w-3 text-slate-400 inline" />
          <span className="font-mono text-[11px] px-1.5 py-0.2 rounded bg-slate-100 text-slate-900 max-w-[160px] truncate">
            {entry.newValue ?? 'empty'}
          </span>
        </span>
      );
    case 'ASSIGNED':
      return (
        <span>
          assigned <span className="font-medium text-slate-900">{entry.newValue}</span>
        </span>
      );
    case 'UNASSIGNED':
      return (
        <span>
          unassigned <span className="font-medium text-slate-900">{entry.oldValue}</span>
        </span>
      );
    case 'BLOCKER_ADDED':
      return (
        <span>
          added blocker{' '}
          <span className="font-mono font-semibold text-rose-700">{entry.newValue}</span>
        </span>
      );
    case 'BLOCKER_REMOVED':
      return (
        <span>
          removed blocker{' '}
          <span className="font-mono font-semibold text-slate-800">{entry.oldValue}</span>
        </span>
      );
    case 'COMMENT':
      return <span>commented</span>;
    default:
      return <span>updated task</span>;
  }
}
