# Schema

## Table-by-Table Breakdown

PulseGrid uses PostgreSQL with Hibernate/JPA (`ddl-auto: update` during local development) across 8 relational tables.

### 1. `users`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `email` | `VARCHAR(255)` | No | `UNIQUE`, `idx_users_email`; normalized to lowercase/trimmed on persist/update |
| `password_hash` | `VARCHAR(255)` | No | BCrypt hash |
| `full_name` | `VARCHAR(120)` | No | |
| `role` | `VARCHAR(20)` | No | Enum string (`MANAGER`, `MEMBER`) |
| `avatar_color` | `VARCHAR(7)` | No | Hex color string (e.g. `#4F46E5`) |
| `created_at` | `TIMESTAMPTZ` | No | Immutable creation timestamp |

### 2. `projects`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `project_key` | `VARCHAR(10)` | No | `UNIQUE`, `idx_projects_key`; normalized uppercase (2–10 chars, e.g. `FIN-CORE`) |
| `name` | `VARCHAR(160)` | No | |
| `description` | `TEXT` | Yes | |
| `owner_id` | `UUID` | No | `FOREIGN KEY -> users(id)` |
| `archived` | `BOOLEAN` | No | Default `false`, `idx_projects_archived` |
| `task_sequence` | `INTEGER` | No | Default `0`; monotonic per-project task counter |
| `created_at` | `TIMESTAMPTZ` | No | Immutable |
| `updated_at` | `TIMESTAMPTZ` | No | Updated on mutation |

### 3. `project_members`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `project_id` | `UUID` | No | Composite `PRIMARY KEY (project_id, user_id)`, `FK -> projects(id)` |
| `user_id` | `UUID` | No | Composite `PRIMARY KEY (project_id, user_id)`, `FK -> users(id)` |
| `joined_at` | `TIMESTAMPTZ` | No | Immutable |

### 4. `tasks`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `task_key` | `VARCHAR(24)` | No | `UNIQUE` (e.g. `FIN-CORE-12`) |
| `project_id` | `UUID` | No | `FOREIGN KEY -> projects(id)`, `idx_tasks_project_status (project_id, status)` |
| `title` | `VARCHAR(255)` | No | |
| `description` | `TEXT` | Yes | |
| `status` | `VARCHAR(20)` | No | Enum string (`BACKLOG`, `IN_PROGRESS`, `IN_REVIEW`, `BLOCKED`, `DONE`) |
| `previous_status_before_block` | `VARCHAR(20)` | Yes | Nullable `TaskStatus` saved when transitioning to `BLOCKED` |
| `priority` | `VARCHAR(16)` | No | Enum string (`LOW`, `MEDIUM`, `HIGH`, `URGENT`) |
| `due_date` | `DATE` | Yes | `idx_tasks_due_date` |
| `created_at` | `TIMESTAMPTZ` | No | Immutable |
| `updated_at` | `TIMESTAMPTZ` | No | `idx_tasks_updated_at` |
| `completed_at` | `TIMESTAMPTZ` | Yes | Set when entering `DONE`; cleared on reopen |

### 5. `task_assignees`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `task_id` | `UUID` | No | Composite `PRIMARY KEY (task_id, user_id)`, `FK -> tasks(id)` |
| `user_id` | `UUID` | No | Composite `PRIMARY KEY (task_id, user_id)`, `FK -> users(id)` |
| `assigned_at` | `TIMESTAMPTZ` | No | Immutable |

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
| `field_name` | `VARCHAR(64)` | Yes | Populated on `FIELD_CHANGED` / `STATUS_CHANGED` |
| `old_value` | `TEXT` | Yes | Previous serialized value |
| `new_value` | `TEXT` | Yes | Updated serialized value |
| `comment_text` | `TEXT` | Yes | Populated on `COMMENT` |
| `created_at` | `TIMESTAMPTZ` | No | Immutable |

### 8. `alert_dismissals`
| Column | Type | Nullable | Constraints / Indexes |
|---|---|---|---|
| `id` | `UUID` | No | `PRIMARY KEY` |
| `task_id` | `UUID` | No | `FOREIGN KEY -> tasks(id)` |
| `user_id` | `UUID` | No | `FOREIGN KEY -> users(id)` |
| `dismissed_for_due_date` | `DATE` | No | Due date snapshot when the alert was dismissed |
| `dismissed_at` | `TIMESTAMPTZ` | No | Timestamp of dismissal |
| — | — | — | `UNIQUE (task_id, user_id)` (`uk_alert_dismissal_task_user`) |

---

## Relationships (1:N vs M:N)

- **One-to-Many (1:N):**
  - `users` (1) → `projects` (N) via `projects.owner_id`
  - `projects` (1) → `tasks` (N) via `tasks.project_id`
  - `tasks` (1) → `task_activity_logs` (N) via `task_activity_logs.task_id`
  - `users` (1) → `task_activity_logs` (N) via `task_activity_logs.actor_id`
  - `tasks` (1) → `alert_dismissals` (N) and `users` (1) → `alert_dismissals` (N)
