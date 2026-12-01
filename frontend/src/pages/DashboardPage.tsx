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
import { useTheme } from '../context/ThemeContext';
import api, { DASHBOARD_REFRESH_EVENT, extractApiErrorMessage } from '../lib/api';
import type { AssigneeWorkload, DashboardResponse } from '../types/api';

export function DashboardPage() {
  const { user } = useAuth();
  const { isDark } = useTheme();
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

  const chartGridColor = isDark ? '#2E2B28' : '#E7E2DA';
  const chartTickColor = isDark ? '#A8A29E' : '#57534E';
  const chartBarColor = isDark ? '#F59E0B' : '#D97706';
  const chartCursorFill = isDark ? 'rgba(245, 158, 11, 0.10)' : 'rgba(217, 119, 6, 0.08)';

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
                  ? 'border-amber-300/80 bg-amber-100/70 text-amber-900 dark:border-amber-500/30 dark:bg-amber-500/15 dark:text-amber-300'
                  : 'border-teal-200 bg-teal-50 text-teal-800 dark:border-teal-800/60 dark:bg-teal-950/55 dark:text-teal-300'
              }`}
            >
              {user?.role === 'MANAGER' ? (
                <ShieldCheck className="h-3.5 w-3.5 text-amber-700 dark:text-amber-400" />
              ) : (
                <FolderKanban className="h-3.5 w-3.5 text-teal-700 dark:text-teal-400" />
              )}
              {user?.role === 'MANAGER'
                ? 'Portfolio Overview — All Active Projects'
                : 'My Projects Overview — Assigned Projects'}
            </span>
            <p className="text-xs text-ink-secondary">
              Real-time delivery health, staff workload, and 8-week throughput.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadDashboard()}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink shadow-card hover:border-line-strong hover:bg-surface-hover disabled:opacity-50 transition-colors"
          >
            <RefreshCw className={`h-3.5 w-3.5 text-ink-secondary ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-3 text-xs text-rose-700 dark:text-rose-300 flex items-center justify-between gap-3">
            <span>{error}</span>
            <button
              type="button"
              onClick={() => void loadDashboard()}
              className="rounded-lg border border-rose-300 dark:border-rose-700 bg-surface px-2.5 py-1 text-xs font-medium text-rose-700 dark:text-rose-300 hover:bg-rose-50 dark:hover:bg-rose-950"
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
            icon={<FolderOpen className="h-4 w-4 text-ink-muted" />}
            hint="Not in DONE state"
          />
          <KpiCard
            label="Overdue"
            value={data?.overdueTasks ?? 0}
            loading={loading && !data}
            icon={
              <AlertCircle
                className={`h-4 w-4 ${
                  (data?.overdueTasks ?? 0) > 0
                    ? 'text-rose-600 dark:text-rose-400'
                    : 'text-ink-muted'
                }`}
              />
            }
            hint="Past due & unfinished"
            accent={(data?.overdueTasks ?? 0) > 0 ? 'danger' : 'default'}
          />
          <KpiCard
            label="Due This Week"
            value={data?.dueThisWeek ?? 0}
            loading={loading && !data}
            icon={<CalendarClock className="h-4 w-4 text-accent" />}
            hint="Current Mon–Sun window"
          />
          <KpiCard
            label="Completed This Week"
            value={data?.completedThisWeek ?? 0}
            loading={loading && !data}
            icon={<CheckCircle2 className="h-4 w-4 text-emerald-600 dark:text-emerald-400" />}
            hint="Last 7 days"
          />
        </div>

        {/* Status Breakdown + 8-Week Chart */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
          <section className="lg:col-span-5 rounded-xl border border-line bg-surface p-4 sm:p-5 shadow-card flex flex-col">
            <div className="flex items-center justify-between mb-3.5">
              <div>
                <h2 className="text-sm font-semibold text-ink">Status Breakdown</h2>
                <p className="text-xs text-ink-secondary mt-0.5">
                  <span className="font-mono font-medium text-ink">{totalTasks}</span> total tasks across active projects
                </p>
              </div>
            </div>

            {/* Proportional stacked bar */}
            <div className="h-2.5 w-full rounded-full bg-surface-subtle overflow-hidden flex mb-4">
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
                      className={`${STATUS_BAR_COLORS[status]} h-full border-r border-surface last:border-r-0`}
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
                      <div className="flex-1 h-1.5 rounded-full bg-surface-subtle overflow-hidden">
                        <div
                          style={{ width: `${pct}%` }}
                          className={`h-full rounded-full ${STATUS_BAR_COLORS[status]} transition-all duration-300`}
                        />
                      </div>
                      <span className="font-mono text-xs font-medium text-ink w-8 text-right tabular-nums">
                        {count}
                      </span>
                      <span className="font-mono text-[11px] text-ink-muted w-9 text-right tabular-nums">
                        {pct}%
                      </span>
                    </div>
                  </div>
                );
              })}
            </div>
          </section>

          <section className="lg:col-span-7 rounded-xl border border-line bg-surface p-4 sm:p-5 shadow-card">
            <div className="flex items-center justify-between mb-3.5">
              <div>
                <h2 className="text-sm font-semibold text-ink">8-Week Completions</h2>
                <p className="text-xs text-ink-secondary mt-0.5">
                  Tasks moved to <span className="font-mono text-ink">DONE</span> per Monday-aligned week
                </p>
              </div>
            </div>

            <div className="h-60 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart
                  data={data?.weeklyCompletions ?? []}
                  margin={{ top: 8, right: 8, left: -20, bottom: 0 }}
                >
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke={chartGridColor} />
                  <XAxis
                    dataKey="weekLabel"
                    tick={{ fontSize: 11, fill: chartTickColor, fontFamily: 'JetBrains Mono, monospace' }}
                    axisLine={{ stroke: chartGridColor }}
                    tickLine={false}
                  />
                  <YAxis
                    allowDecimals={false}
                    tick={{ fontSize: 11, fill: chartTickColor, fontFamily: 'JetBrains Mono, monospace' }}
                    axisLine={false}
                    tickLine={false}
                  />
                  <Tooltip
                    cursor={{ fill: chartCursorFill }}
                    content={({ active, payload }) => {
                      if (!active || !payload || payload.length === 0) return null;
                      const item = payload[0].payload as {
                        weekStart: string;
                        weekLabel: string;
                        completedCount: number;
                      };
                      return (
                        <div className="rounded-lg border border-line bg-surface px-3 py-2 text-xs shadow-elevated">
                          <div className="font-mono text-[11px] text-ink-secondary">
                            Week of {item.weekStart}
                          </div>
                          <div className="font-semibold text-ink mt-0.5 flex items-center gap-1.5">
                            <span className="inline-block h-2 w-2 rounded-full bg-accent" />
                            <span className="font-mono">{item.completedCount}</span> completed
                          </div>
                        </div>
                      );
                    }}
                  />
                  <Bar
                    dataKey="completedCount"
                    fill={chartBarColor}
                    radius={[4, 4, 0, 0]}
                    maxBarSize={36}
                  />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </section>
        </div>

        {/* Team Workload Table */}
        <section className="rounded-xl border border-line bg-surface shadow-card overflow-hidden">
          <div className="px-4 sm:px-5 py-3.5 border-b border-line flex items-center justify-between gap-3 flex-wrap">
            <div>
              <h2 className="text-sm font-semibold text-ink">Team Workload Breakdown</h2>
              <p className="text-xs text-ink-secondary mt-0.5">
                Active capacity across visible projects — highlights overloaded vs. available members
              </p>
            </div>
            <span className="font-mono text-xs text-ink-secondary">
              {data?.byAssignee.length ?? 0} members
            </span>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-surface-chrome/70 border-b border-line text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                  <th className="px-4 py-2.5">Member</th>
                  <th className="px-4 py-2.5 text-right">Open</th>
                  <th className="px-4 py-2.5 text-right">In Progress</th>
                  <th className="px-4 py-2.5 text-right">Overdue</th>
                  <th className="px-4 py-2.5 text-right">Completed</th>
                  <th className="px-4 py-2.5 text-right">Capacity</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line text-xs">
                {loading && !data ? (
                  <tr>
                    <td colSpan={6} className="px-4 py-6 text-center text-ink-secondary">
                      Loading workload breakdown...
                    </td>
                  </tr>
                ) : !data || data.byAssignee.length === 0 ? (
                  <tr>
                    <td colSpan={6} className="px-4 py-6 text-center text-ink-secondary">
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
      className={`rounded-xl border bg-surface p-4 shadow-card transition-all duration-150 hover:-translate-y-0.5 hover:shadow-elevated ${
        accent === 'danger'
          ? 'border-rose-200 dark:border-rose-800/60 hover:border-rose-300 dark:hover:border-rose-700'
          : 'border-line hover:border-line-strong'
      }`}
    >
      <div className="flex items-center justify-between">
        <span className="text-xs font-medium text-ink-secondary">{label}</span>
        {icon}
      </div>
      <div
        className={`mt-2 font-mono text-2xl font-semibold tabular-nums ${
          accent === 'danger' ? 'text-rose-700 dark:text-rose-400' : 'text-ink'
        }`}
      >
        {loading ? '—' : value}
      </div>
      <p className="text-[11px] text-ink-muted mt-1">{hint}</p>
    </div>
  );
}

