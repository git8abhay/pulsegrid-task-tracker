import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Bell,
  CheckSquare,
  FolderKanban,
  Keyboard,
  Layers,
  LayoutDashboard,
  ListTodo,
  LogOut,
  Menu,
  Users,
  X,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import api, { ALERTS_REFRESH_EVENT } from '../../lib/api';
import { Link, useRouter } from '../../lib/router';
import type { AlertsResponse } from '../../types/api';
import { AlertsDrawer } from '../alerts/AlertsDrawer';
import { RoleBadge, UserAvatar } from '../ui/Badges';
import { Modal } from '../ui/Modal';
import { ThemeToggle } from '../ui/ThemeToggle';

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
  const { pathname, navigate } = useRouter();
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const [alertsOpen, setAlertsOpen] = useState(false);
  const [shortcutsOpen, setShortcutsOpen] = useState(false);
  const [alerts, setAlerts] = useState<AlertsResponse | null>(null);
  const [alertsLoading, setAlertsLoading] = useState(false);
  const gPendingRef = useRef(false);
  const gTimerRef = useRef<number | null>(null);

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
    if (!user) {
      setAlerts(null);
      setAlertsOpen(false);
      return;
    }
    void fetchAlerts();
  }, [user, pathname, fetchAlerts]);

  useEffect(() => {
    if (!user) return;
    const handleRefreshAlerts = () => {
      void fetchAlerts();
    };
    window.addEventListener(ALERTS_REFRESH_EVENT, handleRefreshAlerts);
    return () => window.removeEventListener(ALERTS_REFRESH_EVENT, handleRefreshAlerts);
  }, [user, fetchAlerts]);

  useEffect(() => {
    if (!user) return;
    const isTypingTarget = (target: EventTarget | null) => {
      if (!(target instanceof HTMLElement)) return false;
      const tag = target.tagName;
      return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || target.isContentEditable;
    };

    const clearGPending = () => {
      gPendingRef.current = false;
      if (gTimerRef.current !== null) {
        window.clearTimeout(gTimerRef.current);
        gTimerRef.current = null;
      }
    };

    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        clearGPending();
        if (shortcutsOpen) setShortcutsOpen(false);
        if (alertsOpen) setAlertsOpen(false);
        if (mobileNavOpen) setMobileNavOpen(false);
        return;
      }

      if (e.metaKey || e.ctrlKey || e.altKey || isTypingTarget(e.target)) {
        return;
      }

      if (e.key === '?') {
        e.preventDefault();
        clearGPending();
        setShortcutsOpen((prev) => !prev);
        return;
      }

      if (e.key === '/') {
        const searchInput = document.querySelector<HTMLInputElement>('[data-search-input="true"]');
        if (searchInput) {
          e.preventDefault();
          clearGPending();
          searchInput.focus();
          searchInput.select();
        }
        return;
      }

      const keyLower = e.key.toLowerCase();
      if (gPendingRef.current) {
        clearGPending();
        if (keyLower === 'd') {
          e.preventDefault();
          navigate('/dashboard');
        } else if (keyLower === 'p') {
          e.preventDefault();
          navigate('/projects');
        } else if (keyLower === 't') {
          e.preventDefault();
          navigate('/tasks');
        }
        return;
      }

      if (keyLower === 'g') {
        gPendingRef.current = true;
        gTimerRef.current = window.setTimeout(() => {
          gPendingRef.current = false;
          gTimerRef.current = null;
        }, 1000);
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('keydown', handleKeyDown);
      clearGPending();
    };
  }, [user, navigate, shortcutsOpen, alertsOpen, mobileNavOpen]);

  if (!user) {
    return null;
  }

  const isNavActive = (itemPath: string) => {
    if (itemPath === '/projects') {
      return pathname === '/projects' || pathname.startsWith('/projects/');
    }
    return pathname === itemPath;
  };

  const myAlerts = alerts?.myAlerts ?? [];
  const otherTeamAlerts =
    user.role === 'MANAGER'
      ? (alerts?.teamAlerts ?? []).filter((a) => !a.assignedToCurrentUser)
      : [];
  const unreadMentions = alerts?.mentions ?? [];
  const badgeCount = myAlerts.length + otherTeamAlerts.length + unreadMentions.length;

  const hasPersonalAlerts = myAlerts.length > 0 || unreadMentions.length > 0;

  return (
    <div className="min-h-screen bg-canvas text-ink flex overflow-x-hidden">
      {/* Desktop Sidebar (lg+) */}
      <aside className="hidden lg:flex lg:w-60 lg:flex-col lg:fixed lg:inset-y-0 bg-surface-chrome border-r border-line">
        <SidebarContent
          user={user}
          isNavActive={isNavActive}
          onLogout={logout}
        />
      </aside>

      {/* Mobile & Tablet Slide-Over Drawer (< 1024px) */}
      <div
        className={`fixed inset-0 z-40 flex lg:hidden transition-opacity duration-200 ${
          mobileNavOpen ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none'
        }`}
        aria-hidden={!mobileNavOpen}
      >
        <div
          className="fixed inset-0 bg-stone-950/40 dark:bg-black/65 backdrop-blur-[1px]"
          onClick={() => setMobileNavOpen(false)}
        />
        <aside
          aria-label="Mobile navigation"
          className={`relative z-10 w-64 max-w-[80vw] bg-surface-chrome border-r border-line shadow-elevated flex flex-col h-full transform transition-transform duration-200 ease-out ${
            mobileNavOpen ? 'translate-x-0' : '-translate-x-full'
          }`}
        >
          <div className="absolute right-2.5 top-3">
            <button
              type="button"
              onClick={() => setMobileNavOpen(false)}
              aria-label="Close navigation"
              className="p-1.5 rounded-lg text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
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

      {/* Main Content */}
      <div className="flex-1 lg:pl-60 flex flex-col min-w-0">
        <header className="h-14 bg-surface-chrome/95 backdrop-blur-sm border-b border-line px-4 sm:px-6 flex items-center justify-between gap-3 sticky top-0 z-30">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileNavOpen(true)}
              aria-label="Open navigation"
              className="lg:hidden p-1.5 rounded-lg border border-line bg-surface text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
            >
              <Menu className="h-4 w-4" />
            </button>
            <div className="min-w-0">
              <h1 className="text-sm font-semibold text-ink truncate">{title}</h1>
              {subtitle && <p className="text-[11px] text-ink-secondary truncate">{subtitle}</p>}
            </div>
          </div>

          <div className="flex items-center gap-2 sm:gap-2.5 shrink-0">
            <div className="hidden xs:block sm:block">
              <RoleBadge role={user.role} />
            </div>

            <button
              type="button"
              onClick={() => setShortcutsOpen(true)}
              title="Keyboard shortcuts (?)"
              aria-label="Keyboard shortcuts"
              className="inline-flex items-center justify-center rounded-lg border border-line bg-surface p-1.5 text-ink-secondary shadow-card transition-all duration-150 hover:border-line-strong hover:bg-surface-hover hover:text-ink focus:outline-none focus:ring-2 focus:ring-accent/40"
            >
              <Keyboard className="h-3.5 w-3.5" />
            </button>

            <ThemeToggle showLabel />

            <button
              type="button"
              onClick={() => {
                setAlertsOpen(true);
                void fetchAlerts();
              }}
              aria-label="Open overdue alerts"
              className="relative inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs font-medium text-ink shadow-card transition-all duration-150 hover:border-line-strong hover:bg-surface-hover focus:outline-none focus:ring-2 focus:ring-accent/40"
            >
              <Bell className="h-3.5 w-3.5 text-ink-secondary" />
              <span className="hidden sm:inline">Alerts</span>
              {badgeCount > 0 && (
                <span
                  className={`inline-flex items-center justify-center min-w-[18px] h-[18px] px-1 rounded-full font-mono text-[10px] font-semibold text-white ${
                    hasPersonalAlerts ? 'bg-rose-600' : 'bg-accent'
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

      <Modal
        open={shortcutsOpen}
        onClose={() => setShortcutsOpen(false)}
        title="Keyboard Shortcuts"
        subtitle="Navigate and filter across PulseGrid without leaving your keyboard"
        maxWidthClass="max-w-md"
      >
        <div className="space-y-2.5 text-xs">
          {[
            { keys: ['/'], desc: 'Focus search input on the current page' },
            { keys: ['g', 'd'], desc: 'Go to Dashboard' },
            { keys: ['g', 'p'], desc: 'Go to Projects' },
            { keys: ['g', 't'], desc: 'Go to All Tasks' },
            { keys: ['?'], desc: 'Toggle Keyboard Shortcuts dialog' },
            { keys: ['Esc'], desc: 'Close open drawer, modal, or alerts panel' },
          ].map((shortcut) => (
            <div
              key={shortcut.desc}
              className="flex items-center justify-between gap-3 rounded-lg border border-line bg-surface-subtle/50 px-3 py-2"
            >
              <span className="text-ink-secondary">{shortcut.desc}</span>
              <span className="inline-flex items-center gap-1 shrink-0">
                {shortcut.keys.map((k, idx) => (
                  <React.Fragment key={k}>
                    {idx > 0 && <span className="text-ink-muted text-[10px]">then</span>}
                    <kbd className="inline-flex items-center justify-center min-w-[24px] px-1.5 py-0.5 rounded border border-line-strong bg-surface font-mono text-[11px] font-semibold text-ink shadow-card">
                      {k}
                    </kbd>
                  </React.Fragment>
                ))}
              </span>
            </div>
          ))}
        </div>
      </Modal>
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
      <div className="h-14 px-4 border-b border-line flex items-center gap-2.5">
        <div className="h-8 w-8 rounded-lg bg-accent text-white flex items-center justify-center shadow-sm">
          <Layers className="h-4 w-4" />
        </div>
        <div className="min-w-0">
          <div className="text-sm font-semibold tracking-tight text-ink leading-none">
            PulseGrid
          </div>
          <div className="font-mono text-[10px] text-ink-muted mt-1">v0.1.0</div>
        </div>
      </div>

      <nav className="flex-1 px-3 py-3.5 space-y-1 overflow-y-auto">
        {[
          ...NAV_ITEMS,
          ...(user.role === 'MANAGER'
            ? [{ label: 'Team', path: '/team', icon: Users }]
            : []),
        ].map((item) => {
          const Icon = item.icon;
          const active = isNavActive(item.path);
          return (
            <Link
              key={item.path}
              to={item.path}
              onClick={onNavigate}
              className={`flex items-center gap-2.5 px-3 py-2 rounded-lg text-xs font-medium transition-all duration-150 ${
                active
                  ? 'bg-accent-soft text-accent-text border border-accent-border shadow-card'
                  : 'text-ink-secondary hover:text-ink hover:bg-surface-hover border border-transparent'
              }`}
            >
              <Icon className={`h-4 w-4 ${active ? 'text-accent' : 'text-ink-muted'}`} />
              {item.label}
            </Link>
          );
        })}
      </nav>

      <div className="p-3.5 border-t border-line bg-surface-chrome">
        <div className="flex items-center gap-2.5 mb-3">
          <UserAvatar user={user} size="md" />
          <div className="min-w-0 flex-1">
            <p className="text-xs font-medium text-ink truncate">{user.fullName}</p>
            <p className="text-[11px] text-ink-secondary truncate">{user.email}</p>
          </div>
        </div>
        <button
          type="button"
          onClick={onLogout}
          className="w-full inline-flex items-center justify-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs font-medium text-ink-secondary shadow-card transition-colors hover:border-line-strong hover:text-ink hover:bg-surface-hover focus:outline-none focus:ring-2 focus:ring-accent/40"
        >
          <LogOut className="h-3.5 w-3.5" />
          Sign out
        </button>
      </div>
    </div>
  );
}
