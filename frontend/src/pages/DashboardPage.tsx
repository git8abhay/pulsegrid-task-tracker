import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  CalendarClock,
  CheckCircle2,
  FolderKanban,
  FolderOpen,
  RefreshCw,
  ShieldCheck,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { AppShell } from '../components/layout/AppShell';
import {
  ALL_TASK_STATUSES,
  STATUS_BAR_COLORS,
  StatusBadge,
  UserAvatar,
  getStatusLabel,
} from '../components/ui/Badges';
import { useAuth } from '../context/AuthContext';
import api, { DASHBOARD_REFRESH_EVENT, extractApiErrorMessage } from '../lib/api';
import type { AssigneeWorkload, DashboardResponse } from '../types/api';

export function DashboardPage() {
  const { user } = useAuth();
  const [data, setData] = useState<DashboardResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const response = await api.get<DashboardResponse>('/dashboard');
      setData(response.data);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Unable to load portfolio dashboard.'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadDashboard();
  }, [loadDashboard]);

  useEffect(() => {
    const handleRefreshDashboard = () => {
      void loadDashboard();
    };
    window.addEventListener(DASHBOARD_REFRESH_EVENT, handleRefreshDashboard);
    return () => window.removeEventListener(DASHBOARD_REFRESH_EVENT, handleRefreshDashboard);
  }, [loadDashboard]);

  const totalTasks = data
    ? ALL_TASK_STATUSES.reduce((acc, s) => acc + (data.byStatus[s] ?? 0), 0)
    : 0;

  return (
    <AppShell
      title="Portfolio Dashboard"
      subtitle={
        user?.role === 'MANAGER'
          ? 'Portfolio-wide metrics across all active projects'
          : 'Metrics scoped to active projects you belong to'
      }
    >
      <div className="space-y-5">
        <div className="flex items-center justify-between gap-3 flex-wrap">
          <div className="flex items-center gap-2.5 flex-wrap">
            <span
              className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-medium ${
                user?.role === 'MANAGER'
                  ? 'border-indigo-200 bg-indigo-50 text-indigo-800'
                  : 'border-teal-200 bg-teal-50 text-teal-800'
              }`}
            >
              {user?.role === 'MANAGER' ? (
                <ShieldCheck className="h-3.5 w-3.5 text-indigo-600" />
              ) : (
                <FolderKanban className="h-3.5 w-3.5 text-teal-600" />
              )}
              {user?.role === 'MANAGER'
                ? 'Portfolio Overview — All Active Projects'
                : 'My Projects Overview — Assigned Projects'}
            </span>
            <p className="text-xs text-slate-500">
              Real-time delivery health, staff workload, and 8-week throughput.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadDashboard()}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>

        {error && (
          <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-xs text-rose-700 flex items-center justify-between gap-3">
            <span>{error}</span>
            <button
              type="button"
              onClick={() => void loadDashboard()}
              className="rounded border border-rose-300 bg-white px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-50"
            >
              Retry
            </button>
          </div>
        )}

        {/* Headline KPI Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <KpiCard
            label="Open Tasks"
            value={data?.openTasks ?? 0}
            loading={loading && !data}
            icon={<FolderOpen className="h-4 w-4 text-slate-500" />}
            hint="Not in DONE state"
          />
          <KpiCard
            label="Overdue"
            value={data?.overdueTasks ?? 0}
            loading={loading && !data}
            icon={<AlertCircle className={`h-4 w-4 ${(data?.overdueTasks ?? 0) > 0 ? 'text-rose-600' : 'text-slate-500'}`} />}
            hint="Past due & unfinished"
            accent={(data?.overdueTasks ?? 0) > 0 ? 'danger' : 'default'}
          />
          <KpiCard
            label="Due This Week"
            value={data?.dueThisWeek ?? 0}
            loading={loading && !data}
            icon={<CalendarClock className="h-4 w-4 text-amber-600" />}
            hint="Current Mon–Sun window"
          />
          <KpiCard
            label="Completed This Week"
            value={data?.completedThisWeek ?? 0}
            loading={loading && !data}
            icon={<CheckCircle2 className="h-4 w-4 text-emerald-600" />}
            hint="Last 7 days"
          />
        </div>

        {/* Status Breakdown + 8-Week Chart */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
          <section className="lg:col-span-5 rounded-lg border border-slate-200 bg-white p-4 flex flex-col">
            <div className="flex items-center justify-between mb-3">
              <div>
                <h2 className="text-sm font-semibold text-slate-900">Status Breakdown</h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  <span className="font-mono font-medium text-slate-700">{totalTasks}</span> total tasks across active projects
                </p>
              </div>
            </div>

            {/* Proportional stacked bar */}
            <div className="h-2.5 w-full rounded-full bg-slate-100 overflow-hidden flex mb-4">
              {totalTasks > 0 &&
                ALL_TASK_STATUSES.map((status) => {
                  const count = data?.byStatus[status] ?? 0;
                  if (count === 0) return null;
                  const pct = (count / totalTasks) * 100;
                  return (
                    <div
                      key={status}
                      style={{ width: `${pct}%` }}
                      title={`${getStatusLabel(status)}: ${count}`}
                      className={`${STATUS_BAR_COLORS[status]} h-full border-r border-white last:border-r-0`}
                    />
                  );
                })}
            </div>

            <div className="space-y-2.5 flex-1">
              {ALL_TASK_STATUSES.map((status) => {
                const count = data?.byStatus[status] ?? 0;
                const pct = totalTasks > 0 ? Math.round((count / totalTasks) * 100) : 0;
                return (
                  <div key={status} className="flex items-center justify-between gap-3">
                    <div className="flex items-center gap-2 min-w-0">
                      <StatusBadge status={status} />
                    </div>
                    <div className="flex items-center gap-3 flex-1 max-w-[180px]">
                      <div className="flex-1 h-1.5 rounded-full bg-slate-100 overflow-hidden">
                        <div
                          style={{ width: `${pct}%` }}
                          className={`h-full rounded-full ${STATUS_BAR_COLORS[status]}`}
                        />
                      </div>
                      <span className="font-mono text-xs font-medium text-slate-800 w-8 text-right tabular-nums">
                        {count}
                      </span>
                      <span className="font-mono text-[11px] text-slate-400 w-9 text-right tabular-nums">
                        {pct}%
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          </section>

          <section className="lg:col-span-7 rounded-lg border border-slate-200 bg-white p-4">
            <div className="flex items-center justify-between mb-3">
              <div>
                <h2 className="text-sm font-semibold text-slate-900">8-Week Completions</h2>
                <p className="text-xs text-slate-500 mt-0.5">
                  Tasks moved to <span className="font-mono text-slate-700">DONE</span> per Monday-aligned week
                </p>
              </div>
            </div>

            <div className="h-60 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart
                  data={data?.weeklyCompletions ?? []}
                  margin={{ top: 8, right: 8, left: -20, bottom: 0 }}
                >
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#E2E8F0" />
                  <XAxis
                    dataKey="weekLabel"
                    tick={{ fontSize: 11, fill: '#64748B', fontFamily: 'JetBrains Mono, monospace' }}
                    axisLine={{ stroke: '#E2E8F0' }}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fontSize: 11, fill: '#64748B', fontFamily: 'JetBrains Mono, monospace' }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip
                    cursor={{ fill: '#F1F5F9' }}
                    content={({ active, payload }) => {
                      if (!active || !payload || payload.length === 0) return null;
                      const item = payload[0].payload as { weekStart: string; weekLabel: string; completedCount: number };
                      return (
                        <div className="rounded-md border border-slate-200 bg-white px-3 py-2 text-xs shadow-sm">
                          <div className="font-mono text-[11px] text-slate-500">
                            Week of {item.weekStart}
                          </div>
                          <div className="font-semibold text-slate-900 mt-0.5">
                            <span className="font-mono">{item.completedCount}</span> completed
                          </div>
                        </div>
                      );
                    }}
                  />
                  <Bar dataKey="completedCount" fill="#0F172A" radius={[3, 3, 0, 0]} maxBarSize={36} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </section>
        </div>

        {/* Team Workload Table */}
        <section className="rounded-lg border border-slate-200 bg-white overflow-hidden">
          <div className="px-4 py-3 border-b border-slate-200 flex items-center justify-between gap-3 flex-wrap">
            <div>
              <h2 className="text-sm font-semibold text-slate-900">Team Workload Breakdown</h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Active capacity across visible projects — highlights overloaded vs. available members
              </p>
            </div>
            <span className="font-mono text-xs text-slate-500">
              {data?.byAssignee.length ?? 0} members
            </span>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-slate-50 border-b border-slate-200 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                  <th className="px-4 py-2.5">Member</th>
                  <th className="px-4 py-2.5 text-right">Open</th>
                  <th className="px-4 py-2.5 text-right">In Progress</th>
                  <th className="px-4 py-2.5 text-right">Overdue</th>
                  <th className="px-4 py-2.5 text-right">Completed</th>
                  <th className="px-4 py-2.5 text-right">Capacity</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 text-xs">
                {loading && !data ? (
                  <tr>
                    <td colSpan={6} className="px-4 py-6 text-center text-slate-500">
                      Loading workload breakdown...
                    </td>
                  </tr>
                ) : !data || data.byAssignee.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="px-4 py-6 text-center text-slate-500">
                      No team members found in visible active projects.
                    </td>
                  </tr>
                ) : (
                  data.byAssignee.map((member) => (
                    <WorkloadRow key={member.userId} member={member} />
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>
      </div>
    </AppShell>
  );
}

function KpiCard({
  label,
  value,
  hint,
  icon,
  loading,
  accent = 'default',
}: {
  label: string;
  value: number;
  hint: string;
  icon: React.ReactNode;
  loading: boolean;
  accent?: 'default' | 'danger';
}) {
  return (
    <div
      className={`rounded-lg border bg-white p-4 ${
        accent === 'danger' ? 'border-rose-200' : 'border-slate-200'
      }`}
    >
      <div className="flex items-center justify-between">
        <span className="text-xs font-medium text-slate-500">{label}</span>
        {icon}
      </div>
      <div
        className={`mt-2 font-mono text-2xl font-semibold tabular-nums ${
          accent === 'danger' ? 'text-rose-700' : 'text-slate-900'
        }`}
      >
        {loading ? '—' : value}
      </div>
      <p className="text-[11px] text-slate-400 mt-1">{hint}</p>
    </div>
  );
}

function WorkloadRow({ member }: { member: AssigneeWorkload }) {
  const isOverloaded = member.overdueCount > 0 || member.openCount >= 4;
  const isAvailable = member.openCount <= 1 && member.overdueCount === 0;

  const capacityBadge = isOverloaded
    ? { label: 'Overloaded', classes: 'bg-rose-50 text-rose-700 border-rose-200' }
    : isAvailable
      ? { label: 'Available', classes: 'bg-emerald-50 text-emerald-700 border-emerald-200' }
      : { label: 'Balanced', classes: 'bg-slate-100 text-slate-700 border-slate-200' };

  return (
    <tr className="hover:bg-slate-50/70">
      <td className="px-4 py-2.5">
        <div className="flex items-center gap-2.5">
          <UserAvatar user={member} size="sm" />
          <div className="min-w-0">
            <div className="font-medium text-slate-900 truncate">{member.fullName}</div>
            <div className="text-[11px] text-slate-500 truncate">{member.email}</div>
          </div>
        </div>
      </td>
      <td className="px-4 py-2.5 text-right font-mono font-medium text-slate-800 tabular-nums">
        {member.openCount}
      </td>
      <td className="px-4 py-2.5 text-right font-mono text-slate-600 tabular-nums">
        {member.inProgressCount}
      </td>
      <td className="px-4 py-2.5 text-right font-mono tabular-nums">
        <span
          className={
            member.overdueCount > 0
              ? 'font-semibold text-rose-700 bg-rose-50 border border-rose-200 rounded px-1.5 py-0.5'
              : 'text-slate-500'
          }
        >
          {member.overdueCount}
        </span>
      </td>
      <td className="px-4 py-2.5 text-right font-mono text-emerald-700 tabular-nums">
        {member.completedCount}
      </td>
      <td className="px-4 py-2.5 text-right">
        <span
          className={`inline-flex items-center px-2 py-0.5 rounded-md border text-[11px] font-medium ${capacityBadge.classes}`}
        >
          {capacityBadge.label}
        </span>
      </td>
    </tr>
  );
}
