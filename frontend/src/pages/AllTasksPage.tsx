import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  ArrowDown,
  ArrowUp,
  Bookmark,
  BookmarkPlus,
  ChevronLeft,
  ChevronRight,
  Columns3,
  Download,
  Inbox,
  LayoutList,
  Link2,
  Plus,
  RotateCcw,
  Search,
  Sparkles,
  X,
} from 'lucide-react';
import { AppShell } from '../components/layout/AppShell';
import { BulkReportModal } from '../components/tasks/BulkReportModal';
import { KanbanBoard } from '../components/tasks/KanbanBoard';
import { TaskDetailDrawer } from '../components/tasks/TaskDetailDrawer';
import {
  ALL_TASK_PRIORITIES,
  ALL_TASK_STATUSES,
  PriorityBadge,
  StatusBadge,
  UserAvatar,
  getPriorityLabel,
  getStatusLabel,
} from '../components/ui/Badges';
import { Modal } from '../components/ui/Modal';
import { useAuth } from '../context/AuthContext';
import api, {
  extractApiErrorMessage,
  notifyAlertsChanged,
  notifyDashboardChanged,
  notifyProjectsChanged,
} from '../lib/api';
import type {
  BulkTaskAction,
  BulkTaskRequest,
  BulkTaskResponse,
  CreateTaskPayload,
  PagedResponse,
  ProjectDetail,
  ProjectSummary,
  SortDir,
  TaskItem,
  TaskPriority,
  TaskSortBy,
  TaskStatus,
  UserSummary,
} from '../types/api';

const PAGE_SIZE = 20;

interface FilterPreset {
  projectId: string;
  status: TaskStatus | '';
  priority: TaskPriority | '';
  assigneeId: string;
  overdueOnly: boolean;
  search: string;
}

interface SavedFilterView {
  id: string;
  name: string;
  builtIn?: boolean;
  filters: FilterPreset;
}

function getSavedViewsStorageKey(userId: string): string {
  return `pulsegrid_saved_views_${userId}`;
}

