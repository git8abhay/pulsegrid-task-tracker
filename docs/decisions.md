# Decisions

## Decision 1: Due-Date-Bound Alert Dismissals (`dismissedForDueDate`)

- **Chose:** Storing a single `AlertDismissal` row per `(task_id, user_id)` (enforced by `uk_alert_dismissal_task_user`) containing `dismissed_for_due_date` (`LocalDate`), and upserting that date when `POST /api/alerts/{taskId}/dismiss` is called. `AlertService.getAlerts` suppresses an alert only when `dismissal.dismissedForDueDate.equals(task.dueDate)`.
- **Rejected:** Adding a boolean `dismissed` flag (or a date-less `(task_id, user_id)` dismissal table) paired with task-update hooks or background cron jobs to delete dismissal rows whenever `due_date` changes.
- **Why:** Overdue alerts must resurface automatically whenever a task's deadline changes (for instance, pushed out via `TaskService.updateTask` or `BulkTaskItemProcessor` and later becoming overdue again). Comparing `dismissed_for_due_date` directly against `tasks.due_date` makes resurfacing stateless, atomic, and immune to missed mutation hooks, while `UNIQUE (task_id, user_id)` prevents unbounded dismissal history growth.

## Decision 2: Isolated `Propagation.REQUIRES_NEW` Collator Bean for Bulk Task Actions

- **Chose:** Extracting single-item mutation into a separate Spring bean (`BulkTaskItemProcessor.processTask`) annotated with `@Transactional(propagation = Propagation.REQUIRES_NEW)` and throwing `BulkItemFailureException` on failure so `BulkTaskService` catches per-item failures and continues processing the remaining tasks.
- **Rejected:** Running the `POST /api/tasks/bulk` loop inside a single `@Transactional` method, or placing `@Transactional(propagation = Propagation.REQUIRES_NEW)` on a helper method inside `BulkTaskService` itself.
- **Why:** In a single outer transaction, a single rejected transition (such as moving a blocked task to `DONE`) either aborts the entire batch or marks the PostgreSQL connection rollback-only (`UnexpectedRollbackException`). Meanwhile, Spring AOP proxies ignore `REQUIRES_NEW` on self-invocation within the same bean. A separate bean gives true per-task commit/rollback isolation and accurate `{ totalRequested, succeededCount, failedCount, results }` reporting.

## Decision 3: Append-Only `TaskActivityLog` via Hibernate `@Immutable` & Narrowed Spring Data `Repository` (Without JPA Envers)

- **Chose:** Annotating `TaskActivityLog` with Hibernate `@Immutable` (plus `updatable = false` on all columns), defining `TaskActivityLogRepository extends Repository<TaskActivityLog, UUID>` with only `save(...)` and `findByTaskIdOrderByCreatedAtAsc(...)`, and writing explicit diffs/events via `TaskActivityLogger`.
- **Rejected:** Introducing Hibernate Envers (`@Audited`) or extending `JpaRepository<TaskActivityLog, UUID>` and relying purely on code review discipline to avoid `delete*` calls.
- **Why:** Envers generates shadow `_AUD` tables that do not natively unify domain events like `COMMENT`, `ASSIGNED`/`UNASSIGNED`, and `BLOCKER_ADDED` into one ordered human-readable timeline. Conversely, `JpaRepository` exposes `deleteById` and `deleteAll` everywhere. Narrowing `TaskActivityLogRepository` to `Repository<T, ID>` enforces append-only semantics at compile time (verified by `TaskActivityLogRepositoryTest`), while `TaskService.deleteTask` uses a single scoped `EntityManager` JPQL cleanup only when a `MANAGER` hard-deletes a parent task.

## Decision 4: Server-Side `JpaSpecificationExecutor` (`EXISTS` Subqueries) vs Client Filtering or Multi-Row `JOIN`s

- **Chose:** Implementing `GET /api/tasks` and `GET /api/tasks/export.csv` using `TaskSpecifications` (`Specification<Task>`) with `EXISTS` subqueries for `ProjectMember` visibility scoping and `TaskAssignee` filtering, plus a Criteria `CASE` expression for semantic `TaskPriority` sorting (`LOW=1 < MEDIUM=2 < HIGH=3 < URGENT=4`).
- **Rejected:** Loading tasks into memory and filtering/paginating in Java or React, or using direct `JOIN`s across `task_assignees` in the root query.
- **Why:** Client-side or post-query Java filtering breaks pagination totals (`totalElements`, `totalPages`) and violates Goal 6. Direct `JOIN`s on `task_assignees` multiply rows when a task has multiple assignees, skewing `LIMIT`/`OFFSET` page sizes and `COUNT(*)` totals. `EXISTS` subqueries keep root row cardinality `1:1` with `tasks`, and the `CASE` rank prevents alphabetical enum sorting (`HIGH` before `LOW`).

