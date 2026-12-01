import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  CheckSquare,
  Clock,
  Inbox,
  Link2,
  RefreshCw,
} from 'lucide-react';
import { AppShell } from '../components/layout/AppShell';
import { TaskDetailDrawer } from '../components/tasks/TaskDetailDrawer';
import { PriorityBadge, StatusBadge, UserAvatar } from '../components/ui/Badges';
import api, { extractApiErrorMessage } from '../lib/api';
import { Link } from '../lib/router';
import type { TaskItem, TaskPriority } from '../types/api';

const PRIORITY_WEIGHT: Record<TaskPriority, number> = {
  URGENT: 4,
  HIGH: 3,
  MEDIUM: 2,
  LOW: 1,
};

type UrgencyBucketKey = 'OVERDUE' | 'DUE_SOON' | 'UPCOMING' | 'NO_DUE_DATE' | 'COMPLETED';

interface UrgencyBucket {
  key: UrgencyBucketKey;
  title: string;
  description: string;
  accentClasses: string;
  tasks: TaskItem[];
}

function compareTasksByUrgency(a: TaskItem, b: TaskItem): number {
  if (a.overdue !== b.overdue) {
    return a.overdue ? -1 : 1;
  }
  if (a.dueDate && b.dueDate && a.dueDate !== b.dueDate) {
    return a.dueDate.localeCompare(b.dueDate);
  }
  if (a.dueDate && !b.dueDate) return -1;
  if (!a.dueDate && b.dueDate) return 1;

  const priorityDiff = PRIORITY_WEIGHT[b.priority] - PRIORITY_WEIGHT[a.priority];
  if (priorityDiff !== 0) return priorityDiff;

  return b.updatedAt.localeCompare(a.updatedAt);
}

function daysUntilDate(isoDate: string): number {
  const now = new Date();
  const todayUtc = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
  const [year, month, day] = isoDate.split('-').map(Number);
  const targetUtc = Date.UTC(year, month - 1, day);
  return Math.round((targetUtc - todayUtc) / 86_400_000);
}

