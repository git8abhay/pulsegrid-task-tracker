import { CheckCircle2, XCircle } from 'lucide-react';
import type { BulkTaskAction, BulkTaskResponse } from '../../types/api';
import { Modal } from '../ui/Modal';

const ACTION_LABELS: Record<BulkTaskAction, string> = {
  CHANGE_STATUS: 'Change Status',
  ASSIGN_USER: 'Assign User',
  UNASSIGN_USER: 'Unassign User',
  SET_DUE_DATE: 'Set Due Date',
};

interface BulkReportModalProps {
  open: boolean;
  onClose: () => void;
  report: BulkTaskResponse | null;
  action: BulkTaskAction | null;
}

export function BulkReportModal({ open, onClose, report, action }: BulkReportModalProps) {
  if (!report) {
    return null;
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Bulk Operation Report"
      subtitle={
        action
          ? `${ACTION_LABELS[action]} · ${report.totalRequested} ${
              report.totalRequested === 1 ? 'task' : 'tasks'
            } processed`
          : `${report.totalRequested} tasks processed`
      }
      maxWidthClass="max-w-2xl"
    >
      <div className="space-y-4">
        <div className="grid grid-cols-3 gap-2.5 sm:gap-3">
          <div className="rounded-lg border border-line bg-surface-subtle/60 px-3 py-2.5">
            <div className="text-[11px] font-medium uppercase tracking-wider text-ink-secondary">
              Requested
            </div>
            <div className="mt-0.5 font-mono text-lg font-semibold text-ink">
              {report.totalRequested}
            </div>
          </div>

          <div className="rounded-lg border border-emerald-200 bg-emerald-50/70 dark:border-emerald-800/60 dark:bg-emerald-950/40 px-3 py-2.5">
            <div className="text-[11px] font-medium uppercase tracking-wider text-emerald-700 dark:text-emerald-300">
              Succeeded
            </div>
            <div className="mt-0.5 font-mono text-lg font-semibold text-emerald-700 dark:text-emerald-300">
              {report.succeededCount}
            </div>
          </div>

          <div
            className={`rounded-lg border px-3 py-2.5 ${
              report.failedCount > 0
                ? 'border-rose-200 bg-rose-50/70 dark:border-rose-800/60 dark:bg-rose-950/40'
                : 'border-line bg-surface-subtle/60'
            }`}
          >
            <div
              className={`text-[11px] font-medium uppercase tracking-wider ${
                report.failedCount > 0 ? 'text-rose-700 dark:text-rose-300' : 'text-ink-secondary'
              }`}
            >
              Failed
            </div>
            <div
              className={`mt-0.5 font-mono text-lg font-semibold ${
                report.failedCount > 0 ? 'text-rose-700 dark:text-rose-300' : 'text-ink'
              }`}
            >
              {report.failedCount}
            </div>
          </div>
        </div>

        <div className="max-h-80 overflow-auto rounded-lg border border-line">
          <table className="w-full text-left border-collapse">
            <thead className="sticky top-0 bg-surface-chrome border-b border-line">
              <tr className="text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                <th className="px-3.5 py-2">Task Key</th>
                <th className="px-3.5 py-2">Status</th>
                <th className="px-3.5 py-2">Reason</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line text-xs">
              {report.results.map((item) => (
                <tr
                  key={item.taskId}
                  className={item.success ? 'bg-surface' : 'bg-rose-50/40 dark:bg-rose-950/25'}
                >
                  <td className="px-3.5 py-2 font-mono font-semibold text-ink whitespace-nowrap">
                    {item.taskKey ?? item.taskId.slice(0, 8)}
                  </td>
                  <td className="px-3.5 py-2 whitespace-nowrap">
                    {item.success ? (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md border border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-800/60 dark:bg-emerald-950/55 dark:text-emerald-300 font-medium">
                        <CheckCircle2 className="h-3 w-3" />
                        Succeeded
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md border border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-800/60 dark:bg-rose-950/55 dark:text-rose-300 font-medium">
                        <XCircle className="h-3 w-3" />
                        Rejected
                      </span>
                    )}
                  </td>
                  <td className="px-3.5 py-2 text-ink-secondary leading-snug">
                    {item.reason}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="pt-2 border-t border-line flex justify-end">
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg bg-accent px-4 py-1.5 text-xs font-medium text-white hover:bg-accent-hover transition-colors focus:outline-none focus:ring-2 focus:ring-accent/40"
          >
            Done
          </button>
        </div>
      </div>
    </Modal>
  );
}
