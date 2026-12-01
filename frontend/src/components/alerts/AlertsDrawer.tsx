import { useEffect, useState } from 'react';
import { AlertCircle, AlertTriangle, Check, Clock, RefreshCw, X, ArrowUpRight } from 'lucide-react';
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
      <div className="fixed inset-0 bg-slate-900/25" onClick={onClose} aria-hidden="true" />

      <aside
        aria-label="Overdue Alerts"
        className="relative z-10 w-full max-w-md bg-white border-l border-slate-200 h-full flex flex-col"
      >
        <div className="px-4 py-3.5 border-b border-slate-200 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 text-rose-600" />
            <h2 className="text-sm font-semibold text-slate-900">Overdue Alerts</h2>
            {alerts && (
              <span className="font-mono text-[11px] px-1.5 py-0.5 rounded bg-rose-50 text-rose-700 border border-rose-200">
                {alerts.myAlertCount} mine
              </span>
            )}
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => void onRefresh()}
              disabled={loading}
              title="Refresh alerts"
              className="p-1.5 rounded-md text-slate-500 hover:text-slate-800 hover:bg-slate-100 disabled:opacity-50"
            >
              <RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close alerts drawer"
              className="p-1.5 rounded-md text-slate-500 hover:text-slate-800 hover:bg-slate-100"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        <div className="px-4 py-2 bg-slate-50 border-b border-slate-200 text-[11px] text-slate-500">
          Dismissing an alert suppresses it for its current due date only — if the due date changes while still overdue, it resurfaces automatically.
        </div>

        <div className="flex-1 overflow-y-auto p-4 space-y-5">
          {error && (
            <div className="rounded-md border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700 flex items-start gap-2">
              <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <section>
            <div className="flex items-center justify-between mb-2.5">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Assigned to You ({myAlerts.length})
              </h3>
            </div>

            {myAlerts.length === 0 ? (
              <div className="rounded-lg border border-slate-200 bg-slate-50/70 p-4 text-center">
                <p className="text-xs font-medium text-slate-700">No active overdue alerts assigned to you</p>
                <p className="text-[11px] text-slate-500 mt-0.5">You are caught up on all due dates.</p>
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
            <section className="pt-2 border-t border-slate-100">
              <div className="flex items-center justify-between mb-2.5">
                <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  Team Overdue ({otherTeamAlerts.length})
                </h3>
                <span className="text-[11px] text-slate-400">Manager visibility</span>
              </div>

              {otherTeamAlerts.length === 0 ? (
                <div className="rounded-lg border border-slate-200 bg-slate-50/70 p-4 text-center text-xs text-slate-500">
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
    <div className="rounded-lg border border-slate-200 bg-white p-3 space-y-2.5">
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="font-mono text-xs font-semibold text-slate-900">{alert.taskKey}</span>
            <span className="text-[11px] text-slate-400">·</span>
            <button
              type="button"
              onClick={onOpenProject}
              className="inline-flex items-center gap-0.5 text-xs text-slate-600 hover:text-slate-900 hover:underline truncate"
            >
              {alert.projectName}
              <ArrowUpRight className="h-3 w-3 shrink-0" />
            </button>
          </div>
          <p className="text-sm font-medium text-slate-900 mt-1 leading-snug">{alert.title}</p>
        </div>

        <span className="inline-flex items-center gap-1 shrink-0 rounded border border-rose-200 bg-rose-50 px-1.5 py-0.5 font-mono text-[11px] font-medium text-rose-700">
          <Clock className="h-3 w-3" />
          {alert.daysOverdue}d late
        </span>
      </div>

      <div className="flex items-center justify-between gap-2 flex-wrap">
        <div className="flex items-center gap-1.5 flex-wrap">
          <StatusBadge status={alert.status} />
          <PriorityBadge priority={alert.priority} />
          <span className="font-mono text-[11px] text-slate-500">due {alert.dueDate}</span>
        </div>

        <div className="flex items-center -space-x-1">
          {alert.assignees.map((member) => (
            <UserAvatar key={member.id} user={member} size="xs" />
          ))}
        </div>
      </div>

      {canDismiss && onDismiss && (
        <div className="pt-2 border-t border-slate-100 flex justify-end">
          <button
            type="button"
            disabled={dismissing}
            onClick={onDismiss}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 hover:border-slate-300 disabled:opacity-50"
          >
            <Check className="h-3.5 w-3.5 text-slate-500" />
            {dismissing ? 'Dismissing...' : 'Dismiss alert'}
          </button>
        </div>
      )}
    </div>
  );
}
