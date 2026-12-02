# Schema

## Table-by-Table Breakdown

PulseGrid uses PostgreSQL with Hibernate/JPA (`ddl-auto: update`) across **10 relational tables** mapped under `com.pulsegrid.domain.entity`.

### 1. `users`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `email` | `VARCHAR(255)` | No | `UNIQUE`, `idx_users_email`; trimmed and lowercased in `@PrePersist` / `@PreUpdate` |
| `password_hash` | `VARCHAR(255)` | No | BCrypt hash (`@JsonIgnore` on entity and `UserPrincipal`; never projected to DTOs) |
| `full_name` | `VARCHAR(120)` | No | |
| `role` | `VARCHAR(20)` | No | Enum string (`MANAGER`, `MEMBER`) |
| `avatar_color` | `VARCHAR(7)` | No | Hex color string (e.g. `#4F46E5`) |
| `created_at` | `TIMESTAMPTZ` | No | `updatable = false` |

### 2. `projects`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `project_key` | `VARCHAR(10)` | No | `UNIQUE`, `idx_projects_key`; trimmed and uppercased in `@PrePersist` / `@PreUpdate` |
| `name` | `VARCHAR(160)` | No | |
| `description` | `TEXT` | Yes | |
| `owner_id` | `UUID` | No | `FOREIGN KEY -> users(id)` |
| `archived` | `BOOLEAN` | No | Default `false`, `idx_projects_archived` |
| `task_sequence` | `INTEGER` | No | Default `0`; monotonic per-project task counter |
| `created_at` | `TIMESTAMPTZ` | No | `updatable = false` |
| `updated_at` | `TIMESTAMPTZ` | No | Updated on mutation |

### 3. `project_members`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `project_id` | `UUID` | No | Composite `PRIMARY KEY (project_id, user_id)`, `FK -> projects(id)` |
| `user_id` | `UUID` | No | Composite `PRIMARY KEY (project_id, user_id)`, `FK -> users(id)` |
| `joined_at` | `TIMESTAMPTZ` | No | `updatable = false` |

### 4. `tasks`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `task_key` | `VARCHAR(24)` | No | `UNIQUE` (e.g. `FIN-CORE-12`) |
| `project_id` | `UUID` | No | `FOREIGN KEY -> projects(id)`, `idx_tasks_project_status (project_id, status)` |
| `title` | `VARCHAR(255)` | No | |
| `description` | `TEXT` | Yes | |
| `status` | `VARCHAR(20)` | No | Enum string (`BACKLOG`, `IN_PROGRESS`, `IN_REVIEW`, `BLOCKED`, `DONE`) |
| `previous_status_before_block` | `VARCHAR(20)` | Yes | Nullable `TaskStatus` captured when entering `BLOCKED` |
| `priority` | `VARCHAR(16)` | No | Enum string (`LOW`, `MEDIUM`, `HIGH`, `URGENT`) |
| `due_date` | `DATE` | Yes | `idx_tasks_due_date` |
| `created_at` | `TIMESTAMPTZ` | No | `updatable = false` |
| `updated_at` | `TIMESTAMPTZ` | No | `idx_tasks_updated_at` |
| `completed_at` | `TIMESTAMPTZ` | Yes | Set when entering `DONE`; cleared on reopen |

### 5. `task_assignees`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `task_id` | `UUID` | No | Composite `PRIMARY KEY (task_id, user_id)`, `FK -> tasks(id)` |
| `user_id` | `UUID` | No | Composite `PRIMARY KEY (task_id, user_id)`, `FK -> users(id)` |
| `assigned_at` | `TIMESTAMPTZ` | No | `updatable = false` |

### 6. `task_dependencies`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `task_id` | `UUID` | No | Composite `PRIMARY KEY (task_id, blocking_task_id)`, `FK -> tasks(id)` (blocked task) |
| `blocking_task_id` | `UUID` | No | Composite `PRIMARY KEY (task_id, blocking_task_id)`, `FK -> tasks(id)` (prerequisite task) |

