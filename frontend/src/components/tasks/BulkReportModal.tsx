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
        <div className="grid grid-cols-3 gap-3">
          <div className="rounded-md border border-slate-200 bg-slate-50 px-3 py-2.5">
            <div className="text-[11px] font-medium uppercase tracking-wider text-slate-500">
              Requested
            </div>
            <div className="mt-0.5 font-mono text-lg font-semibold text-slate-900">
              {report.totalRequested}
            </div>
          </div>

          <div className="rounded-md border border-emerald-200 bg-emerald-50/70 px-3 py-2.5">
            <div className="text-[11px] font-medium uppercase tracking-wider text-emerald-700">
              Succeeded
            </div>
            <div className="mt-0.5 font-mono text-lg font-semibold text-emerald-700">
              {report.succeededCount}
            </div>
          </div>

          <div
            className={`rounded-md border px-3 py-2.5 ${
              report.failedCount > 0
                ? 'border-rose-200 bg-rose-50/70'
                : 'border-slate-200 bg-slate-50'
            }`}
          >
            <div
              className={`text-[11px] font-medium uppercase tracking-wider ${
                report.failedCount > 0 ? 'text-rose-700' : 'text-slate-500'
              }`}
            >
              Failed
            </div>
            <div
              className={`mt-0.5 font-mono text-lg font-semibold ${
                report.failedCount > 0 ? 'text-rose-700' : 'text-slate-700'
              }`}
            >
              {report.failedCount}
            </div>
          </div>
        </div>

        <div className="max-h-80 overflow-y-auto rounded-md border border-slate-200">
          <table className="w-full text-left border-collapse">
            <thead className="sticky top-0 bg-slate-50 border-b border-slate-200">
              <tr className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                <th className="px-3.5 py-2">Task Key</th>
                <th className="px-3.5 py-2">Status</th>
                <th className="px-3.5 py-2">Reason</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 text-xs">
              {report.results.map((item) => (
                <tr key={item.taskId} className={item.success ? 'bg-white' : 'bg-rose-50/30'}>
                  <td className="px-3.5 py-2 font-mono font-semibold text-slate-900 whitespace-nowrap">
                    {item.taskKey ?? item.taskId.slice(0, 8)}
                  </td>
                  <td className="px-3.5 py-2 whitespace-nowrap">
                    {item.success ? (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md border border-emerald-200 bg-emerald-50 text-emerald-700 font-medium">
                        <CheckCircle2 className="h-3 w-3" />
                        Succeeded
                      </span>
                    ) : (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md border border-rose-200 bg-rose-50 text-rose-700 font-medium">
                        <XCircle className="h-3 w-3" />
                        Rejected
                      </span>
                    )}
                  </td>
                  <td className="px-3.5 py-2 text-slate-700 leading-snug">
                    {item.reason}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="pt-2 border-t border-slate-100 flex justify-end">
          <button
            type="button"
            onClick={onClose}
            className="rounded-md bg-slate-900 px-4 py-1.5 text-xs font-medium text-white hover:bg-slate-800"
          >
            Done
          </button>
        </div>
      </div>
    </Modal>
  );
}