export function MyTasksPage() {
  const [tasks, setTasks] = useState<TaskItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [hideCompleted, setHideCompleted] = useState(false);
  const [activeTaskId, setActiveTaskId] = useState<string | null>(null);

  const fetchMyTasks = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const { data } = await api.get<TaskItem[]>('/tasks/my');
      setTasks(data);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to load your assigned tasks.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void fetchMyTasks();
  }, [fetchMyTasks]);

  const metrics = useMemo(() => {
    let overdue = 0;
    let dueSoon = 0;
    let blocked = 0;
    let completed = 0;

    for (const task of tasks) {
      if (task.status === 'DONE') {
        completed += 1;
        continue;
      }
      if (task.status === 'BLOCKED') {
        blocked += 1;
      }
      if (task.overdue) {
        overdue += 1;
      } else if (task.dueDate && daysUntilDate(task.dueDate) <= 7) {
        dueSoon += 1;
      }
    }

    return {
      total: tasks.length,
      active: tasks.length - completed,
      overdue,
      dueSoon,
      blocked,
      completed,
    };
  }, [tasks]);

  const buckets = useMemo<UrgencyBucket[]>(() => {
    const overdueList: TaskItem[] = [];
    const dueSoonList: TaskItem[] = [];
    const upcomingList: TaskItem[] = [];
    const noDueDateList: TaskItem[] = [];
    const completedList: TaskItem[] = [];

    for (const task of tasks) {
      if (task.status === 'DONE') {
        completedList.push(task);
        continue;
      }
      if (task.overdue) {
        overdueList.push(task);
      } else if (task.dueDate) {
        const diff = daysUntilDate(task.dueDate);
        if (diff <= 7) {
          dueSoonList.push(task);
        } else {
          upcomingList.push(task);
        }
      } else {
        noDueDateList.push(task);
      }
    }

    overdueList.sort(compareTasksByUrgency);
    dueSoonList.sort(compareTasksByUrgency);
    upcomingList.sort(compareTasksByUrgency);
    noDueDateList.sort(compareTasksByUrgency);
    completedList.sort((a, b) => b.updatedAt.localeCompare(a.updatedAt));

    const allBuckets: UrgencyBucket[] = [
      {
        key: 'OVERDUE',
        title: 'Overdue',
        description: 'Past due date and requiring immediate attention',
        accentClasses:
          'border-rose-200 bg-rose-50/70 text-rose-800 dark:border-rose-800/60 dark:bg-rose-950/45 dark:text-rose-200',
        tasks: overdueList,
      },
      {
        key: 'DUE_SOON',
        title: 'Due Today & Next 7 Days',
        description: 'Upcoming deadlines within the next week',
        accentClasses:
          'border-amber-200 bg-amber-50/70 text-amber-900 dark:border-amber-700/60 dark:bg-amber-950/40 dark:text-amber-200',
        tasks: dueSoonList,
      },
      {
        key: 'UPCOMING',
        title: 'Later',
        description: 'Scheduled beyond 7 days',
        accentClasses:
          'border-line bg-surface-chrome/70 text-ink',
        tasks: upcomingList,
      },
      {
        key: 'NO_DUE_DATE',
        title: 'No Due Date',
        description: 'Assigned tasks sorted by priority',
        accentClasses:
          'border-line bg-surface-chrome/70 text-ink',
        tasks: noDueDateList,
      },
      {
        key: 'COMPLETED',
        title: 'Completed',
        description: 'Recently finished tasks',
        accentClasses:
          'border-emerald-200 bg-emerald-50/60 text-emerald-800 dark:border-emerald-800/60 dark:bg-emerald-950/40 dark:text-emerald-200',
        tasks: completedList,
      },
    ];

    return allBuckets.filter((bucket) => {
      if (hideCompleted && bucket.key === 'COMPLETED') {
        return false;
      }
      return bucket.tasks.length > 0;
    });
  }, [tasks, hideCompleted]);

  return (
    <AppShell
      title="My Tasks"
      subtitle="Tasks assigned to you across active projects, prioritized by urgency and due date"
    >
      <div className="space-y-5">
        {/* Top Summary & Controls */}
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink-secondary shadow-card">
              <CheckSquare className="h-3.5 w-3.5 text-ink-muted" />
              <span className="font-mono font-semibold text-ink">{metrics.active}</span> active
            </span>
            <span
              className={`inline-flex items-center gap-1.5 rounded-lg border px-2.5 py-1 text-xs font-medium shadow-card ${
                metrics.overdue > 0
                  ? 'border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-800/60 dark:bg-rose-950/55 dark:text-rose-300'
                  : 'border-line bg-surface text-ink-secondary'
              }`}
            >
              <AlertTriangle className="h-3.5 w-3.5" />
              <span className="font-mono font-semibold">{metrics.overdue}</span> overdue
            </span>
            <span className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink-secondary shadow-card">
              <CalendarClock className="h-3.5 w-3.5 text-accent" />
              <span className="font-mono font-semibold text-ink">{metrics.dueSoon}</span> due within 7d
            </span>
            {metrics.blocked > 0 && (
              <span className="inline-flex items-center gap-1.5 rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/55 px-2.5 py-1 text-xs font-medium text-rose-700 dark:text-rose-300 shadow-card">
                <Clock className="h-3.5 w-3.5" />
                <span className="font-mono font-semibold">{metrics.blocked}</span> blocked
              </span>
            )}
            <span className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink-secondary shadow-card">
              <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600 dark:text-emerald-400" />
              <span className="font-mono font-semibold text-ink">{metrics.completed}</span> done
            </span>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <label className="inline-flex items-center gap-2 rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs text-ink-secondary cursor-pointer select-none shadow-card hover:bg-surface-hover hover:border-line-strong transition-colors">
              <input
                type="checkbox"
                checked={hideCompleted}
                onChange={(e) => setHideCompleted(e.target.checked)}
                className="rounded border-line-strong text-accent focus:ring-accent/30"
              />
              Hide Completed
            </label>

            <button
              type="button"
              onClick={() => void fetchMyTasks()}
              disabled={loading}
              className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs font-medium text-ink shadow-card hover:bg-surface-hover hover:border-line-strong disabled:opacity-50 transition-colors"
            >
              <RefreshCw className={`h-3.5 w-3.5 text-ink-secondary ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-3 text-xs text-rose-700 dark:text-rose-300">
            {error}
          </div>
        )}

        {loading && tasks.length === 0 ? (
          <div className="rounded-xl border border-line bg-surface p-10 text-center text-xs text-ink-secondary shadow-card">
            Loading your tasks across active projects...
          </div>
        ) : buckets.length === 0 ? (
          <div className="rounded-xl border border-line bg-surface p-10 text-center shadow-card">
            <Inbox className="h-8 w-8 text-ink-muted mx-auto mb-2" />
            <p className="text-sm font-medium text-ink">
              {tasks.length === 0
                ? 'No tasks assigned to you right now'
                : 'No active tasks matching this view'}
            </p>
            <p className="text-xs text-ink-secondary mt-1">
              {tasks.length === 0
                ? 'Explore active projects or all tasks to pick up work.'
                : 'Uncheck "Hide Completed" to review your finished tasks.'}
            </p>
          </div>
        ) : (
          <div className="space-y-4">
            {buckets.map((bucket) => (
              <section
                key={bucket.key}
                className="rounded-xl border border-line bg-surface shadow-card overflow-hidden"
              >
                <div
                  className={`px-4 py-2.5 border-b flex items-center justify-between gap-2 ${bucket.accentClasses}`}
                >
                  <div className="flex items-center gap-2 min-w-0">
                    <h2 className="text-xs font-semibold uppercase tracking-wider">
                      {bucket.title}
                    </h2>
                    <span className="font-mono text-[11px] px-1.5 py-0.5 rounded bg-surface/80 border border-current/20 font-semibold">
                      {bucket.tasks.length}
                    </span>
                  </div>
                  <span className="text-[11px] opacity-80 hidden sm:inline">
                    {bucket.description}
                  </span>
                </div>

                <div className="overflow-x-auto">
                  <table className="w-full text-left border-collapse">
                    <thead>
                      <tr className="bg-surface border-b border-line text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                        <th className="px-4 py-2">Key</th>
                        <th className="px-4 py-2">Project</th>
                        <th className="px-4 py-2">Title</th>
                        <th className="px-4 py-2">Status</th>
                        <th className="px-4 py-2">Priority</th>
                        <th className="px-4 py-2">Due Date</th>
                        <th className="px-4 py-2 text-right">Assignees</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-line text-xs">
                      {bucket.tasks.map((task) => {
                        const unfinishedBlockers = task.blockers.filter((b) => b.status !== 'DONE');
                        return (
                          <tr
                            key={task.id}
                            onClick={() => setActiveTaskId(task.id)}
                            className="cursor-pointer hover:bg-surface-hover transition-colors"
                          >
                            <td className="px-4 py-2.5 font-mono font-semibold text-ink whitespace-nowrap">
                              {task.taskKey}
                            </td>
                            <td className="px-4 py-2.5 whitespace-nowrap" onClick={(e) => e.stopPropagation()}>
                              <Link
                                to={`/projects/${task.projectId}`}
                                className="inline-flex items-center px-1.5 py-0.5 rounded-md border border-line bg-surface-subtle font-mono text-[11px] text-ink-secondary hover:border-line-strong hover:text-ink transition-colors"
                              >
                                {task.projectKey}
                              </Link>
                            </td>
                            <td className="px-4 py-2.5 min-w-[220px]">
                              <div className="font-medium text-ink">{task.title}</div>
                              {unfinishedBlockers.length > 0 && (
                                <div className="mt-0.5 inline-flex items-center gap-1 font-mono text-[11px] text-rose-700 dark:text-rose-300">
                                  <Link2 className="h-3 w-3" />
                                  Blocked by {unfinishedBlockers.map((b) => b.taskKey).join(', ')}
                                </div>
                              )}
                            </td>
                            <td className="px-4 py-2.5 whitespace-nowrap">
                              <StatusBadge status={task.status} />
                            </td>
                            <td className="px-4 py-2.5 whitespace-nowrap">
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
                            <td className="px-4 py-2.5 text-right whitespace-nowrap">
                              <div className="inline-flex items-center -space-x-1 justify-end">
                                {task.assignees.map((assignee) => (
                                  <UserAvatar key={assignee.id} user={assignee} size="xs" />
                                ))}
                              </div>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              </section>
            ))}
          </div>
        )}
      </div>

      <TaskDetailDrawer
        taskId={activeTaskId}
        open={Boolean(activeTaskId)}
        onClose={() => setActiveTaskId(null)}
        onSelectTask={(nextId) => setActiveTaskId(nextId)}
        onTaskUpdated={() => void fetchMyTasks()}
        onTaskDeleted={() => void fetchMyTasks()}
      />
    </AppShell>
  );
}
