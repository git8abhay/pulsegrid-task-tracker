import { useEffect, useState } from 'react';
import { AlertCircle, AlertTriangle, ArrowUpRight, Check, Clock, RefreshCw, X } from 'lucide-react';
import api, { extractApiErrorMessage, notifyDashboardChanged } from '../../lib/api';
import { useRouter } from '../../lib/router';
import type { AlertsResponse, OverdueAlert, Role } from '../../types/api';
import { PriorityBadge, StatusBadge, UserAvatar } from '../ui/Badges';

interface AlertsDrawerProps {
  open: boolean;
  onClose: () => void;
  alerts: AlertsResponse | null;
  loading: boolean;
  userRole: Role;
  onRefresh: () => Promise<void>;
}

export function AlertsDrawer({
  open,
  onClose,
  alerts,
  loading,
  userRole,
  onRefresh,
}: AlertsDrawerProps) {
  const { navigate } = useRouter();
  const [dismissingId, setDismissingId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (open) {
      setError(null);
    }
  }, [open]);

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

  if (!open) {
    return null;
  }

  const handleDismiss = async (taskId: string) => {
    setError(null);
    setDismissingId(taskId);
    try {
      await api.post(`/alerts/${taskId}/dismiss`);
      await onRefresh();
      notifyDashboardChanged();
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to dismiss overdue alert.'));
    } finally {
      setDismissingId(null);
    }
  };

  const handleOpenProject = (projectId: string) => {
    onClose();
    navigate(`/projects/${projectId}`);
  };

  const myAlerts = alerts?.myAlerts ?? [];
  const otherTeamAlerts = (alerts?.teamAlerts ?? []).filter((a) => !a.assignedToCurrentUser);

  return (
    <div className="fixed inset-0 z-50 flex justify-end">
      <div
        className="fixed inset-0 bg-stone-950/35 dark:bg-black/65 backdrop-blur-[1px]"
        onClick={onClose}
        aria-hidden="true"
      />

      <aside
        role="dialog"
        aria-modal="true"
        aria-label="Overdue Alerts"
        className="relative z-10 w-full sm:max-w-md bg-surface border-l border-line shadow-elevated h-full flex flex-col"
      >
        <div className="px-4 py-3.5 border-b border-line bg-surface-chrome/60 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 text-rose-600 dark:text-rose-400" />
            <h2 className="text-sm font-semibold text-ink">Overdue Alerts</h2>
            {alerts && (
              <div className="flex items-center gap-1.5">
                <span className="font-mono text-[11px] px-1.5 py-0.5 rounded-md bg-rose-50 text-rose-700 border border-rose-200 dark:bg-rose-950/55 dark:text-rose-300 dark:border-rose-800/60">
                  {myAlerts.length} mine
                </span>
                {userRole === 'MANAGER' && (
                  <span className="font-mono text-[11px] px-1.5 py-0.5 rounded-md bg-accent-soft text-accent-text border border-amber-300/60 dark:border-amber-500/30">
                    {otherTeamAlerts.length} team
                  </span>
                )}
              </div>
            )}
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => void onRefresh()}
              disabled={loading}
              title="Refresh alerts"
              className="p-1.5 rounded-lg text-ink-muted hover:text-ink hover:bg-surface-hover disabled:opacity-50 transition-colors"
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close alerts drawer"
              className="p-1.5 rounded-lg text-ink-muted hover:text-ink hover:bg-surface-hover transition-colors"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        <div className="px-4 py-2.5 bg-surface-subtle/60 border-b border-line text-[11px] text-ink-secondary">
          Dismissing an alert suppresses it for its current due date only — if the due date changes while still overdue, it resurfaces automatically.
        </div>

        <div className="flex-1 overflow-y-auto p-4 space-y-5">
          {error && (
            <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
              <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <section>
            <div className="flex items-center justify-between mb-2.5">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-secondary">
                Assigned to You ({myAlerts.length})
              </h3>
            </div>

            {myAlerts.length === 0 ? (
              <div className="rounded-xl border border-line bg-surface-subtle/40 p-4 text-center">
                <p className="text-xs font-medium text-ink">No active overdue alerts assigned to you</p>
                <p className="text-[11px] text-ink-secondary mt-0.5">You are caught up on all due dates.</p>
              </div>
            ) : (
              <div className="space-y-2.5">
                {myAlerts.map((alert) => (
                  <AlertCard
                    key={alert.taskId}
                    alert={alert}
                    canDismiss
                    dismissing={dismissingId === alert.taskId}
                    onDismiss={() => void handleDismiss(alert.taskId)}
                    onOpenProject={() => handleOpenProject(alert.projectId)}
                  />
                ))}
              </div>
            )}
          </section>

          {userRole === 'MANAGER' && (
            <section className="pt-3 border-t border-line">
              <div className="flex items-center justify-between mb-2.5">
                <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-secondary">
                  Team Overdue ({otherTeamAlerts.length})
                </h3>
                <span className="text-[11px] text-ink-muted">Manager visibility</span>
              </div>

              {otherTeamAlerts.length === 0 ? (
                <div className="rounded-xl border border-line bg-surface-subtle/40 p-4 text-center text-xs text-ink-secondary">
                  No additional overdue tasks across active projects.
                </div>
              ) : (
                <div className="space-y-2.5">
                  {otherTeamAlerts.map((alert) => (
                    <AlertCard
                      key={alert.taskId}
                      alert={alert}
                      canDismiss={false}
                      dismissing={false}
                      onOpenProject={() => handleOpenProject(alert.projectId)}
                    />
                  ))}
                </div>
              )}
            </section>
          )}
        </div>
      </aside>
    </div>
  );
}

