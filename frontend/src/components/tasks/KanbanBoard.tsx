import React, { useState } from 'react';
import { AlertCircle, Clock, GripVertical, Link2, X } from 'lucide-react';
import type { TaskItem, TaskStatus } from '../../types/api';
import {
  ALL_TASK_STATUSES,
  PriorityBadge,
  STATUS_BAR_COLORS,
  UserAvatar,
  getStatusLabel,
} from '../ui/Badges';

interface KanbanBoardProps {
  tasks: TaskItem[];
  onSelectTask: (taskId: string) => void;
  onMoveTask: (task: TaskItem, targetStatus: TaskStatus) => Promise<void>;
  transitionError?: string | null;
  onDismissError?: () => void;
  showProjectKey?: boolean;
  movingTaskId?: string | null;
}

export function KanbanBoard({
  tasks,
  onSelectTask,
  onMoveTask,
  transitionError,
  onDismissError,
  showProjectKey = false,
  movingTaskId = null,
}: KanbanBoardProps) {
  const [draggedTaskId, setDraggedTaskId] = useState<string | null>(null);
  const [dragOverStatus, setDragOverStatus] = useState<TaskStatus | null>(null);

  const handleDragStart = (e: React.DragEvent<HTMLDivElement>, task: TaskItem) => {
    setDraggedTaskId(task.id);
    e.dataTransfer.effectAllowed = 'move';
    e.dataTransfer.setData('text/plain', task.id);
  };

  const handleDragEnd = () => {
    setDraggedTaskId(null);
    setDragOverStatus(null);
  };

  const handleDragOver = (e: React.DragEvent<HTMLDivElement>, status: TaskStatus) => {
    e.preventDefault();
    e.dataTransfer.dropEffect = 'move';
    if (dragOverStatus !== status) {
      setDragOverStatus(status);
    }
  };

  const handleDrop = (e: React.DragEvent<HTMLDivElement>, targetStatus: TaskStatus) => {
    e.preventDefault();
    const droppedId = e.dataTransfer.getData('text/plain') || draggedTaskId;
    setDraggedTaskId(null);
    setDragOverStatus(null);
    if (!droppedId) return;

    const task = tasks.find((t) => t.id === droppedId);
    if (!task || task.status === targetStatus) {
      return;
    }
    void onMoveTask(task, targetStatus);
  };

  return (
    <div className="space-y-3">
      {transitionError && (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3.5 py-2.5 text-xs text-rose-700 dark:text-rose-300 flex items-center justify-between gap-2 shadow-card"
        >
          <span className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>{transitionError}</span>
          </span>
          {onDismissError && (
            <button
              type="button"
              onClick={onDismissError}
              aria-label="Dismiss status transition error"
              className="p-0.5 rounded text-rose-500 hover:text-rose-800 dark:hover:text-rose-200"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          )}
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-5 gap-3 items-start">
        {ALL_TASK_STATUSES.map((status) => {
          const columnTasks = tasks.filter((t) => t.status === status);
          const isDropTarget = dragOverStatus === status;

          return (
            <div
              key={status}
              onDragOver={(e) => handleDragOver(e, status)}
              onDragLeave={() => {
                if (dragOverStatus === status) {
                  setDragOverStatus(null);
                }
              }}
              onDrop={(e) => handleDrop(e, status)}
              className={`rounded-xl border transition-all duration-150 flex flex-col min-h-[280px] ${
                isDropTarget
                  ? 'border-accent bg-accent-soft/40 ring-2 ring-accent/30'
                  : 'border-line bg-surface-chrome/60'
              }`}
            >
              <div className="px-3 py-2.5 border-b border-line flex items-center justify-between gap-2">
                <div className="flex items-center gap-2 min-w-0">
                  <span className={`h-2 w-2 rounded-full shrink-0 ${STATUS_BAR_COLORS[status]}`} />
                  <span className="text-xs font-semibold text-ink truncate">
                    {getStatusLabel(status)}
                  </span>
                </div>
                <span className="font-mono text-[11px] px-1.5 py-0.5 rounded bg-surface border border-line text-ink-secondary">
                  {columnTasks.length}
                </span>
              </div>

              <div className="p-2 space-y-2 flex-1">
                {columnTasks.length === 0 ? (
                  <div className="rounded-lg border border-dashed border-line px-3 py-6 text-center text-[11px] text-ink-muted">
                    Drop task here
                  </div>
                ) : (
                  columnTasks.map((task) => {
                    const unfinishedBlockers = task.blockers.filter((b) => b.status !== 'DONE');
                    const loggedHours = task.totalLoggedHours ?? 0;
                    const isDragging = draggedTaskId === task.id;
                    const isMoving = movingTaskId === task.id;

                    return (
                      <div
                        key={task.id}
                        draggable
                        onDragStart={(e) => handleDragStart(e, task)}
                        onDragEnd={handleDragEnd}
                        onClick={() => onSelectTask(task.id)}
                        role="button"
                        tabIndex={0}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' || e.key === ' ') {
                            e.preventDefault();
                            onSelectTask(task.id);
                          }
                        }}
                        className={`group rounded-xl border border-line bg-surface p-3 shadow-card cursor-grab active:cursor-grabbing transition-all duration-150 hover:border-line-strong hover:-translate-y-0.5 focus:outline-none focus:ring-2 focus:ring-accent/30 ${
                          isDragging ? 'opacity-45 scale-[0.98]' : ''
                        } ${isMoving ? 'opacity-70' : ''}`}
                      >
                        <div className="flex items-center justify-between gap-1.5 mb-1.5">
                          <div className="flex items-center gap-1.5 min-w-0">
                            <GripVertical className="h-3.5 w-3.5 text-ink-muted opacity-50 group-hover:opacity-100 shrink-0" />
                            <span className="font-mono text-[11px] font-semibold text-ink truncate">
                              {task.taskKey}
                            </span>
                            {showProjectKey && (
                              <span className="font-mono text-[10px] px-1 py-0.5 rounded bg-surface-subtle border border-line text-ink-secondary shrink-0">
                                {task.projectKey}
                              </span>
                            )}
                          </div>
                          <PriorityBadge priority={task.priority} />
                        </div>

                        <p className="text-xs font-medium text-ink leading-snug line-clamp-2">
                          {task.title}
                        </p>

                        {unfinishedBlockers.length > 0 && (
                          <div className="mt-1.5 inline-flex items-center gap-1 text-[10px] font-mono text-rose-700 dark:text-rose-300">
                            <Link2 className="h-3 w-3 shrink-0" />
                            <span>Blocked by {unfinishedBlockers.map((b) => b.taskKey).join(', ')}</span>
                          </div>
                        )}

                        <div className="mt-2.5 pt-2 border-t border-line flex items-center justify-between gap-2">
                          <div className="flex items-center gap-2 min-w-0 flex-wrap">
                            {task.dueDate ? (
                              <span
                                className={`font-mono text-[10px] ${
                                  task.overdue
                                    ? 'text-rose-700 dark:text-rose-400 font-semibold'
                                    : 'text-ink-secondary'
                                }`}
                              >
                                {task.dueDate}
                              </span>
                            ) : (
                              <span className="font-mono text-[10px] text-ink-muted">No due</span>
                            )}

                            {loggedHours > 0 && (
                              <span className="inline-flex items-center gap-0.5 font-mono text-[10px] px-1.5 py-0.5 rounded bg-surface-subtle border border-line text-ink-secondary">
                                <Clock className="h-2.5 w-2.5 text-ink-muted" />
                                {loggedHours}h
                              </span>
                            )}
                          </div>

                          <div className="flex items-center -space-x-1 shrink-0">
                            {task.assignees.length === 0 ? (
                              <span className="text-[10px] text-ink-muted">—</span>
                            ) : (
                              task.assignees.map((assignee) => (
                                <UserAvatar key={assignee.id} user={assignee} size="xs" />
                              ))
                            )}
                          </div>
                        </div>
                      </div>
                    );
                  })
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