function loadSavedViews(userId: string | undefined): SavedFilterView[] {
  if (!userId) return [];
  try {
    const raw = localStorage.getItem(getSavedViewsStorageKey(userId));
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function AllTasksPage() {
  const { user } = useAuth();
  const isManager = user?.role === 'MANAGER';

  // Filter & sort state (100% server-side)
  const [searchInput, setSearchInput] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [projectId, setProjectId] = useState('');
  const [status, setStatus] = useState<TaskStatus | ''>('');
  const [assigneeId, setAssigneeId] = useState('');
  const [priority, setPriority] = useState<TaskPriority | ''>('');
  const [overdueOnly, setOverdueOnly] = useState(false);
  const [sortBy, setSortBy] = useState<TaskSortBy>('updatedAt');
  const [sortDir, setSortDir] = useState<SortDir>('desc');
  const [page, setPage] = useState(0);

  // Reference options
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [users, setUsers] = useState<UserSummary[]>([]);

  // Data state
  const [pagedData, setPagedData] = useState<PagedResponse<TaskItem> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [exporting, setExporting] = useState(false);

  // Bulk selection & execution state
  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set());
  const [bulkAction, setBulkAction] = useState<BulkTaskAction>('CHANGE_STATUS');
  const [bulkStatus, setBulkStatus] = useState<TaskStatus>('IN_PROGRESS');
  const [bulkUserId, setBulkUserId] = useState('');
  const [bulkDueDate, setBulkDueDate] = useState('');
  const [bulkClearDueDate, setBulkClearDueDate] = useState(false);
  const [bulkSubmitting, setBulkSubmitting] = useState(false);
  const [bulkError, setBulkError] = useState<string | null>(null);

  // Bulk report modal state
  const [bulkReport, setBulkReport] = useState<BulkTaskResponse | null>(null);
  const [bulkReportAction, setBulkReportAction] = useState<BulkTaskAction | null>(null);
  const [reportModalOpen, setReportModalOpen] = useState(false);

  // Task detail drawer state
  const [activeTaskId, setActiveTaskId] = useState<string | null>(null);

  // List / Board view state
  const [viewMode, setViewMode] = useState<'list' | 'board'>('list');
  const [boardError, setBoardError] = useState<string | null>(null);
  const [movingTaskId, setMovingTaskId] = useState<string | null>(null);

  // Saved Filter Views state
  const [savedViews, setSavedViews] = useState<SavedFilterView[]>(() => loadSavedViews(user?.id));
  const [savingViewOpen, setSavingViewOpen] = useState(false);
  const [newViewName, setNewViewName] = useState('');

  useEffect(() => {
    setSavedViews(loadSavedViews(user?.id));
  }, [user?.id]);

  const builtInViews = useMemo<SavedFilterView[]>(
    () => [
      {
        id: 'builtin-my-overdue',
        name: 'My Overdue',
        builtIn: true,
        filters: {
          projectId: '',
          status: '',
          priority: '',
          assigneeId: user?.id ?? '',
          overdueOnly: true,
          search: '',
        },
      },
      {
        id: 'builtin-high-priority-open',
        name: 'High Priority Open',
        builtIn: true,
        filters: {
          projectId: '',
          status: 'IN_PROGRESS',
          priority: 'HIGH',
          assigneeId: '',
          overdueOnly: false,
          search: '',
        },
      },
    ],
    [user?.id]
  );

  const allFilterViews = useMemo(
    () => [...builtInViews, ...savedViews],
    [builtInViews, savedViews]
  );

  // Create Task modal state
  const [createTaskOpen, setCreateTaskOpen] = useState(false);
  const [createProjectId, setCreateProjectId] = useState('');
  const [createProjectDetail, setCreateProjectDetail] = useState<ProjectDetail | null>(null);
  const [loadingCreateProject, setLoadingCreateProject] = useState(false);
  const [createTitle, setCreateTitle] = useState('');
  const [createDescription, setCreateDescription] = useState('');
  const [createPriority, setCreatePriority] = useState<TaskPriority>('MEDIUM');
  const [createDueDate, setCreateDueDate] = useState('');
  const [createAssigneeIds, setCreateAssigneeIds] = useState<string[]>([]);
  const [creatingTask, setCreatingTask] = useState(false);
  const [createTaskError, setCreateTaskError] = useState<string | null>(null);

  // Debounce search input (300ms)
  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(searchInput.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  // Load filter dropdown options from live /projects and /users endpoints
  useEffect(() => {
    let cancelled = false;
    async function loadOptions() {
      try {
        const [projRes, usersRes] = await Promise.all([
          api.get<ProjectSummary[]>('/projects'),
          api.get<UserSummary[]>('/users'),
        ]);
        if (!cancelled) {
          setProjects(projRes.data);
          setUsers(usersRes.data);
          if (usersRes.data.length > 0) {
            setBulkUserId((prev) => prev || usersRes.data[0].id);
          }
        }
      } catch {
        // Main query handles error display if API is unreachable
      }
    }
    void loadOptions();
    return () => {
      cancelled = true;
    };
  }, []);

  // Load live project members whenever selected project changes in Create Task modal
  useEffect(() => {
    if (!createTaskOpen || !createProjectId) {
      setCreateProjectDetail(null);
      return;
    }
    let cancelled = false;
    setLoadingCreateProject(true);
    setCreateAssigneeIds([]);
    api
      .get<ProjectDetail>(`/projects/${createProjectId}`)
      .then((res) => {
        if (!cancelled) {
          setCreateProjectDetail(res.data);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setCreateProjectDetail(null);
          setCreateTaskError(extractApiErrorMessage(err, 'Failed to load project members.'));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoadingCreateProject(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [createTaskOpen, createProjectId]);

  const buildFilterQueryParams = useCallback(() => {
    const params: Record<string, string | number | boolean> = {
      sortBy,
      sortDir,
    };
    if (debouncedSearch) params.search = debouncedSearch;
    if (projectId) params.projectId = projectId;
    if (status) params.status = status;
    if (assigneeId) params.assigneeId = assigneeId;
    if (priority) params.priority = priority;
    if (overdueOnly) params.overdue = true;
    return params;
  }, [debouncedSearch, projectId, status, assigneeId, priority, overdueOnly, sortBy, sortDir]);

  const fetchTasks = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const { data } = await api.get<PagedResponse<TaskItem>>('/tasks', {
        params: {
          ...buildFilterQueryParams(),
          page: viewMode === 'board' ? 0 : page,
          size: viewMode === 'board' ? 100 : PAGE_SIZE,
        },
      });
      setPagedData(data);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to load tasks.'));
    } finally {
      setLoading(false);
    }
  }, [buildFilterQueryParams, page, viewMode]);

  useEffect(() => {
    void fetchTasks();
  }, [fetchTasks]);

  const tasks = pagedData?.content ?? [];
  const totalElements = pagedData?.totalElements ?? 0;
  const totalPages = pagedData?.totalPages ?? 0;

  const hasActiveFilters = Boolean(
    searchInput.trim() || projectId || status || assigneeId || priority || overdueOnly
  );

  const resetFilters = () => {
    setSearchInput('');
    setDebouncedSearch('');
    setProjectId('');
    setStatus('');
    setAssigneeId('');
    setPriority('');
    setOverdueOnly(false);
    setSortBy('updatedAt');
    setSortDir('desc');
    setPage(0);
  };

  const applyFilterView = (view: SavedFilterView) => {
    setProjectId(view.filters.projectId);
    setStatus(view.filters.status);
    setPriority(view.filters.priority);
    setAssigneeId(view.filters.assigneeId);
    setOverdueOnly(view.filters.overdueOnly);
    setSearchInput(view.filters.search);
    setDebouncedSearch(view.filters.search.trim());
    setPage(0);
  };

  const isViewActive = (view: SavedFilterView) =>
    projectId === view.filters.projectId &&
    status === view.filters.status &&
    priority === view.filters.priority &&
    assigneeId === view.filters.assigneeId &&
    overdueOnly === view.filters.overdueOnly &&
    searchInput.trim() === view.filters.search.trim();

  const handleSaveCurrentView = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmedName = newViewName.trim();
    if (!trimmedName || !user?.id) return;

    const newView: SavedFilterView = {
      id: `view-${Date.now()}`,
      name: trimmedName,
      filters: {
        projectId,
        status,
        priority,
        assigneeId,
        overdueOnly,
        search: searchInput.trim(),
      },
    };
    const nextViews = [...savedViews, newView];
    setSavedViews(nextViews);
    try {
      localStorage.setItem(getSavedViewsStorageKey(user.id), JSON.stringify(nextViews));
    } catch {
      // Ignore storage quota errors
    }
    setNewViewName('');
    setSavingViewOpen(false);
  };

  const handleDeleteSavedView = (viewId: string) => {
    const nextViews = savedViews.filter((v) => v.id !== viewId);
    setSavedViews(nextViews);
    if (user?.id) {
      try {
        localStorage.setItem(getSavedViewsStorageKey(user.id), JSON.stringify(nextViews));
      } catch {
        // Ignore storage quota errors
      }
    }
  };

  const handleMoveBoardTask = async (task: TaskItem, targetStatus: TaskStatus) => {
    const previousPagedData = pagedData;
    setBoardError(null);
    setMovingTaskId(task.id);
    setPagedData((prev) =>
      prev
        ? {
            ...prev,
            content: prev.content.map((item) =>
              item.id === task.id ? { ...item, status: targetStatus } : item
            ),
          }
        : prev
    );

    try {
      const { data } = await api.put<TaskItem>(`/tasks/${task.id}`, {
        title: task.title,
        description: task.description ?? null,
        priority: task.priority,
        dueDate: task.dueDate ?? null,
        status: targetStatus,
        assigneeIds: task.assignees.map((a) => a.id),
      });
      setPagedData((prev) =>
        prev
          ? {
              ...prev,
              content: prev.content.map((item) => (item.id === task.id ? data : item)),
            }
          : prev
      );
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setPagedData(previousPagedData);
      setBoardError(
        extractApiErrorMessage(err, `Failed to move ${task.taskKey} to ${getStatusLabel(targetStatus)}.`)
      );
    } finally {
      setMovingTaskId(null);
    }
  };

  const handleExportCsv = async () => {
    setExporting(true);
    setError(null);
    try {
      const response = await api.get<Blob>('/tasks/export.csv', {
        params: buildFilterQueryParams(),
        responseType: 'blob',
      });
      const blob = new Blob([response.data], { type: 'text/csv;charset=utf-8;' });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement('a');
      const disposition = response.headers['content-disposition'] as string | undefined;
      const match = disposition?.match(/filename="([^"]+)"/);
      link.href = url;
      link.download = match?.[1] ?? 'tasks-export.csv';
      document.body.appendChild(link);
      link.click();
      link.remove();
      window.URL.revokeObjectURL(url);
    } catch (err) {
      setError(extractApiErrorMessage(err, 'Failed to export tasks CSV.'));
    } finally {
      setExporting(false);
    }
  };

  const allOnPageSelected = useMemo(
    () => tasks.length > 0 && tasks.every((t) => selectedIds.has(t.id)),
    [tasks, selectedIds]
  );

  const toggleSelectAllOnPage = () => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (allOnPageSelected) {
        tasks.forEach((t) => next.delete(t.id));
      } else {
        tasks.forEach((t) => next.add(t.id));
      }
      return next;
    });
  };

  const toggleRowSelection = (taskId: string) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(taskId)) {
        next.delete(taskId);
      } else {
        next.add(taskId);
      }
      return next;
    });
  };

  const canApplyBulk = useMemo(() => {
    if (selectedIds.size === 0 || bulkSubmitting) return false;
    if (bulkAction === 'CHANGE_STATUS') return Boolean(bulkStatus);
    if (bulkAction === 'ASSIGN_USER' || bulkAction === 'UNASSIGN_USER') return Boolean(bulkUserId);
    if (bulkAction === 'SET_DUE_DATE') return bulkClearDueDate || Boolean(bulkDueDate);
    return false;
  }, [selectedIds.size, bulkSubmitting, bulkAction, bulkStatus, bulkUserId, bulkDueDate, bulkClearDueDate]);

  const handleExecuteBulk = async () => {
    if (!canApplyBulk) return;
    setBulkSubmitting(true);
    setBulkError(null);
    try {
      const payload: BulkTaskRequest = {
        taskIds: Array.from(selectedIds),
        action: bulkAction,
      };
      if (bulkAction === 'CHANGE_STATUS') {
        payload.status = bulkStatus;
      } else if (bulkAction === 'ASSIGN_USER' || bulkAction === 'UNASSIGN_USER') {
        payload.userId = bulkUserId;
      } else if (bulkAction === 'SET_DUE_DATE') {
        payload.dueDate = bulkClearDueDate ? null : bulkDueDate;
      }

      const { data } = await api.post<BulkTaskResponse>('/tasks/bulk', payload);
      setBulkReport(data);
      setBulkReportAction(bulkAction);
      setReportModalOpen(true);
      setSelectedIds(new Set());
      await fetchTasks();
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setBulkError(extractApiErrorMessage(err, 'Bulk operation request failed.'));
    } finally {
      setBulkSubmitting(false);
    }
  };

  const openCreateTaskModal = () => {
    const defaultProjId = projectId || projects[0]?.id || '';
    setCreateProjectId(defaultProjId);
    setCreateTitle('');
    setCreateDescription('');
    setCreatePriority('MEDIUM');
    setCreateDueDate('');
    setCreateAssigneeIds([]);
    setCreateTaskError(null);
    setCreateTaskOpen(true);
  };

  const toggleCreateAssignee = (memberId: string) => {
    setCreateAssigneeIds((prev) =>
      prev.includes(memberId) ? prev.filter((id) => id !== memberId) : [...prev, memberId]
    );
  };

  const handleCreateTask = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!createProjectId) return;
    setCreateTaskError(null);
    setCreatingTask(true);
    try {
      const payload: CreateTaskPayload = {
        title: createTitle.trim(),
        description: createDescription.trim() || undefined,
        priority: createPriority,
        dueDate: createDueDate || null,
        assigneeIds: createAssigneeIds,
      };
      await api.post<TaskItem>(`/projects/${createProjectId}/tasks`, payload);
      setCreateTaskOpen(false);
      await fetchTasks();
      notifyAlertsChanged();
      notifyDashboardChanged();
      notifyProjectsChanged();
    } catch (err) {
      setCreateTaskError(extractApiErrorMessage(err, 'Could not create task.'));
    } finally {
      setCreatingTask(false);
    }
  };

  const rangeStart = totalElements === 0 ? 0 : page * PAGE_SIZE + 1;
  const rangeEnd = totalElements === 0 ? 0 : Math.min((page + 1) * PAGE_SIZE, totalElements);

  const selectClass =
    'rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs text-ink focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors';

  const modalInputClass =
    'w-full rounded-lg border border-line bg-surface px-3 py-1.5 text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors';

  return (
    <AppShell
      title="All Tasks"
      subtitle="Cross-project search, multi-select bulk updates, and filtered CSV export"
    >
      <div className="space-y-4 pb-24">
        {/* Filter & Export Toolbar */}
        <section className="rounded-xl border border-line bg-surface p-3.5 sm:p-4 shadow-card space-y-3">
          <div className="flex flex-col lg:flex-row lg:items-center gap-2.5">
            {/* Debounced text search */}
            <div className="relative flex-1 min-w-0">
              <Search className="h-3.5 w-3.5 text-ink-muted absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                data-search-input="true"
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search by task title or description... (press /)"
                aria-label="Search tasks"
                className="w-full rounded-lg border border-line bg-surface pl-8 pr-8 py-1.5 text-xs text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20 transition-colors"
              />
              {searchInput && (
                <button
                  type="button"
                  onClick={() => setSearchInput('')}
                  aria-label="Clear search"
                  className="absolute right-2 top-1/2 -translate-y-1/2 p-0.5 text-ink-muted hover:text-ink"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              )}
            </div>

            {/* Sort, View Mode & CSV Export */}
            <div className="flex items-center gap-2 flex-wrap shrink-0">
              <div
                role="group"
                aria-label="Task view mode"
                className="inline-flex items-center rounded-lg border border-line bg-surface-chrome/70 p-0.5"
              >
                <button
                  type="button"
                  onClick={() => setViewMode('list')}
                  aria-pressed={viewMode === 'list'}
                  className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium transition-colors ${
                    viewMode === 'list'
                      ? 'bg-surface text-ink shadow-card border border-line'
                      : 'text-ink-secondary hover:text-ink'
                  }`}
                >
                  <LayoutList className="h-3.5 w-3.5" />
                  List
                </button>
                <button
                  type="button"
                  onClick={() => setViewMode('board')}
                  aria-pressed={viewMode === 'board'}
                  className={`inline-flex items-center gap-1 rounded-md px-2.5 py-1 text-xs font-medium transition-colors ${
                    viewMode === 'board'
                      ? 'bg-surface text-ink shadow-card border border-line'
                      : 'text-ink-secondary hover:text-ink'
                  }`}
                >
                  <Columns3 className="h-3.5 w-3.5" />
                  Board
                </button>
              </div>

              <div className="inline-flex items-center rounded-lg border border-line bg-surface overflow-hidden">
                <span className="px-2.5 py-1.5 bg-surface-chrome/70 border-r border-line text-[11px] font-medium text-ink-secondary">
                  Sort
                </span>
                <select
                  aria-label="Sort field"
                  value={sortBy}
                  onChange={(e) => {
                    setSortBy(e.target.value as TaskSortBy);
                    setPage(0);
                  }}
                  className="bg-surface px-2.5 py-1.5 text-xs font-medium text-ink focus:outline-none"
                >
                  <option value="updatedAt">Last Updated</option>
                  <option value="dueDate">Due Date</option>
                  <option value="priority">Priority</option>
                </select>
                <button
                  type="button"
                  onClick={() => {
                    setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
                    setPage(0);
                  }}
                  title={`Sort direction: ${sortDir.toUpperCase()}`}
                  aria-label="Toggle sort direction"
                  className="px-2 py-1.5 border-l border-line text-ink-secondary hover:text-ink hover:bg-surface-hover inline-flex items-center gap-1 font-mono text-[11px] transition-colors"
                >
                  {sortDir === 'asc' ? (
                    <>
                      <ArrowUp className="h-3.5 w-3.5" />
                      ASC
                    </>
                  ) : (
                    <>
                      <ArrowDown className="h-3.5 w-3.5" />
                      DESC
                    </>
                  )}
                </button>
              </div>

              <button
                type="button"
                disabled={exporting}
                onClick={() => void handleExportCsv()}
                className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink hover:bg-surface-hover hover:border-line-strong disabled:opacity-50 transition-colors"
              >
                <Download className="h-3.5 w-3.5 text-ink-secondary" />
                {exporting ? 'Exporting...' : 'Export CSV'}
              </button>

              <button
                type="button"
                disabled={projects.length === 0}
                onClick={openCreateTaskModal}
                title={projects.length === 0 ? 'No visible projects available' : 'Create a new task'}
                className="inline-flex items-center gap-1.5 rounded-lg bg-accent px-3 py-1.5 text-xs font-medium text-white shadow-sm hover:bg-accent-hover disabled:opacity-40 transition-colors focus:outline-none focus:ring-2 focus:ring-accent/40"
              >
                <Plus className="h-3.5 w-3.5" />
                Create Task
              </button>
            </div>
          </div>

          {/* Dropdown filters + Overdue toggle */}
          <div className="flex items-center gap-2 flex-wrap">
            <select
              aria-label="Filter by project"
              value={projectId}
              onChange={(e) => {
                setProjectId(e.target.value);
                setPage(0);
              }}
              className={selectClass}
            >
              <option value="">All Projects</option>
              {projects.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.projectKey} · {p.name}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by status"
              value={status}
              onChange={(e) => {
                setStatus(e.target.value as TaskStatus | '');
                setPage(0);
              }}
              className={selectClass}
            >
              <option value="">All Statuses</option>
              {ALL_TASK_STATUSES.map((s) => (
                <option key={s} value={s}>
                  {getStatusLabel(s)}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by assignee"
              value={assigneeId}
              onChange={(e) => {
                setAssigneeId(e.target.value);
                setPage(0);
              }}
              className={selectClass}
            >
              <option value="">All Assignees</option>
              {users.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.fullName}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by priority"
              value={priority}
              onChange={(e) => {
                setPriority(e.target.value as TaskPriority | '');
                setPage(0);
              }}
              className={selectClass}
            >
              <option value="">All Priorities</option>
              {ALL_TASK_PRIORITIES.map((p) => (
                <option key={p} value={p}>
                  {getPriorityLabel(p)}
                </option>
              ))}
            </select>

            <label
              className={`inline-flex items-center gap-2 rounded-lg border px-2.5 py-1.5 text-xs font-medium cursor-pointer select-none transition-colors ${
                overdueOnly
                  ? 'border-rose-300 bg-rose-50 text-rose-700 dark:border-rose-800/60 dark:bg-rose-950/55 dark:text-rose-300'
                  : 'border-line bg-surface text-ink-secondary hover:bg-surface-hover hover:border-line-strong'
              }`}
            >
              <input
                type="checkbox"
                checked={overdueOnly}
                onChange={(e) => {
                  setOverdueOnly(e.target.checked);
                  setPage(0);
                }}
                className="rounded border-line-strong text-rose-600 focus:ring-0"
              />
              Overdue Only
            </label>

            {hasActiveFilters && (
              <button
                type="button"
                onClick={resetFilters}
                className="inline-flex items-center gap-1 rounded-lg px-2.5 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
              >
                <RotateCcw className="h-3 w-3" />
                Reset
              </button>
            )}

            <button
              type="button"
              onClick={() => {
                setSavingViewOpen((prev) => !prev);
                setNewViewName('');
              }}
              className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs font-medium text-ink hover:bg-surface-hover hover:border-line-strong transition-colors ml-auto"
            >
              <BookmarkPlus className="h-3.5 w-3.5 text-accent" />
              Save View
            </button>
          </div>

          {savingViewOpen && (
            <form
              onSubmit={handleSaveCurrentView}
              className="pt-2 border-t border-line flex items-center gap-2 flex-wrap"
            >
              <input
                type="text"
                autoFocus
                required
                maxLength={40}
                value={newViewName}
                onChange={(e) => setNewViewName(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Escape') {
                    e.stopPropagation();
                    setSavingViewOpen(false);
                  }
                }}
                placeholder="Name this filter view (e.g. Blocked FIN-CORE)..."
                aria-label="Filter view name"
                className="flex-1 min-w-[200px] rounded-lg border border-line bg-surface px-3 py-1.5 text-xs text-ink placeholder:text-ink-muted focus:outline-none focus:border-accent focus:ring-2 focus:ring-accent/20"
              />
              <button
                type="submit"
                disabled={!newViewName.trim()}
                className="rounded-lg bg-accent px-3 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-40 transition-colors"
              >
                Save Preset
              </button>
              <button
                type="button"
                onClick={() => setSavingViewOpen(false)}
                className="rounded-lg border border-line bg-surface px-2.5 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
              >
                Cancel
              </button>
            </form>
          )}

          {/* Saved Filter View Pills */}
          <div className="pt-2 border-t border-line flex items-center gap-1.5 flex-wrap">
            <span className="text-[11px] font-medium text-ink-muted mr-1">Views:</span>
            {allFilterViews.map((view) => {
              const active = isViewActive(view);
              return (
                <div
                  key={view.id}
                  className={`inline-flex items-center rounded-full border text-xs transition-colors ${
                    active
                      ? 'border-accent-border bg-accent-soft text-accent-text font-medium'
                      : 'border-line bg-surface-chrome/70 text-ink-secondary hover:text-ink hover:border-line-strong'
                  }`}
                >
                  <button
                    type="button"
                    onClick={() => applyFilterView(view)}
                    className="inline-flex items-center gap-1.5 px-2.5 py-1 text-[11px]"
                  >
                    {view.builtIn ? (
                      <Sparkles className="h-3 w-3 text-accent shrink-0" />
                    ) : (
                      <Bookmark className="h-3 w-3 shrink-0" />
                    )}
                    <span>{view.name}</span>
                  </button>
                  {!view.builtIn && (
                    <button
                      type="button"
                      onClick={() => handleDeleteSavedView(view.id)}
                      aria-label={`Delete view ${view.name}`}
                      title={`Delete ${view.name}`}
                      className="pr-2 pl-0.5 py-1 text-ink-muted hover:text-rose-600 dark:hover:text-rose-400"
                    >
                      <X className="h-3 w-3" />
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        </section>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-3 text-xs text-rose-700 dark:text-rose-300 flex items-center gap-2">
            <AlertCircle className="h-3.5 w-3.5 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {bulkError && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-4 py-3 text-xs text-rose-700 dark:text-rose-300 flex items-center justify-between gap-2">
            <span className="flex items-center gap-2">
              <AlertCircle className="h-3.5 w-3.5 shrink-0" />
              {bulkError}
            </span>
            <button
              type="button"
              onClick={() => setBulkError(null)}
              className="text-rose-500 hover:text-rose-800 dark:hover:text-rose-200"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        )}

        {/* Task Table or Kanban Board */}
        {viewMode === 'board' ? (
          <section className="rounded-xl border border-line bg-surface p-3 sm:p-4 shadow-card">
            {loading && !pagedData ? (
              <div className="py-10 text-center text-xs text-ink-secondary">Loading board...</div>
            ) : (
              <KanbanBoard
                tasks={tasks}
                showProjectKey
                onSelectTask={(id) => setActiveTaskId(id)}
                onMoveTask={handleMoveBoardTask}
                transitionError={boardError}
                onDismissError={() => setBoardError(null)}
                movingTaskId={movingTaskId}
              />
            )}
          </section>
        ) : (
          <section className="rounded-xl border border-line bg-surface shadow-card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="bg-surface-chrome/70 border-b border-line text-[11px] font-semibold uppercase tracking-wider text-ink-secondary">
                  <th className="w-10 px-3 py-2.5">
                    <input
                      type="checkbox"
                      aria-label="Select all tasks on this page"
                      checked={allOnPageSelected}
                      onChange={toggleSelectAllOnPage}
                      disabled={tasks.length === 0}
                      className="rounded border-line-strong text-accent focus:ring-accent/30"
                    />
                  </th>
                  <th className="px-3 py-2.5">Key</th>
                  <th className="px-3 py-2.5">Project</th>
                  <th className="px-3 py-2.5">Title</th>
                  <th className="px-3 py-2.5">Status</th>
                  <th className="px-3 py-2.5">Priority</th>
                  <th className="px-3 py-2.5">Due Date</th>
                  <th className="px-3 py-2.5 text-right">Assignees</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-line text-xs">
                {loading && !pagedData ? (
                  <tr>
                    <td colSpan={8} className="px-4 py-10 text-center text-ink-secondary">
                      Searching tasks...
                    </td>
                  </tr>
                ) : tasks.length === 0 ? (
                  <tr>
                    <td colSpan={8} className="px-4 py-12 text-center">
                      <Inbox className="h-7 w-7 text-ink-muted mx-auto mb-2" />
                      <p className="text-sm font-medium text-ink">No tasks match your filters</p>
                      <p className="text-xs text-ink-secondary mt-1">
                        Try clearing one or more filters or create a new task.
                      </p>
                    </td>
                  </tr>
                ) : (
                  tasks.map((task) => {
                    const isSelected = selectedIds.has(task.id);
                    const unfinishedBlockers = task.blockers.filter((b) => b.status !== 'DONE');
                    return (
                      <tr
                        key={task.id}
                        onClick={() => setActiveTaskId(task.id)}
                        className={`cursor-pointer transition-colors ${
                          isSelected ? 'bg-accent-soft' : 'hover:bg-surface-hover'
                        }`}
                      >
                        <td className="px-3 py-2.5" onClick={(e) => e.stopPropagation()}>
                          <input
                            type="checkbox"
                            aria-label={`Select ${task.taskKey}`}
                            checked={isSelected}
                            onChange={() => toggleRowSelection(task.id)}
                            className="rounded border-line-strong text-accent focus:ring-accent/30"
                          />
                        </td>
                        <td className="px-3 py-2.5 font-mono font-semibold text-ink whitespace-nowrap">
                          {task.taskKey}
                        </td>
                        <td className="px-3 py-2.5 whitespace-nowrap">
                          <span className="inline-flex items-center px-1.5 py-0.5 rounded-md border border-line bg-surface-subtle font-mono text-[11px] text-ink-secondary">
                            {task.projectKey}
                          </span>
                        </td>
                        <td className="px-3 py-2.5 min-w-[240px]">
                          <div className="font-medium text-ink">{task.title}</div>
                          {unfinishedBlockers.length > 0 && (
                            <div className="mt-0.5 inline-flex items-center gap-1 font-mono text-[11px] text-rose-700 dark:text-rose-300">
                              <Link2 className="h-3 w-3" />
                              Blocked by {unfinishedBlockers.map((b) => b.taskKey).join(', ')}
                            </div>
                          )}
                        </td>
                        <td className="px-3 py-2.5 whitespace-nowrap">
                          <StatusBadge status={task.status} />
                        </td>
                        <td className="px-3 py-2.5 whitespace-nowrap">
                          <PriorityBadge priority={task.priority} />
                        </td>
                        <td className="px-3 py-2.5 font-mono whitespace-nowrap">
                          {task.dueDate ? (
                            <span
                              className={
                                task.overdue
                                  ? 'text-rose-700 dark:text-rose-400 font-semibold'
                                  : 'text-ink-secondary'
                              }
                            >
                              {task.dueDate}
                            </span>
                          ) : (
                            <span className="text-ink-muted">—</span>
                          )}
                        </td>
                        <td className="px-3 py-2.5 text-right whitespace-nowrap">
                          {task.assignees.length === 0 ? (
                            <span className="text-ink-muted">Unassigned</span>
                          ) : (
                            <div className="inline-flex items-center -space-x-1 justify-end">
                              {task.assignees.map((assignee) => (
                                <UserAvatar key={assignee.id} user={assignee} size="xs" />
                              ))}
                            </div>
                          )}
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>

          {/* Pagination Footer */}
          <div className="px-4 py-2.5 bg-surface-chrome/60 border-t border-line flex items-center justify-between gap-3 flex-wrap text-xs">
            <span className="font-mono text-ink-secondary">
              {totalElements === 0
                ? 'Showing 0 of 0 matches'
                : `Showing ${rangeStart}–${rangeEnd} of ${totalElements} matches`}
            </span>

            <div className="flex items-center gap-2">
              <span className="font-mono text-[11px] text-ink-muted">
                Page {page + 1} of {Math.max(totalPages, 1)}
              </span>
              <button
                type="button"
                disabled={page <= 0 || loading}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="inline-flex items-center gap-1 rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink hover:bg-surface-hover disabled:opacity-40 transition-colors"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                Prev
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages || loading}
                onClick={() => setPage((p) => p + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-line bg-surface px-2.5 py-1 text-xs font-medium text-ink hover:bg-surface-hover disabled:opacity-40 transition-colors"
              >
                Next
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
          </section>
        )}
      </div>

      {/* Floating Bulk Action Bar */}
      {selectedIds.size > 0 && (
        <div className="fixed bottom-4 left-1/2 -translate-x-1/2 lg:left-[calc(50%+7.5rem)] z-30 w-[calc(100%-1.5rem)] max-w-3xl">
          <div className="rounded-xl border border-stone-700 dark:border-line-strong bg-stone-900 dark:bg-[#262320] text-stone-100 px-4 py-2.5 flex items-center justify-between gap-3 flex-wrap shadow-elevated">
            <div className="flex items-center gap-2.5">
              <span className="inline-flex items-center justify-center rounded-md bg-amber-500/20 text-amber-300 border border-amber-500/30 px-2 py-0.5 font-mono text-xs font-semibold">
                {selectedIds.size} selected
              </span>
              <button
                type="button"
                onClick={() => setSelectedIds(new Set())}
                className="text-xs text-stone-300 hover:text-white underline"
              >
                Clear
              </button>
            </div>

            <div className="flex items-center gap-2 flex-wrap">
              <select
                aria-label="Bulk action"
                value={isManager ? bulkAction : 'CHANGE_STATUS'}
                onChange={(e) => setBulkAction(e.target.value as BulkTaskAction)}
                className="rounded-lg border border-stone-700 bg-stone-800 px-2.5 py-1.5 text-xs text-white focus:outline-none focus:border-amber-500"
              >
                <option value="CHANGE_STATUS">Change Status</option>
                {isManager && <option value="ASSIGN_USER">Assign User</option>}
                {isManager && <option value="UNASSIGN_USER">Unassign User</option>}
                {isManager && <option value="SET_DUE_DATE">Set Due Date</option>}
              </select>

              {bulkAction === 'CHANGE_STATUS' && (
                <select
                  aria-label="Target status"
                  value={bulkStatus}
                  onChange={(e) => setBulkStatus(e.target.value as TaskStatus)}
                  className="rounded-lg border border-stone-700 bg-stone-800 px-2.5 py-1.5 text-xs text-white focus:outline-none focus:border-amber-500"
                >
                  {ALL_TASK_STATUSES.map((s) => (
                    <option key={s} value={s}>
                      {getStatusLabel(s)}
                    </option>
                  ))}
                </select>
              )}

              {(bulkAction === 'ASSIGN_USER' || bulkAction === 'UNASSIGN_USER') && (
                <select
                  aria-label="Target user"
                  value={bulkUserId}
                  onChange={(e) => setBulkUserId(e.target.value)}
                  className="rounded-lg border border-stone-700 bg-stone-800 px-2.5 py-1.5 text-xs text-white focus:outline-none focus:border-amber-500"
                >
                  <option value="">Select user...</option>
                  {users.map((u) => (
                    <option key={u.id} value={u.id}>
                      {u.fullName}
                    </option>
                  ))}
                </select>
              )}

              {bulkAction === 'SET_DUE_DATE' && (
                <div className="flex items-center gap-2">
                  <input
                    type="date"
                    aria-label="Bulk due date"
                    disabled={bulkClearDueDate}
                    value={bulkDueDate}
                    onChange={(e) => setBulkDueDate(e.target.value)}
                    className="rounded-lg border border-stone-700 bg-stone-800 px-2.5 py-1.5 font-mono text-xs text-white focus:outline-none focus:border-amber-500 disabled:opacity-40"
                  />
                  <label className="inline-flex items-center gap-1.5 text-xs text-stone-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={bulkClearDueDate}
                      onChange={(e) => setBulkClearDueDate(e.target.checked)}
                      className="rounded border-stone-600 bg-stone-800 text-amber-500 focus:ring-0"
                    />
                    Clear
                  </label>
                </div>
              )}

              <button
                type="button"
                disabled={!canApplyBulk}
                onClick={() => void handleExecuteBulk()}
                className="rounded-lg bg-accent px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-accent-hover disabled:opacity-40 transition-colors"
              >
                {bulkSubmitting ? 'Applying...' : 'Apply'}
              </button>
            </div>
          </div>
        </div>
      )}

      <Modal
        open={createTaskOpen}
        onClose={() => setCreateTaskOpen(false)}
        title="Create Task"
        subtitle="Starts in BACKLOG. Assignees are populated from the selected project's live members."
      >
        <form onSubmit={handleCreateTask} className="space-y-4">
          {createTaskError && (
            <div className="rounded-lg border border-rose-200 bg-rose-50 dark:border-rose-800/60 dark:bg-rose-950/50 px-3 py-2 text-xs text-rose-700 dark:text-rose-300 flex items-start gap-2">
              <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
              <span>{createTaskError}</span>
            </div>
          )}

          <div>
            <label htmlFor="alltasks-create-project" className="block text-xs font-medium text-ink-secondary mb-1.5">
              Project
            </label>
            <select
              id="alltasks-create-project"
              required
              value={createProjectId}
              onChange={(e) => setCreateProjectId(e.target.value)}
              className={`${modalInputClass} text-xs`}
            >
              {projects.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.projectKey} · {p.name}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="alltasks-create-title" className="block text-xs font-medium text-ink-secondary mb-1.5">
              Title
            </label>
            <input
              id="alltasks-create-title"
              type="text"
              required
              maxLength={255}
              value={createTitle}
              onChange={(e) => setCreateTitle(e.target.value)}
              placeholder="Implement reconciliation webhook retry"
              className={`${modalInputClass} text-sm`}
            />
          </div>

          <div>
            <label htmlFor="alltasks-create-desc" className="block text-xs font-medium text-ink-secondary mb-1.5">
              Description
            </label>
            <textarea
              id="alltasks-create-desc"
              rows={3}
              value={createDescription}
              onChange={(e) => setCreateDescription(e.target.value)}
              placeholder="Acceptance criteria and technical notes..."
              className={`${modalInputClass} py-2 text-xs`}
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="alltasks-create-priority" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Priority
              </label>
              <select
                id="alltasks-create-priority"
                value={createPriority}
                onChange={(e) => setCreatePriority(e.target.value as TaskPriority)}
                className={`${modalInputClass} text-xs`}
              >
                {ALL_TASK_PRIORITIES.map((p) => (
                  <option key={p} value={p}>
                    {p}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="alltasks-create-due" className="block text-xs font-medium text-ink-secondary mb-1.5">
                Due Date
              </label>
              <input
                id="alltasks-create-due"
                type="date"
                value={createDueDate}
                onChange={(e) => setCreateDueDate(e.target.value)}
                className={`${modalInputClass} font-mono text-xs`}
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <span className="text-xs font-medium text-ink-secondary">
                Assignees (Project Members Only)
              </span>
              <span className="font-mono text-[11px] text-ink-muted">
                {createAssigneeIds.length} selected
              </span>
            </div>
            <div className="max-h-36 overflow-y-auto rounded-lg border border-line divide-y divide-line">
              {loadingCreateProject ? (
                <div className="px-3 py-2.5 text-xs text-ink-secondary">Loading project members...</div>
              ) : !createProjectDetail || createProjectDetail.members.length === 0 ? (
                <div className="px-3 py-2.5 text-xs text-ink-secondary">
                  No project members available in this project.
                </div>
              ) : (
                createProjectDetail.members.map((member) => {
                  const checked = createAssigneeIds.includes(member.userId);
                  return (
                    <label
                      key={member.userId}
                      className="flex items-center justify-between gap-2 px-3 py-2 text-xs hover:bg-surface-hover cursor-pointer transition-colors"
                    >
                      <div className="flex items-center gap-2 min-w-0">
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() => toggleCreateAssignee(member.userId)}
                          className="rounded border-line-strong text-accent focus:ring-accent/30"
                        />
                        <UserAvatar user={member} size="xs" />
                        <span className="font-medium text-ink truncate">{member.fullName}</span>
                      </div>
                      <span className="font-mono text-[10px] text-ink-muted">{member.role}</span>
                    </label>
                  );
                })
              )}
            </div>
          </div>

          <div className="pt-3 border-t border-line flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setCreateTaskOpen(false)}
              className="rounded-lg border border-line bg-surface px-3 py-1.5 text-xs font-medium text-ink-secondary hover:text-ink hover:bg-surface-hover transition-colors"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={creatingTask || !createProjectId}
              className="rounded-lg bg-accent px-3.5 py-1.5 text-xs font-medium text-white hover:bg-accent-hover disabled:opacity-50 transition-colors"
            >
              {creatingTask ? 'Creating...' : 'Create Task'}
            </button>
          </div>
        </form>
      </Modal>

      <BulkReportModal
        open={reportModalOpen}
        onClose={() => setReportModalOpen(false)}
        report={bulkReport}
        action={bulkReportAction}
      />

      <TaskDetailDrawer
        taskId={activeTaskId}
        open={Boolean(activeTaskId)}
        onClose={() => setActiveTaskId(null)}
        onSelectTask={(nextId) => setActiveTaskId(nextId)}
        onTaskUpdated={() => void fetchTasks()}
        onTaskDeleted={() => {
          setSelectedIds((prev) => {
            if (!activeTaskId || !prev.has(activeTaskId)) return prev;
            const next = new Set(prev);
            next.delete(activeTaskId);
            return next;
          });
          void fetchTasks();
        }}
      />
    </AppShell>
  );
}