interface AlertCardProps {
  alert: OverdueAlert;
  canDismiss: boolean;
  dismissing: boolean;
  onDismiss?: () => void;
  onOpenProject: () => void;
}

function AlertCard({ alert, canDismiss, dismissing, onDismiss, onOpenProject }: AlertCardProps) {
  return (
    <div className="rounded-xl border border-line bg-surface p-3.5 space-y-2.5 shadow-card transition-colors hover:border-line-strong">
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="font-mono text-xs font-semibold text-ink">{alert.taskKey}</span>
            <span className="text-[11px] text-ink-muted">·</span>
            <button
              type="button"
              onClick={onOpenProject}
              className="inline-flex items-center gap-0.5 text-xs text-ink-secondary hover:text-accent hover:underline truncate"
            >
              {alert.projectName}
              <ArrowUpRight className="h-3 w-3 shrink-0" />
            </button>
          </div>
          <p className="text-sm font-medium text-ink mt-1 leading-snug">{alert.title}</p>
        </div>

        <span className="inline-flex items-center gap-1 shrink-0 rounded-md border border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-800/60 dark:bg-rose-950/55 dark:text-rose-300 px-1.5 py-0.5 font-mono text-[11px] font-medium">
          <Clock className="h-3 w-3" />
          {alert.daysOverdue}d late
        </span>
      </div>

      <div className="flex items-center justify-between gap-2 flex-wrap">
        <div className="flex items-center gap-1.5 flex-wrap">
          <StatusBadge status={alert.status} />
          <PriorityBadge priority={alert.priority} />
          <span className="font-mono text-[11px] text-ink-secondary">due {alert.dueDate}</span>
        </div>

        <div className="flex items-center -space-x-1">
          {alert.assignees.map((member) => (
            <UserAvatar key={member.id} user={member} size="xs" />
          ))}
        </div>
      </div>

      {canDismiss && onDismiss && (
        <div className="pt-2 border-t border-line flex justify-end">
          <button
            type="button"
            disabled={dismissing}
            onClick={onDismiss}
            className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover hover:border-line-strong disabled:opacity-50 transition-colors"
          >
            <Check className="h-3.5 w-3.5 text-ink-muted" />
            {dismissing ? 'Dismissing...' : 'Dismiss alert'}
          </button>
        </div>
      )}
    </div>
  );
}
