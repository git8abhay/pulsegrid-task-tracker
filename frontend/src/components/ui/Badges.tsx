import type { Role, TaskPriority, TaskStatus, UserSummary } from '../../types/api';

const STATUS_STYLES: Record<TaskStatus, { label: string; classes: string; dot: string }> = {
  BACKLOG: {
    label: 'Backlog',
    classes: 'bg-slate-100 text-slate-700 border-slate-200',
    dot: 'bg-slate-400',
  },
  IN_PROGRESS: {
    label: 'In Progress',
    classes: 'bg-blue-50 text-blue-700 border-blue-200',
    dot: 'bg-blue-500',
  },
  IN_REVIEW: {
    label: 'In Review',
    classes: 'bg-indigo-50 text-indigo-700 border-indigo-200',
    dot: 'bg-indigo-500',
  },
  BLOCKED: {
    label: 'Blocked',
    classes: 'bg-rose-50 text-rose-700 border-rose-200',
    dot: 'bg-rose-500',
  },
  DONE: {
    label: 'Done',
    classes: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    dot: 'bg-emerald-500',
  },
};

const PRIORITY_STYLES: Record<TaskPriority, { label: string; classes: string }> = {
  URGENT: {
    label: 'Urgent',
    classes: 'bg-rose-50 text-rose-700 border-rose-200',
  },
  HIGH: {
    label: 'High',
    classes: 'bg-amber-50 text-amber-700 border-amber-200',
  },
  MEDIUM: {
    label: 'Medium',
    classes: 'bg-slate-100 text-slate-700 border-slate-200',
  },
  LOW: {
    label: 'Low',
    classes: 'bg-slate-50 text-slate-500 border-slate-200',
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
      className={`inline-flex items-center px-2 py-0.5 rounded border font-mono text-[11px] font-semibold tracking-wide ${
        isManager
          ? 'bg-indigo-50 text-indigo-700 border-indigo-200'
          : 'bg-teal-50 text-teal-700 border-teal-200'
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
      style={{ backgroundColor: user.avatarColor || '#475569' }}
      className={`inline-flex items-center justify-center rounded-full text-white font-semibold shrink-0 ring-1 ring-white ${sizeClass}`}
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
  BACKLOG: 'bg-slate-400',
  IN_PROGRESS: 'bg-blue-500',
  IN_REVIEW: 'bg-indigo-500',
  BLOCKED: 'bg-rose-500',
  DONE: 'bg-emerald-500',
};

export function getStatusLabel(status: TaskStatus): string {
  return STATUS_STYLES[status].label;
}

export function getPriorityLabel(priority: TaskPriority): string {
  return PRIORITY_STYLES[priority].label;
}
