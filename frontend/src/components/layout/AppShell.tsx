import React, { useCallback, useEffect, useState } from 'react';
import {
  Bell,
  CheckSquare,
  FolderKanban,
  Layers,
  LayoutDashboard,
  ListTodo,
  LogOut,
  Menu,
  X,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import api, { ALERTS_REFRESH_EVENT } from '../../lib/api';
import { Link, useRouter } from '../../lib/router';
import type { AlertsResponse } from '../../types/api';
import { AlertsDrawer } from '../alerts/AlertsDrawer';
import { RoleBadge, UserAvatar } from '../ui/Badges';

interface AppShellProps {
  title: string;
  subtitle?: string;
  children: React.ReactNode;
}

const NAV_ITEMS = [
  { label: 'Dashboard', path: '/dashboard', icon: LayoutDashboard },
  { label: 'My Tasks', path: '/tasks/my', icon: CheckSquare },
  { label: 'All Tasks', path: '/tasks', icon: ListTodo },
  { label: 'Projects', path: '/projects', icon: FolderKanban },
];

export function AppShell({ title, subtitle, children }: AppShellProps) {
  const { user, logout } = useAuth();
  const { pathname } = useRouter();
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [alertsOpen, setAlertsOpen] = useState(false);
  const [alerts, setAlerts] = useState<AlertsResponse | null>(null);
  const [alertsLoading, setAlertsLoading] = useState(false);

  const fetchAlerts = useCallback(async () => {
    setAlertsLoading(true);
    try {
      const { data } = await api.get<AlertsResponse>('/alerts');
      setAlerts(data);
    } catch {
      // Errors handled silently on background badge polling; drawer shows manual refresh
    } finally {
      setAlertsLoading(false);
    }
  }, []);

  useEffect(() => {
    if (user) {
      void fetchAlerts();
    }
  }, [user, pathname, fetchAlerts]);

  useEffect(() => {
    if (!user) return;
    const handleRefreshAlerts = () => {
      void fetchAlerts();
    };
    window.addEventListener(ALERTS_REFRESH_EVENT, handleRefreshAlerts);
    return () => window.removeEventListener(ALERTS_REFRESH_EVENT, handleRefreshAlerts);
  }, [user, fetchAlerts]);

  if (!user) {
    return null;
  }

  const isNavActive = (itemPath: string) => {
    if (itemPath === '/projects') {
      return pathname === '/projects' || pathname.startsWith('/projects/');
    }
    return pathname === itemPath;
  };

  const badgeCount =
    alerts && alerts.myAlertCount > 0
      ? alerts.myAlertCount
      : user.role === 'MANAGER' && alerts
        ? alerts.teamAlertCount
        : 0;

  const hasPersonalAlerts = (alerts?.myAlertCount ?? 0) > 0;

  return (
    <div className="min-h-screen bg-[#F8FAFC] text-slate-900 flex">
      {/* Desktop Sidebar */}
      <aside className="hidden md:flex md:w-56 md:flex-col md:fixed md:inset-y-0 bg-white border-r border-slate-200">
        <SidebarContent
          user={user}
          isNavActive={isNavActive}
          onLogout={logout}
        />
      </aside>

      {/* Mobile Sidebar */}
      {mobileNavOpen && (
        <div className="fixed inset-0 z-40 flex md:hidden">
          <div
            className="fixed inset-0 bg-slate-900/25"
            onClick={() => setMobileNavOpen(false)}
          />
          <aside className="relative z-10 w-60 bg-white border-r border-slate-200 flex flex-col h-full">
            <div className="absolute right-2 top-3">
              <button
                type="button"
                onClick={() => setMobileNavOpen(false)}
                className="p-1.5 rounded-md text-slate-500 hover:bg-slate-100"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <SidebarContent
              user={user}
              isNavActive={isNavActive}
              onNavigate={() => setMobileNavOpen(false)}
              onLogout={logout}
            />
          </aside>
        </div>
      )}

      {/* Main Content */}
      <div className="flex-1 md:pl-56 flex flex-col min-w-0">
        <header className="h-14 bg-white border-b border-slate-200 px-4 sm:px-6 flex items-center justify-between gap-4 sticky top-0 z-30">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileNavOpen(true)}
              aria-label="Open navigation"
              className="md:hidden p-1.5 rounded-md text-slate-600 hover:bg-slate-100"
            >
              <Menu className="h-4 w-4" />
            </button>
            <div className="min-w-0">
              <h1 className="text-sm font-semibold text-slate-900 truncate">{title}</h1>
              {subtitle && <p className="text-[11px] text-slate-500 truncate">{subtitle}</p>}
            </div>
          </div>

          <div className="flex items-center gap-3 shrink-0">
            <RoleBadge role={user.role} />

            <button
              type="button"
              onClick={() => {
                setAlertsOpen(true);
                void fetchAlerts();
              }}
              aria-label="Open overdue alerts"
              className="relative inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 hover:border-slate-300"
            >
              <Bell className="h-4 w-4 text-slate-600" />
              <span className="hidden sm:inline">Alerts</span>
              {badgeCount > 0 && (
                <span
                  className={`inline-flex items-center justify-center min-w-[18px] h-[18px] px-1 rounded-full font-mono text-[10px] font-semibold text-white ${
                    hasPersonalAlerts ? 'bg-rose-600' : 'bg-amber-600'
                  }`}
                >
                  {badgeCount}
                </span>
              )}
            </button>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-6 max-w-7xl w-full mx-auto">{children}</main>
      </div>

      <AlertsDrawer
        open={alertsOpen}
        onClose={() => setAlertsOpen(false)}
        alerts={alerts}
        loading={alertsLoading}
        userRole={user.role}
        onRefresh={fetchAlerts}
      />
    </div>
  );
}