## Decision 5 (Later Reversed): Explicit `previousStatusBeforeBlock` Column vs Audit-Log-Derived Block Restoration

- **Chose (Initially) -> Rejected (Final):** During initial schema brainstorming, we considered omitting `previous_status_before_block` from `tasks` to keep the table strictly normalized and instead reconstructing the pre-block state on unblock by querying `task_activity_logs` in reverse order for the latest `STATUS_CHANGED` row where `new_value = 'BLOCKED'`.
- **Reversed To (Final):** Adding a nullable `previous_status_before_block` (`TaskStatus`) column directly on `Task`, populated by `TaskStateMachine.transition` when entering `BLOCKED` and cleared to `null` upon unblocking.
- **Why We Reversed It:** Reconstructing state from `task_activity_logs` coupled `TaskStateMachine` (pure domain logic) to persistence repositories and introduced N+1 lookup queries whenever `TaskDtoMapper` hydrated `allowedTransitions` across paginated search results. Adding `previousStatusBeforeBlock` kept `TaskStateMachine` pure, `O(1)`, and deterministic while keeping `TaskActivityLog` strictly an append-only audit sink.

## Decision 6: Manager Portfolio-Wide Access & Manager-Only Reassignment / Due-Date Boundaries

- **Chose:** Granting `Role.MANAGER` portfolio-wide read/write authority across all projects and tasks via `ProjectGuard` (`canAccessProject`, `canAccessTask`) and allowing `MANAGER` accounts to be assigned to any project's tasks in `TaskService` / `BulkTaskItemProcessor` without requiring explicit `project_members` rows, while strictly restricting task reassignment (`assigneeIds` changes) and `dueDate` modifications (`PUT /api/tasks/{taskId}` and `POST /api/tasks/bulk` `ASSIGN_USER` / `SET_DUE_DATE`) to `MANAGER` via `AccessDeniedException` (`403 Forbidden`) and locking the corresponding inputs in `TaskDetailDrawer` / `AllTasksPage` for `MEMBER` users.
- **Rejected:** Requiring managers to manually add themselves as `ProjectMember` rows on every project before creating, updating, or accepting task assignments, or allowing project `MEMBER`s to reassign teammates and extend due dates.
- **Why:** In an agency delivery workspace, managers oversee the full portfolio without cluttering project delivery rosters, whereas members collaborate on task execution (status transitions, priorities, descriptions, blockers, time logging, and comments) without altering staffing or client-committed due dates. Enforcing both boundaries server-side and in the UI keeps RBAC consistent and verifiable (`RoleAndWorkflowIntegrationTest`).

## Decision 7: SecurityContext-Verified Audit Attribution & Eager Actor Projection

- **Chose:** Resolving the mutating user via `UserPrincipal.resolveAuthenticatedUserId(fallbackUserId)` (reading `SecurityContextHolder` whenever an authenticated principal is active) across `TaskService`, `ProjectService`, `TaskDependencyService`, and `BulkTaskItemProcessor`, annotating `TaskActivityLogRepository.findByTaskIdOrderByCreatedAtAsc` with `@EntityGraph(attributePaths = "actor")`, and exposing `actorName` on `TaskActivityLogDto`.
- **Rejected:** Relying solely on caller-passed `actorId` parameters or lazy-loading `TaskActivityLog.actor` outside `@Transactional` boundaries (`spring.jpa.open-in-view: false`).
- **Why:** Post-deployment testing showed that `open-in-view: false` risks `LazyInitializationException` if `actor` is not eagerly fetched on timeline reads, and binding attribution to `SecurityContextHolder` ensures every `CREATED`, `STATUS_CHANGED`, `FIELD_CHANGED`, `ASSIGNED`, `UNASSIGNED`, `BLOCKER_ADDED`, `BLOCKER_REMOVED`, and `COMMENT` row reflects the true authenticated JWT actor (`Yash Gupta`, `Abhay Chauhan`, etc.).

## Decision 8: Event-Driven Cross-View Refresh & Exact Alert Badge Synchronization