- **Many-to-Many (M:N) via explicit join entities:**
  - `projects` ↔ `users` through `project_members` (`ProjectMember`) — allows storing `joined_at` and querying membership directly (`existsByIdProjectIdAndIdUserId`).
  - `tasks` ↔ `users` through `task_assignees` (`TaskAssignee`) — allows storing `assigned_at` and cascading unassignment when a member is removed from a project.
  - `tasks` ↔ `tasks` (self-referential M:N DAG) through `task_dependencies` (`TaskDependency`) — models `(task_id, blocking_task_id)`.

---

## Database vs Application-Level Constraints

- **Enforced in the database:**
  - Referential integrity via foreign keys (`owner_id`, `project_id`, `task_id`, `user_id`, `blocking_task_id`, `actor_id`).
  - Uniqueness guarantees that must hold under concurrency: `users.email`, `projects.project_key`, `tasks.task_key`, composite PKs on join tables, and `uk_alert_dismissal_task_user (task_id, user_id)`.
  - `NOT NULL` invariants on core identity, status, priority, and timestamp columns.
  - Performance indexes on `(project_id, status)`, `due_date`, `updated_at`, and `(task_id, created_at)`.
- **Enforced in application code (`@Service` / `@PreAuthorize`):**
  - **RBAC and project membership visibility:** `ProjectGuard` and `@PreAuthorize("hasRole('MANAGER')")` verify whether the caller is a `MANAGER` or member of the owning project.
  - **Task lifecycle state machine:** Valid transitions (`BACKLOG -> IN_PROGRESS -> IN_REVIEW -> DONE`, blocking from `IN_PROGRESS`/`IN_REVIEW`, reopening from `DONE`, rejecting `DONE` when any `blockingTask` is unfinished) live in the domain service layer because SQL `CHECK` constraints cannot inspect multi-row blocker status cleanly.
  - **Cross-table business invariants:** Ensuring assignees belong to `project_members`, ensuring `task_dependencies` link tasks within the same project without self-blocking or cycles, and removing project task assignments when removing a project member.
  - **Append-only audit log:** `TaskActivityLog` is annotated `@Immutable` with `updatable = false` columns, and `TaskActivityLogRepository` extends Spring Data `Repository<TaskActivityLog, UUID>` exposing only `save` and `findByTaskIdOrderByCreatedAtAsc` (no update or delete methods exist on the repository contract).

---

## Deliberate Denormalizations

1. **`projects.task_sequence` + `tasks.task_key`:** Rather than computing `COUNT(*) + 1` over `tasks` on every insert (which breaks under deletes or concurrent inserts), `projects.task_sequence` stores the monotonic per-project counter and `tasks.task_key` stores the rendered `FIN-CORE-12` identifier directly for `O(1)` lookup and sorting.
2. **`tasks.previous_status_before_block`:** Instead of scanning `task_activity_logs` in reverse to reconstruct whether a `BLOCKED` task came from `IN_PROGRESS` or `IN_REVIEW`, the prior status is stored directly on the `tasks` row so unblocking is deterministic and `O(1)`.
3. **`alert_dismissals.dismissed_for_due_date`:** Storing the due date observed at dismissal alongside `UNIQUE (task_id, user_id)` enables automatic alert resurfacing whenever `tasks.due_date != alert_dismissals.dismissed_for_due_date` without needing background jobs to purge rows on due-date edits.

---

## What Would Break First at 100x Data?

1. **Offset pagination + `ILIKE` text search on `tasks`:** At 100x task volume (millions of rows), `LOWER(title) LIKE '%term%'` and `LOWER(description) LIKE '%term%'` will trigger sequential scans and deep `OFFSET` queries will degrade linearly. Fix: PostgreSQL GIN trigram indexes (`pg_trgm`) or `tsvector` full-text search indexes, plus keyset/cursor pagination.
2. **Task creation lock contention on `projects.task_sequence`:** Updating a single `projects` row to increment `task_sequence` serializes concurrent task creation within the same high-volume project. Fix: per-project PostgreSQL sequences or optimistic/short-lived pessimistic row locks (`SELECT ... FOR UPDATE`) scoped strictly to the allocation step.
3. **Unbounded `task_activity_logs` growth:** Every field mutation and comment appends a row forever, making `findByTaskIdOrderByCreatedAtAsc` heavy for long-lived tasks and bloating table/index size. Fix: paginate the timeline endpoint and partition `task_activity_logs` by `created_at` range.
4. **Overdue & dashboard aggregations:** Real-time `GROUP BY` workload and 8-week completion queries across millions of `tasks` and `task_assignees` rows will pressure CPU/I/O. Fix: composite covering indexes (`(completed_at)` / `(due_date, status)`), pre-aggregated materialized views, or short-TTL caching.