function WorkloadRow({ member }: { member: AssigneeWorkload }) {
  const isOverloaded = member.overdueCount > 0 || member.openCount >= 4;
  const isAvailable = member.openCount <= 1 && member.overdueCount === 0;

  const capacityBadge = isOverloaded
    ? {
        label: 'Overloaded',
        classes:
          'bg-rose-50 text-rose-700 border-rose-200 dark:bg-rose-950/55 dark:text-rose-300 dark:border-rose-800/60',
      }
    : isAvailable
      ? {
          label: 'Available',
          classes:
            'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-950/55 dark:text-emerald-300 dark:border-emerald-800/60',
        }
      : {
          label: 'Balanced',
          classes:
            'bg-stone-100 text-stone-700 border-stone-200 dark:bg-stone-800/80 dark:text-stone-300 dark:border-stone-700',
        };

  return (
    <tr className="hover:bg-surface-hover transition-colors">
      <td className="px-4 py-2.5">
        <div className="flex items-center gap-2.5">
          <UserAvatar user={member} size="sm" />
          <div className="min-w-0">
            <div className="font-medium text-ink truncate">{member.fullName}</div>
            <div className="text-[11px] text-ink-secondary truncate">{member.email}</div>
          </div>
        </div>
      </td>
      <td className="px-4 py-2.5 text-right font-mono font-medium text-ink tabular-nums">
        {member.openCount}
      </td>
      <td className="px-4 py-2.5 text-right font-mono text-ink-secondary tabular-nums">
        {member.inProgressCount}
      </td>
      <td className="px-4 py-2.5 text-right font-mono tabular-nums">
        <span
          className={
            member.overdueCount > 0
              ? 'font-semibold text-rose-700 bg-rose-50 border border-rose-200 dark:text-rose-300 dark:bg-rose-950/55 dark:border-rose-800/60 rounded px-1.5 py-0.5'
              : 'text-ink-muted'
          }
        >
          {member.overdueCount}
        </span>
      </td>
      <td className="px-4 py-2.5 text-right font-mono text-emerald-700 dark:text-emerald-400 tabular-nums">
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
