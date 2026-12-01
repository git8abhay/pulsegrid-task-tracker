# Decisions

Log the decisions that actually shaped this codebase — the ones where a real alternative existed and
you picked one. At least five entries. For each: what you chose, what you rejected, and why. At least
one entry must be a decision you later reversed — say what changed your mind.

## Decision 1: Due-Date-Bound Alert Dismissals (`dismissedForDueDate`)

- **Chose:** Storing a single `AlertDismissal` row per `(task_id, user_id)` (enforced by `uk_alert_dismissal_task_user`) containing `dismissed_for_due_date` (`LocalDate`), and upserting that date when `POST /api/alerts/{taskId}/dismiss` is called. `AlertService.getAlerts` suppresses an alert only when `dismissal.dismissedForDueDate.equals(task.dueDate)`.
- **Rejected:** Adding a simple boolean `dismissed` column (or a `(task_id, user_id)` presence check without a date) and relying on a scheduled background job or task-update hook to delete dismissal rows whenever `due_date` changes.
- **Why:** Overdue alerts must resurface automatically if a task's deadline is rescheduled (for example, pushed to a new date that later becomes overdue again) regardless of whether the due date was updated via `TaskService.updateTask`, `BulkTaskItemProcessor`, or a direct database fix. Comparing `dismissed_for_due_date` against `tasks.due_date` makes resurfacing automatic, stateless, and immune to missed hook paths, while `UNIQUE (task_id, user_id)` prevents unbounded dismissal history growth.

## Decision 2: Isolated `Propagation.REQUIRES_NEW` Collator Bean for Bulk Task Actions

- **Chose:** Extracting single-item execution into a separate Spring bean (`BulkTaskItemProcessor.processTask`) annotated with `@Transactional(propagation = Propagation.REQUIRES_NEW)` and throwing `BulkItemFailureException` on failure so `BulkTaskService` can catch it and continue processing remaining tasks.
- **Rejected:** Executing the entire `POST /api/tasks/bulk` loop inside a single `@Transactional` method, or putting `@Transactional(propagation = Propagation.REQUIRES_NEW)` on a private/sibling method inside `BulkTaskService`.
- **Why:** In a single outer transaction, one invalid transition (such as moving a task to `DONE` while blocked by an unfinished dependency) either rolls back all valid sibling updates or marks the PostgreSQL transaction rollback-only (`UnexpectedRollbackException`). Meanwhile, self-invocation inside the same Spring bean bypasses the AOP proxy and silently ignores `Propagation.REQUIRES_NEW`. Using a dedicated bean with `REQUIRES_NEW` guarantees genuine per-task commit/rollback isolation and accurate `{ succeededCount, failedCount, results }` reporting.

## Decision 3: Denormalized `previousStatusBeforeBlock` Column vs. Log-Derived Block Restoration

- **Chose (Originally Rejected -> Adopted):** Originally considered deriving the pre-block status by querying `task_activity_logs` in reverse chronological order for the most recent `STATUS_CHANGED` entry where `new_value = 'BLOCKED'` so `tasks` would stay strictly normalized without an extra nullable column.
- **Rejected (Final):** Querying `task_activity_logs` on every `BLOCKED` read, `TaskDtoMapper` hydration, and `TaskStateMachine.transition` check.
- **Why:** Keeping `previous_status_before_block` on `tasks` makes `TaskStateMachine.getAllowedTransitions` and `transition` pure, deterministic `O(1)` in-memory operations with zero extra database queries during paginated list hydration.
- **Later reversed:** During Phase 1 schema design (`tasks` entity modeling), we reversed the initial "derive from audit log" plan and added `previous_status_before_block` directly to `Task`. Reconstructing state from `task_activity_logs` coupled `TaskStateMachine` (which should remain pure domain logic) to repository queries and introduced N+1 lookup overhead whenever `TaskDtoMapper` computed `allowedTransitions` for search pages. Storing `previousStatusBeforeBlock` directly on `Task` eliminated that coupling while keeping `TaskActivityLog` strictly as an audit sink.

## Decision 4: Compile-Time Append-Only `TaskActivityLogRepository`

- **Chose:** Annotating `TaskActivityLog` with Hibernate `@Immutable` (with `updatable = false` on all columns) and declaring `TaskActivityLogRepository extends Repository<TaskActivityLog, UUID>` exposing only `save(...)` and `findByTaskIdOrderByCreatedAtAsc(...)` (with an automated test `TaskActivityLogRepositoryTest` asserting no `delete*` or `update*` methods exist).
- **Rejected:** Extending `JpaRepository<TaskActivityLog, UUID>` and relying purely on service-layer discipline to never call `deleteById`, `deleteAll`, or entity setters.
- **Why:** Narrowing the Spring Data repository contract to `Repository<T, ID>` removes mutating/deleting repository methods at compile time, preventing future contributors from accidentally calling `delete*` in a service or test. When a parent task itself is hard-deleted by a `MANAGER` (`TaskService.deleteTask`), only an explicit JPQL cleanup scoped to `deleteTask` removes orphan log rows.

## Decision 5: Database-Level RBAC Scoping & Search via `JpaSpecificationExecutor` (`EXISTS` Subqueries)

- **Chose:** Implementing `GET /api/tasks` and `GET /api/tasks/export.csv` using `TaskSpecifications` (`Specification<Task>`) with `EXISTS` subqueries for `ProjectMember` visibility scoping and `TaskAssignee` filtering, plus SQL `CASE` expressions for semantic `TaskPriority` sorting (`LOW < MEDIUM < HIGH < URGENT`).
- **Rejected:** Fetching tasks broadly and filtering by `projectIds` / `assigneeId` / `search` in Java streams, or using multi-valued `JOIN`s on `task_assignees` without `EXISTS`.
- **Why:** Post-query Java filtering breaks pagination totals (`totalElements`, `totalPages`) and degrades memory at scale. Conversely, joining `task_assignees` directly in the root query multiplies rows when a task has multiple assignees, breaking `LIMIT`/`OFFSET` counts. `EXISTS` subqueries keep row cardinality `1:1` with `tasks` for accurate SQL pagination and `COUNT(*)` totals, while the `CASE` expression avoids incorrect alphabetical sorting of string-stored enum values (`HIGH` before `LOW`).
