import type { Role, TaskPriority, TaskStatus, UserSummary } from '../../types/api';

const STATUS_STYLES: Record<TaskStatus, { label: string; classes: string; dot: string }> = {
  BACKLOG: {
    label: 'Backlog',
    classes:
      'bg-stone-100 text-stone-700 border-stone-200 dark:bg-stone-800/80 dark:text-stone-300 dark:border-stone-700',
    dot: 'bg-stone-400 dark:bg-stone-500',
  },
  IN_PROGRESS: {
    label: 'In Progress',
    classes:
      'bg-sky-50 text-sky-800 border-sky-200 dark:bg-sky-950/55 dark:text-sky-300 dark:border-sky-800/60',
    dot: 'bg-sky-500 dark:bg-sky-400',
  },
  IN_REVIEW: {
    label: 'In Review',
    classes:
      'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/55 dark:text-amber-300 dark:border-amber-800/60',
    dot: 'bg-amber-500 dark:bg-amber-400',
  },
  BLOCKED: {
    label: 'Blocked',
    classes:
      'bg-rose-50 text-rose-800 border-rose-200 dark:bg-rose-950/55 dark:text-rose-300 dark:border-rose-800/60',
    dot: 'bg-rose-500 dark:bg-rose-400',
  },
  DONE: {
    label: 'Done',
    classes:
      'bg-emerald-50 text-emerald-800 border-emerald-200 dark:bg-emerald-950/55 dark:text-emerald-300 dark:border-emerald-800/60',
    dot: 'bg-emerald-500 dark:bg-emerald-400',
  },
};

const PRIORITY_STYLES: Record<TaskPriority, { label: string; classes: string }> = {
  URGENT: {
    label: 'Urgent',
    classes:
      'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/55 dark:text-rose-300 dark:border-rose-800/60',
  },
  HIGH: {
    label: 'High',
    classes:
      'bg-amber-50 text-amber-800 border-amber-200 dark:bg-amber-950/55 dark:text-amber-300 dark:border-amber-800/60',
  },
  MEDIUM: {
    label: 'Medium',
    classes:
      'bg-stone-100 text-stone-700 border-stone-200 dark:bg-stone-800/80 dark:text-stone-300 dark:border-stone-700',
  },
  LOW: {
    label: 'Low',
    classes:
      'bg-stone-50 text-stone-500 border-stone-200 dark:bg-stone-900/70 dark:text-stone-400 dark:border-stone-800',
  },
};

export function StatusBadge({ status }: { status: TaskStatus }) {
  const cfg = STATUS_STYLES[status];
  return (
    <span
      className={`inline-flex items-center gap-1.5 px-2 py-0.5 rounded-md border text-xs font-medium whitespace-nowrap ${cfg.classes}`}
    >
      <span className={`h-1.5 w-1.5 rounded-full ${cfg.dot}`} />
      {cfg.label}
    </span>
  );
}

export function PriorityBadge({ priority }: { priority: TaskPriority }) {
  const cfg = PRIORITY_STYLES[priority];
  return (
    <span
      className={`inline-flex items-center px-2 py-0.5 rounded-md border text-xs font-medium whitespace-nowrap ${cfg.classes}`}
    >
      {cfg.label}
    </span>
  );
}

export function RoleBadge({ role }: { role: Role }) {
  const isManager = role === 'MANAGER';
  return (
    <span
      className={`inline-flex items-center px-2 py-0.5 rounded-md border font-mono text-[11px] font-semibold tracking-wide ${
        isManager
          ? 'bg-amber-100/80 text-amber-900 border-amber-300/80 dark:bg-amber-500/15 dark:text-amber-300 dark:border-amber-500/30'
          : 'bg-teal-50 text-teal-800 border-teal-200 dark:bg-teal-950/55 dark:text-teal-300 dark:border-teal-800/60'
      }`}
    >
      {role}
    </span>
  );
}

export function UserAvatar({
  user,
  size = 'sm',
}: {
  user: Pick<UserSummary, 'fullName' | 'avatarColor'>;
  size?: 'xs' | 'sm' | 'md';
}) {
  const initials = user.fullName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? '')
    .join('');

  const sizeClass =
    size === 'xs'
      ? 'h-5 w-5 text-[10px]'
      : size === 'md'
        ? 'h-8 w-8 text-xs'
        : 'h-6 w-6 text-[11px]';

  return (
    <span
      title={user.fullName}
      style={{ backgroundColor: user.avatarColor || '#78716C' }}
      className={`inline-flex items-center justify-center rounded-full text-white font-semibold shrink-0 ring-1 ring-surface ${sizeClass}`}
    >
      {initials || '?'}
    </span>
  );
}

export const ALL_TASK_STATUSES: TaskStatus[] = [
  'BACKLOG',
  'IN_PROGRESS',
  'IN_REVIEW',
  'BLOCKED',
  'DONE',
];

export const ALL_TASK_PRIORITIES: TaskPriority[] = [
  'URGENT',
  'HIGH',
  'MEDIUM',
  'LOW',
];

export const STATUS_BAR_COLORS: Record<TaskStatus, string> = {
  BACKLOG: 'bg-stone-400 dark:bg-stone-500',
  IN_PROGRESS: 'bg-sky-500 dark:bg-sky-400',
  IN_REVIEW: 'bg-amber-500 dark:bg-amber-400',
  BLOCKED: 'bg-rose-500 dark:bg-rose-400',
  DONE: 'bg-emerald-500 dark:bg-emerald-400',
};

export function getStatusLabel(status: TaskStatus): string {
  return STATUS_STYLES[status].label;
}

export function getPriorityLabel(priority: TaskPriority): string {
  return PRIORITY_STYLES[priority].label;
}