### 7. `task_activity_logs`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `task_id` | `UUID` | No | `FOREIGN KEY -> tasks(id)`, `idx_task_activity_task_created (task_id, created_at)` |
| `actor_id` | `UUID` | No | `FOREIGN KEY -> users(id)` |
| `event_type` | `VARCHAR(32)` | No | `CREATED`, `STATUS_CHANGED`, `FIELD_CHANGED`, `ASSIGNED`, `UNASSIGNED`, `BLOCKER_ADDED`, `BLOCKER_REMOVED`, `COMMENT` |
| `field_name` | `VARCHAR(64)` | Yes | Populated on `FIELD_CHANGED`, `STATUS_CHANGED`, `ASSIGNED`, `UNASSIGNED`, `BLOCKER_ADDED`, `BLOCKER_REMOVED`, or `"time_entry"` |
| `old_value` | `TEXT` | Yes | Previous serialized value |
| `new_value` | `TEXT` | Yes | Updated serialized value |
| `comment_text` | `TEXT` | Yes | Populated on `COMMENT` (including `"{userName} logged {hours}h"` time-entry audit entries) |
| `created_at` | `TIMESTAMPTZ` | No | `updatable = false` |

### 8. `alert_dismissals`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `task_id` | `UUID` | No | `FOREIGN KEY -> tasks(id)` |
| `user_id` | `UUID` | No | `FOREIGN KEY -> users(id)` |
| `dismissed_for_due_date` | `DATE` | No | Due date snapshot observed when dismissed |
| `dismissed_at` | `TIMESTAMPTZ` | No | Timestamp of dismissal |
| — | — | — | `UNIQUE (task_id, user_id)` (`uk_alert_dismissal_task_user`) |

### 9. `task_comment_mentions`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `comment_id` | `UUID` | No | `FOREIGN KEY -> task_activity_logs(id)` (`updatable = false`) |
| `task_id` | `UUID` | No | `FOREIGN KEY -> tasks(id)`, `idx_comment_mentions_task` |
| `mentioned_user_id` | `UUID` | No | `FOREIGN KEY -> users(id)`, `idx_comment_mentions_user_dismissed (mentioned_user_id, dismissed)` |
| `dismissed` | `BOOLEAN` | No | Default `false` |
| `created_at` | `TIMESTAMPTZ` | No | `updatable = false` |
| — | — | — | `UNIQUE (comment_id, mentioned_user_id)` (`uk_comment_mention_user`) |

### 10. `task_time_entries`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `task_id` | `UUID` | No | `FOREIGN KEY -> tasks(id)`, `idx_task_time_entries_task_logged (task_id, logged_at)` |
| `user_id` | `UUID` | No | `FOREIGN KEY -> users(id)` (`updatable = false`) |
| `hours` | `NUMERIC(5,2)` | No | Validated `> 0` and `<= 24` |
| `note` | `TEXT` | Yes | Optional work description |
| `logged_at` | `TIMESTAMPTZ` | No | `updatable = false` |

---

## Relationships (1:N vs M:N)

- **One-to-Many (1:N):**
  - `users` (1) → `projects` (N) via `projects.owner_id`
  - `projects` (1) → `tasks` (N) via `tasks.project_id`
  - `tasks` (1) → `task_activity_logs` (N) via `task_activity_logs.task_id`
  - `users` (1) → `task_activity_logs` (N) via `task_activity_logs.actor_id`
  - `tasks` (1) → `alert_dismissals` (N) and `users` (1) → `alert_dismissals` (N)
  - `task_activity_logs` (1) → `task_comment_mentions` (N), `tasks` (1) → `task_comment_mentions` (N), and `users` (1) → `task_comment_mentions` (N)
  - `tasks` (1) → `task_time_entries` (N) and `users` (1) → `task_time_entries` (N)
- **Many-to-Many (M:N) via explicit join entities:**
  - `projects` ↔ `users` through `project_members` (`ProjectMember`) — stores `joined_at` and enables fast `EXISTS` membership checks.
  - `tasks` ↔ `users` through `task_assignees` (`TaskAssignee`) — stores `assigned_at` and enables direct cascading deletes when a member leaves a project.
  - `tasks` ↔ `tasks` (self-referential DAG) through `task_dependencies` (`TaskDependency`) — models `(task_id, blocking_task_id)`.

---

## Database vs Application-Level Constraints

- **Enforced in the database:**
  - Foreign keys (`owner_id`, `project_id`, `task_id`, `user_id`, `blocking_task_id`, `actor_id`, `comment_id`, `mentioned_user_id`).
  - Uniqueness invariants: `users.email`, `projects.project_key`, `tasks.task_key`, composite PKs on join tables, `uk_alert_dismissal_task_user (task_id, user_id)`, and `uk_comment_mention_user (comment_id, mentioned_user_id)`.
  - `NOT NULL` invariants on identity, status, priority, hours, and timestamps.
  - Indexes: `idx_users_email`, `idx_projects_key`, `idx_projects_archived`, `idx_tasks_project_status`, `idx_tasks_due_date`, `idx_tasks_updated_at`, `idx_task_activity_task_created`, `idx_comment_mentions_user_dismissed`, `idx_comment_mentions_task`, `idx_task_time_entries_task_logged`.