function SidebarContent({
  user,
  isNavActive,
  onNavigate,
  onLogout,
}: {
  user: NonNullable<ReturnType<typeof useAuth>['user']>;
  isNavActive: (path: string) => boolean;
  onNavigate?: () => void;
  onLogout: () => void;
}) {
  return (
    <div className="flex flex-col h-full">
      <div className="h-14 px-4 border-b border-slate-200 flex items-center gap-2.5">
        <div className="h-7 w-7 rounded-md bg-slate-900 text-white flex items-center justify-center">
          <Layers className="h-4 w-4" />
        </div>
        <div className="min-w-0">
          <div className="text-sm font-semibold tracking-tight text-slate-900 leading-none">
            PulseGrid
          </div>
          <div className="font-mono text-[10px] text-slate-400 mt-0.5">v0.1.0</div>
        </div>
      </div>

      <nav className="flex-1 px-2.5 py-3 space-y-0.5">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          const active = isNavActive(item.path);
          return (
            <Link
              key={item.path}
              to={item.path}
              onClick={onNavigate}
              className={`flex items-center gap-2.5 px-2.5 py-1.5 rounded-md text-xs font-medium transition-colors ${
                active
                  ? 'bg-slate-100 text-slate-900'
                  : 'text-slate-600 hover:text-slate-900 hover:bg-slate-50'
              }`}
            >
              <Icon className={`h-4 w-4 ${active ? 'text-slate-900' : 'text-slate-400'}`} />
              {item.label}
            </Link>
          );
        })}
      </nav>

      <div className="p-3 border-t border-slate-200">
        <div className="flex items-center gap-2.5 mb-2.5">
          <UserAvatar user={user} size="md" />
          <div className="min-w-0 flex-1">
            <p className="text-xs font-medium text-slate-900 truncate">{user.fullName}</p>
            <p className="text-[11px] text-slate-500 truncate">{user.email}</p>
          </div>
        </div>
        <button
          type="button"
          onClick={onLogout}
          className="w-full inline-flex items-center justify-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-600 hover:text-slate-900 hover:bg-slate-50"
        >
          <LogOut className="h-3.5 w-3.5" />
          Sign out
        </button>
      </div>
    </div>
  );
}