- **Chose:** Dispatching lightweight DOM `CustomEvent` signals (`ALERTS_REFRESH_EVENT`, `DASHBOARD_REFRESH_EVENT`, `PROJECTS_REFRESH_EVENT`) from `src/lib/api.ts` whenever tasks, projects, blockers, comments, time entries, or alert dismissals mutate, and computing the top navbar bell badge count directly from the active undismissed alert lists returned by `GET /api/alerts` (`myAlerts.length + otherTeamAlerts.length + unreadMentions.length` for managers; `myAlerts.length + unreadMentions.length` for members).
- **Rejected:** Resetting the navbar badge to `0` when opening `AlertsDrawer`, computing manager badge counts from `myAlertCount` alone, or introducing a heavyweight external state store.
- **Why:** Keeping `AppShell` subscribed to mutation events and calculating the badge count directly from the live `GET /api/alerts` payload guarantees the bell count always matches the exact undismissed overdue tasks and `@`-mentions shown in `AlertsDrawer`.

## Decision 9: Manager-Provisioned Onboarding (`/team`) Instead of Public Self-Signup

- **Chose:** Omitting public registration (`POST /api/auth/register`) and gating account lifecycle (`POST/PUT/DELETE /api/users`) under `@PreAuthorize("hasRole('MANAGER')")` in `/team`, paired with `?email=` welcome invite links that clear mismatched cached sessions in `localStorage`.
- **Rejected:** Open internet self-registration that creates `MEMBER` (or client-supplied `Role`) accounts without manager review.
- **Why:** PulseGrid models an agency workspace with project-scoped RBAC. Public self-signup invites privilege escalation (`MANAGER` parameter binding) and creates stranded zero-project accounts unable to see any client board. Manager provisioning lets `Abhay Chauhan` assign initial projects cleanly (`projectIds`), synchronize memberships with automatic task unassignment (`UNASSIGNED` audit entries) when someone leaves a project, and safely delete accounts while transferring owned projects and re-attributing `TaskActivityLog.actor` rows.

## Decision 10: Safe Stale-Demo Reset in `DataSeeder` & `ddl-auto: update`-Safe Time-Log Events

- **Chose:** Having `DataSeeder` detect obsolete starter demo emails (`manager@pulsegrid.io`, `priya@pulsegrid.io`, etc.) on startup, reset dependent tables in foreign-key-safe order before re-seeding the current 6-person team (`Abhay Chauhan`, `Yash Gupta`, `Aditi Yadav`, `Aaditya Upadhyay`, `Vishu Srivastava`, `Snehil Saxena`), and emitting `TaskTimeEntry` audit messages (`"{userName} logged {hours}h"`) as `ActivityEventType.COMMENT` rows.
- **Rejected:** Keeping `userRepository.count() > 0` blindly (which left stale demo users in live PostgreSQL) or adding a new `TIME_LOGGED` enum literal under `ddl-auto: update` without a SQL migration to alter PostgreSQL's existing `task_activity_logs_event_type_check` constraint.
- **Why:** `DataSeederIntegrationTest` confirms `DataSeeder` transitions existing PostgreSQL databases cleanly without FK errors or duplicate users, and reusing `ActivityEventType.COMMENT` keeps time-entry audit logging working on Render PostgreSQL while rendering inline in the existing timeline UI.

## Decision 11: Resend HTTPS Delivery (`onboarding@resend.dev`) + Copy-Credentials Fallback

- **Chose:** Delivering onboarding credentials in `WelcomeEmailService` over Resend's HTTPS API (`POST https://api.resend.com/emails` using Spring `RestClient`, defaulting sender to `PulseGrid <onboarding@resend.dev>`), logging exact non-2xx HTTP status/bodies, retaining SMTP as a local fallback, and returning `emailSent: false` (never throwing) so `TeamPage` shows a one-time **Copy Credentials** box.
- **Rejected:** Relying exclusively on outbound SMTP ports `587`/`465` or rolling back user creation when mail delivery fails.
- **Why:** Render blocks outbound SMTP ports `587`/`465` on web services, causing SMTP timeouts. Resend over HTTPS works cleanly inside Render without extra port configuration, and keeping user commits decoupled from email success lets `Abhay Chauhan` provision accounts even on Resend's unverified sandbox tier (`403` for unverified external recipients until a custom domain is attached).

## Decision 12: Client Kanban Revert on Rejection & Per-User `localStorage` Filter Views

- **Chose:** Sending `PUT /api/tasks/{id}` directly when dropping a Kanban card and reverting card state + surfacing the backend error toast/banner on `400`/`409`, alongside persisting custom `/tasks` filter presets in `localStorage` keyed by user ID.
- **Rejected:** Duplicating full prerequisite blocker checks and `TaskStateMachine` transition matrices in TypeScript or adding another DB table solely for UI filter pills.
- **Why:** Keeping transition authority strictly in `TaskStateMachine` avoids client/server drift across status/dependency rules, while per-user `localStorage` keys keep preset saving instant and zero-latency without schema bloat.