- **Enforced in application code (`@Service` / `TaskStateMachine` / `@PreAuthorize`):**
  - **RBAC & project visibility:** `ProjectGuard` and `@PreAuthorize("hasRole('MANAGER')")` restrict manager-only operations and isolate member access to assigned projects (including time-entry endpoints and mention dismissal ownership).
  - **Task lifecycle & blocker rules:** `TaskStateMachine` enforces legal status transitions, `previousStatusBeforeBlock` restoration, and multi-row blocker completion verification before `DONE`.
  - **Cross-table invariants:** `TaskService` and `BulkTaskItemProcessor` ensure assignees belong to `project_members`; `ProjectService.removeMember` and `UserService.updateUser` (`PUT /api/users/{userId}`) cascade task unassignments and write `UNASSIGNED` logs whenever a member leaves a project; `UserService.deleteUser` transfers owned projects, cleans up memberships/assignments/mentions/time entries/dismissals, and re-attributes `task_activity_logs.actor_id` to the acting manager; `TaskDependencyService` prevents self-blocking, cross-project dependencies, and cycles via DFS; `CommentMentionParser` matches `@Full Name` / `@FirstName` / `@email` exclusively against active members of the task's project and excludes the author.
  - **Append-only audit log:** `TaskActivityLog` is `@Immutable` with `updatable = false` columns, and `TaskActivityLogRepository` extends `Repository<TaskActivityLog, UUID>` exposing only `save(...)` and `findByTaskIdOrderByCreatedAtAsc(...)` (verified by `TaskActivityLogRepositoryTest`).

---

## Deliberate Denormalizations

1. **`projects.task_sequence` + `tasks.task_key`:** Storing a monotonic counter on `projects` (incremented under a pessimistic write lock in `ProjectRepository.findByIdForUpdate`) alongside the rendered `task_key` (`FIN-CORE-12`) avoids fragile `COUNT(*) + 1` queries, prevents key collisions after deletions or concurrent inserts, and allows direct key lookup/display.
2. **`tasks.previous_status_before_block`:** Persisting the pre-block `TaskStatus` directly on `tasks` instead of scanning `task_activity_logs` makes `TaskStateMachine.getAllowedTransitions` and `transition` pure, deterministic `O(1)` operations with zero extra queries during paginated search hydration.
3. **`alert_dismissals.dismissed_for_due_date`:** Pairing `UNIQUE (task_id, user_id)` with the due-date snapshot enables automatic alert resurfacing whenever `tasks.due_date != alert_dismissals.dismissed_for_due_date`, without background jobs or cross-service cache invalidation.

---

## What Would Break First at 100x Data?

1. **Offset pagination + `ILIKE` text search on `tasks`:** At 100x volume (millions of tasks), `LOWER(title) LIKE '%term%'` and `LOWER(description) LIKE '%term%'` cause sequential scans and deep `OFFSET` queries degrade linearly. *Mitigation:* PostgreSQL `pg_trgm` GIN indexes or `tsvector` full-text search + keyset/cursor pagination.
2. **Pessimistic lock contention on `projects.task_sequence`:** Serializing task creation per project via `SELECT ... FOR UPDATE` on `projects` becomes a bottleneck under bursty concurrent inserts in a single project. *Mitigation:* Per-project PostgreSQL `SEQUENCE` objects or batched ID allocation.
3. **Unbounded `task_activity_logs` & `task_time_entries` growth:** Long-lived tasks accumulate thousands of rows, slowing `findByTaskIdOrderByCreatedAtAsc` and `SUM(hours)` aggregations. *Mitigation:* Paginate `/timeline` and `/time-entries`, range-partition `task_activity_logs` by `created_at`, or maintain indexed rollup columns when write volume warrants.
4. **Live dashboard & overdue aggregations:** Real-time `GROUP BY` status/assignee counts and 8-week completion queries across millions of `tasks` and `task_assignees` rows will contend on I/O. *Mitigation:* Partial/covering indexes (`WHERE completed_at IS NOT NULL`, `(due_date, status)`), materialized views, or short-TTL caching.
