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
        accentClasses: 'border-rose-200 bg-rose-50/60 text-rose-800',
        tasks: overdueList,
      },
      {
        key: 'DUE_SOON',
        title: 'Due Today & Next 7 Days',
        description: 'Upcoming deadlines within the next week',
        accentClasses: 'border-amber-200 bg-amber-50/60 text-amber-800',
        tasks: dueSoonList,
      },
      {
        key: 'UPCOMING',
        title: 'Later',
        description: 'Scheduled beyond 7 days',
        accentClasses: 'border-slate-200 bg-slate-50 text-slate-700',
        tasks: upcomingList,
      },
      {
        key: 'NO_DUE_DATE',
        title: 'No Due Date',
        description: 'Assigned tasks sorted by priority',
        accentClasses: 'border-slate-200 bg-slate-50 text-slate-700',
        tasks: noDueDateList,
      },
      {
        key: 'COMPLETED',
        title: 'Completed',
        description: 'Recently finished tasks',
        accentClasses: 'border-emerald-200 bg-emerald-50/50 text-emerald-800',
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
            <span className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700">
              <CheckSquare className="h-3.5 w-3.5 text-slate-500" />
              <span className="font-mono font-semibold text-slate-900">{metrics.active}</span> active
            </span>
            <span
              className={`inline-flex items-center gap-1.5 rounded-md border px-2.5 py-1 text-xs font-medium ${
                metrics.overdue > 0
                  ? 'border-rose-200 bg-rose-50 text-rose-700'
                  : 'border-slate-200 bg-white text-slate-600'
              }`}
            >
              <AlertTriangle className="h-3.5 w-3.5" />
              <span className="font-mono font-semibold">{metrics.overdue}</span> overdue
            </span>
            <span className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700">
              <CalendarClock className="h-3.5 w-3.5 text-amber-600" />
              <span className="font-mono font-semibold text-slate-900">{metrics.dueSoon}</span> due
              within 7d
            </span>
            {metrics.blocked > 0 && (
              <span className="inline-flex items-center gap-1.5 rounded-md border border-rose-200 bg-rose-50 px-2.5 py-1 text-xs font-medium text-rose-700">
                <Clock className="h-3.5 w-3.5" />
                <span className="font-mono font-semibold">{metrics.blocked}</span> blocked
              </span>
            )}
            <span className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-600">
              <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />
              <span className="font-mono font-semibold text-slate-900">{metrics.completed}</span>{' '}
              done
            </span>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <label className="inline-flex items-center gap-2 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-700 cursor-pointer select-none hover:bg-slate-50">
              <input
                type="checkbox"
                checked={hideCompleted}
                onChange={(e) => setHideCompleted(e.target.checked)}
                className="rounded border-slate-300 text-slate-900 focus:ring-0"
              />
              Hide Completed
            </label>

            <button
              type="button"
              onClick={() => void fetchMyTasks()}
              disabled={loading}
              className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>
        </div>

        {error && (
          <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700">
            {error}
          </div>
        )}

        {loading && tasks.length === 0 ? (
          <div className="rounded-lg border border-slate-200 bg-white p-10 text-center text-xs text-slate-500">
            Loading your tasks across active projects...
          </div>
        ) : buckets.length === 0 ? (
          <div className="rounded-lg border border-slate-200 bg-white p-10 text-center">
            <Inbox className="h-8 w-8 text-slate-300 mx-auto mb-2" />
            <p className="text-sm font-medium text-slate-800">
              {tasks.length === 0
                ? 'No tasks assigned to you right now'
                : 'No active tasks matching this view'}
            </p>
            <p className="text-xs text-slate-500 mt-1">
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
                className="rounded-lg border border-slate-200 bg-white overflow-hidden"
              >
                <div
                  className={`px-4 py-2.5 border-b flex items-center justify-between gap-2 ${bucket.accentClasses}`}
                >
                  <div className="flex items-center gap-2 min-w-0">
                    <h2 className="text-xs font-semibold uppercase tracking-wider">
                      {bucket.title}
                    </h2>
                    <span className="font-mono text-[11px] px-1.5 py-0.2 rounded bg-white/80 border border-current/20 font-semibold">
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
                      <tr className="bg-white border-b border-slate-200 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                        <th className="px-4 py-2">Key</th>
                        <th className="px-4 py-2">Project</th>
                        <th className="px-4 py-2">Title</th>
                        <th className="px-4 py-2">Status</th>
                        <th className="px-4 py-2">Priority</th>
                        <th className="px-4 py-2">Due Date</th>
                        <th className="px-4 py-2 text-right">Assignees</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100 text-xs">
                      {bucket.tasks.map((task) => {
                        const unfinishedBlockers = task.blockers.filter((b) => b.status !== 'DONE');
                        return (
                          <tr
                            key={task.id}
                            onClick={() => setActiveTaskId(task.id)}
                            className="cursor-pointer hover:bg-slate-50/70 transition-colors"
                          >
                            <td className="px-4 py-2.5 font-mono font-semibold text-slate-800 whitespace-nowrap">
                              {task.taskKey}
                            </td>
                            <td className="px-4 py-2.5 whitespace-nowrap" onClick={(e) => e.stopPropagation()}>
                              <Link
                                to={`/projects/${task.projectId}`}
                                className="inline-flex items-center px-1.5 py-0.5 rounded border border-slate-200 bg-slate-50 font-mono text-[11px] text-slate-700 hover:border-slate-300 hover:bg-slate-100"
                              >
                                {task.projectKey}
                              </Link>
                            </td>
                            <td className="px-4 py-2.5 min-w-[220px]">
                              <div className="font-medium text-slate-900">{task.title}</div>
                              {unfinishedBlockers.length > 0 && (
                                <div className="mt-0.5 inline-flex items-center gap-1 font-mono text-[11px] text-rose-700">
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
                                    task.overdue ? 'text-rose-700 font-semibold' : 'text-slate-600'
                                  }
                                >
                                  {task.dueDate}
                                </span>
                              ) : (
                                <span className="text-slate-400">—</span>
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
