export type Role = 'MANAGER' | 'MEMBER';

export type TaskStatus = 'BACKLOG' | 'IN_PROGRESS' | 'IN_REVIEW' | 'BLOCKED' | 'DONE';

export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export interface UserSummary {
  id: string;
  email: string;
  fullName: string;
  role: Role;
  avatarColor: string;
}

export interface AuthResponse {
  token: string;
  user: UserSummary;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

export interface OverdueAlert {
  taskId: string;
  taskKey: string;
  projectId: string;
  projectKey: string;
  projectName: string;
  title: string;
  status: TaskStatus;
  priority: TaskPriority;
  dueDate: string;
  daysOverdue: number;
  assignedToCurrentUser: boolean;
  assignees: UserSummary[];
}

export interface MentionAlert {
  mentionId: string;
  commentId: string;
  taskId: string;
  taskKey: string;
  projectId: string;
  projectKey: string;
  projectName: string;
  taskTitle: string;
  mentionedByUserId: string;
  mentionedByName: string;
  commentText: string;
  createdAt: string;
}

export interface DismissMentionResponse {
  mentionId: string;
  taskId: string;
  dismissed: boolean;
}

export interface AlertsResponse {
  myAlerts: OverdueAlert[];
  teamAlerts: OverdueAlert[];
  myAlertCount: number;
  teamAlertCount: number;
  mentions?: MentionAlert[];
  unreadMentionCount?: number;
}

export interface DismissAlertResponse {
  taskId: string;
  taskKey: string;
  dismissedForDueDate: string;
  dismissedAt: string;
}

export interface AssigneeWorkload {
  userId: string;
  fullName: string;
  email: string;
  avatarColor: string;
  openCount: number;
  inProgressCount: number;
  overdueCount: number;
  completedCount: number;
}

export interface WeeklyCompletion {
  weekStart: string;
  weekLabel: string;
  completedCount: number;
}

export interface DashboardResponse {
  openTasks: number;
  overdueTasks: number;
  dueThisWeek: number;
  completedThisWeek: number;
  byStatus: Record<TaskStatus, number>;
  byAssignee: AssigneeWorkload[];
  weeklyCompletions: WeeklyCompletion[];
}

export interface ProjectSummary {
  id: string;
  projectKey: string;
  name: string;
  description: string | null;
  owner: UserSummary;
  archived: boolean;
  taskSequence: number;
  memberCount: number;
  taskCounts: Record<TaskStatus, number>;
  totalTasks: number;
  createdAt: string;
  updatedAt: string;
}

export interface ProjectMember {
  userId: string;
  email: string;
  fullName: string;
  role: Role;
  avatarColor: string;
  joinedAt: string;
}

export interface ProjectDetail {
  id: string;
  projectKey: string;
  name: string;
  description: string | null;
  owner: UserSummary;
  archived: boolean;
  taskSequence: number;
  members: ProjectMember[];
  taskCounts: Record<TaskStatus, number>;
  totalTasks: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateProjectPayload {
  projectKey: string;
  name: string;
  description?: string;
  ownerId?: string;
}

export interface UpdateProjectPayload {
  name: string;
  description?: string;
  ownerId?: string;
}

export interface TaskBlocker {
  id: string;
  taskKey: string;
  title: string;
  status: TaskStatus;
  priority: TaskPriority;
}

export interface TaskItem {
  id: string;
  taskKey: string;
  projectId: string;
  projectKey: string;
  projectName: string;
  title: string;
  description: string | null;
  status: TaskStatus;
  previousStatusBeforeBlock: TaskStatus | null;
  priority: TaskPriority;
  dueDate: string | null;
  overdue: boolean;
  assignees: UserSummary[];
  blockers: TaskBlocker[];
  allowedTransitions: TaskStatus[];
  createdAt: string;
  updatedAt: string;
  completedAt: string | null;
  totalLoggedHours?: number;
}

export interface CreateTaskPayload {
  title: string;
  description?: string;
  priority: TaskPriority;
  dueDate?: string | null;
  assigneeIds?: string[];
}

export interface PagedResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
}

export type TaskSortBy = 'dueDate' | 'priority' | 'updatedAt';
export type SortDir = 'asc' | 'desc';

export interface TaskSearchParams {
  search?: string;
  projectId?: string;
  status?: TaskStatus;
  assigneeId?: string;
  priority?: TaskPriority;
  overdue?: boolean;
  sortBy?: TaskSortBy;
  sortDir?: SortDir;
  page?: number;
  size?: number;
}

export type BulkTaskAction = 'CHANGE_STATUS' | 'ASSIGN_USER' | 'UNASSIGN_USER' | 'SET_DUE_DATE';

export interface BulkTaskRequest {
  taskIds: string[];
  action: BulkTaskAction;
  status?: TaskStatus;
  userId?: string;
  dueDate?: string | null;
}

export interface BulkTaskItemResult {
  taskId: string;
  taskKey: string | null;
  success: boolean;
  reason: string;
}

export interface BulkTaskResponse {
  totalRequested: number;
  succeededCount: number;
  failedCount: number;
  results: BulkTaskItemResult[];
}

export interface UpdateTaskPayload {
  title: string;
  description?: string | null;
  priority: TaskPriority;
  dueDate?: string | null;
  status: TaskStatus;
  assigneeIds?: string[];
}

export type ActivityEventType =
  | 'CREATED'
  | 'STATUS_CHANGED'
  | 'FIELD_CHANGED'
  | 'ASSIGNED'
  | 'UNASSIGNED'
  | 'BLOCKER_ADDED'
  | 'BLOCKER_REMOVED'
  | 'COMMENT';

export interface TaskCommentMention {
  userId: string;
  name: string;
}

export interface TaskActivityLog {
  id: string;
  taskId: string;
  actor: UserSummary;
  actorName?: string;
  eventType: ActivityEventType;
  fieldName: string | null;
  oldValue: string | null;
  newValue: string | null;
  commentText: string | null;
  createdAt: string;
  mentions?: TaskCommentMention[];
}

export interface TaskTimeEntry {
  id: string;
  userId: string;
  userName: string;
  hours: number;
  note: string | null;
  loggedAt: string;
}

export interface TaskTimeEntriesResponse {
  entries: TaskTimeEntry[];
  totalHours: number;
}

export interface CreateTimeEntryPayload {
  hours: number;
  note?: string;
}

export interface CreateTimeEntryResponse {
  entry: TaskTimeEntry;
  totalHours: number;
}

export interface TeamMemberOverview {
  id: string;
  email: string;
  fullName: string;
  role: Role;
  avatarColor: string;
  createdAt: string;
  assignedProjectKeys: string[];
  assignedProjectCount: number;
  activeTaskCount: number;
}

export interface CreateUserPayload {
  name: string;
  email: string;
  password: string;
  role: Role;
  projectIds?: string[];
}

export interface CreateUserResponse {
  id: string;
  name: string;
  email: string;
  role: Role;
  emailSent: boolean;
  message: string;
  assignedProjectKeys?: string[];
}

export interface UpdateUserPayload {
  name: string;
  role: Role;
  projectIds: string[];
}
