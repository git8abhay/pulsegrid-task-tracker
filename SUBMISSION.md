# Submission

## Links

- **GitHub repository:** https://github.com/git8abhay/pulsegrid-task-tracker
- **Live application (Frontend):** https://frontend-gilt-tau-59.vercel.app
- **Live API (Backend):** https://pulsegrid-api-r4x1.onrender.com

## Notes for the reviewer

- **Cold starts on free tier:** The backend API is packaged for Render's free tier (`backend/Dockerfile` binding `${PORT:-8080}`) with PostgreSQL on Supabase and the React SPA on Vercel (`frontend/vercel.json`, pointing to `https://pulsegrid-api-r4x1.onrender.com/api`). Free-tier backend instances sleep when idle, so the very first request after inactivity can take ~45–60 seconds to wake.
- **One-click demo sign-in:** `/login` includes **Demo Manager** (`manager@pulsegrid.io`) and **Demo Member** (`priya@pulsegrid.io`) one-click autofill buttons, a Show/Hide password toggle, and a Light/Dark theme switch in the top-right corner.
- **Seeded demo workspace:** On first boot against an empty database, `DataSeeder` automatically populates 5 users, 4 projects (3 active + 1 archived `LEG-MIG`), 22 tasks across all 5 statuses (`BACKLOG`, `IN_PROGRESS`, `IN_REVIEW`, `BLOCKED`, `DONE`), blocking dependencies, overdue items, 8-week completion history, and immutable timeline comments.

## Demo credentials

| Role | Email | Password |
|------|-------|----------|
| Manager (Aarav Mehta — full portfolio & roster control) | `manager@pulsegrid.io` | `Manager@123` |
| Member (Priya Nair — scoped to FIN-CORE & MED-SYNC) | `priya@pulsegrid.io` | `Member@123` |

*(Additional seeded `MEMBER` accounts sharing `Member@123`: `rohan@pulsegrid.io`, `neha@pulsegrid.io`, `kabir@pulsegrid.io`.)*

## Stack

| Layer | What you used | Why |
|-------|---------------|-----|
| Frontend | React 18, TypeScript, Vite, Tailwind CSS, Axios, Recharts, Lucide | Fast SPA iteration with strict type contracts (`src/types/api.ts`), clean utility styling, and lightweight workload charts without heavy UI framework overhead. |
| Backend | Java 21, Spring Boot 3.4.5, Spring Security (JWT `jjwt`), Spring Data JPA | Strong compile-time safety, declarative `@PreAuthorize` + custom `ProjectGuard` RBAC, `JpaSpecificationExecutor` for SQL-level search/pagination, and `Propagation.REQUIRES_NEW` for resilient bulk updates. |
| Database | PostgreSQL | Relational integrity for composite memberships, self-referential task dependencies, pessimistic row locking (`task_sequence`), and `ILIKE` / indexed queries. |
| Hosting | Vercel (Frontend), Render Docker (Backend), Supabase (PostgreSQL) | Zero-cost free tiers with native SPA rewrites (`frontend/vercel.json`) and portable Java 21 multi-stage container builds (`backend/Dockerfile`). |

## Goal checklist

| # | Goal | Status | Notes |
|---|------|--------|-------|
| 1 | Accounts and roles (`MANAGER` vs `MEMBER` enforced server-side) | Done | Stateless JWT auth (`POST /api/auth/login`, `GET /api/auth/me`), `@PreAuthorize` + `ProjectGuard` portfolio/member scoping, and manager-only reassignment & due-date rules verified by `AuthControllerSecurityTest`, `ProjectGuardTest`, and `RoleAndWorkflowIntegrationTest`. |
| 2 | Projects (create, edit, archive, restore without data loss) | Done | `ProjectController` + `ProjectService` with uppercase unique `projectKey` (`2–10` chars) and archive/restore endpoints hiding archived projects from default views. |
| 3 | Tasks inside projects (single project, blockers, CRUD, project task view) | Done | Sequential `taskKey` allocation (`FIN-CORE-1`), blockers within same project, and `ProjectDetailPage` task list + creation/edit drawer. |
| 4 | Task lifecycle with rules (`BACKLOG → IN_PROGRESS → IN_REVIEW → DONE`, `BLOCKED` restore, unfinished blocker guard) | Done | Pure `TaskStateMachine` enforces legal transitions, restores exact `previousStatusBeforeBlock`, blocks `DONE` with unfinished blockers, and UI offers only `allowedTransitions`. |
| 5 | Assignment (multi-assignee, member-only validation, cascading removal, My Tasks) | Done | `TaskService` validates project membership (allowing `MANAGER` portfolio users), restricts reassignment/due-date changes to `MANAGER`, cascades unassignments on member removal, and powers `GET /api/tasks/my` & `MyTasksPage`. |
| 6 | Finding things (server-side search, multi-filter, sort, pagination with totals) | Done | `TaskSpecifications` (`JpaSpecificationExecutor` + `EXISTS` subqueries + semantic `CASE` priority sort) powering `GET /api/tasks` and `AllTasksPage`. |
| 7 | Acting on many tasks at once (per-task bulk results + filtered CSV export) | Done | `BulkTaskItemProcessor` (`REQUIRES_NEW`) produces per-task success/rejection reports (`BulkReportModal`) with manager-only `ASSIGN`/`CHANGE_DUE_DATE` checks; RFC 4180 streaming `GET /api/tasks/export.csv`. |
| 8 | Dashboard (KPIs, status & assignee breakdowns, 8-week completions) | Done | `GET /api/dashboard` + `DashboardPage` displaying live auto-refreshed KPIs, status distribution, assignee workload table, and 8-week Recharts chart. |
| 9 | History you cannot rewrite (immutable timeline + comments) | Done | `@Immutable` `TaskActivityLog` + narrowed `Repository<TaskActivityLog, UUID>` with `SecurityContextHolder`-resolved actor attribution (`actorName`), eager `@EntityGraph` actor loading, creation, diffs, assignments, blockers, and comments. |
| 10 | Overdue alerts (nav badge, assignee dismissal, resurfaces on due-date change) | Done | `AlertService` + `AlertsDrawer` with `dismissedForDueDate` resurfacing and a navbar bell badge strictly synced to active undismissed alerts from `GET /api/alerts`. |

*Bonus stretch implemented:* Transitive DFS circular dependency detection in `TaskDependencyService` rejecting multi-hop cycles with the full cycle chain (e.g., `OPS-1 -> OPS-4 -> OPS-3 -> OPS-2 -> OPS-1`).

## How much time did you actually spend?

Approximately **12 hours** across 5 structured sessions:
- **Phase 1 (~2.5h):** Monorepo scaffolding, 8-table relational schema, stateless JWT auth, `ProjectGuard` RBAC, and initial tests.
- **Phase 2 (~3.5h):** Project/membership cascades, DFS dependency cycle detection, `TaskStateMachine`, JPA `Specification` search, `REQUIRES_NEW` bulk updates, CSV export, dashboard/alerts, and `DataSeeder`.
- **Phase 3 (~3.0h):** React + TypeScript SPA across 6 views (`LoginPage`, `DashboardPage`, `ProjectsPage`, `ProjectDetailPage`, `AllTasksPage`, `MyTasksPage`) and 2 interactive drawers (`AlertsDrawer`, `TaskDetailDrawer`).
- **Phase 4 (~1.5h):** Security/DTO audit (`@JsonIgnore`, CORS hardening), `TaskStateMachineAndCycleTest`, `Dockerfile` + `vercel.json`, and documentation completion.
- **Phase 5 (~1.5h):** Post-deployment manual QA, `RoleAndWorkflowIntegrationTest` end-to-end suite, strict `TaskActivityLog` actor attribution, manager-only reassignment/due-date enforcement, warm Light/Dark theme + centered login card, and alert badge synchronization.

## What would you do next, with another 12 hours?

1. **Flyway database migrations:** Replace `ddl-auto: update` with versioned SQL migrations (`V1__init.sql`, etc.) and `ddl-auto: validate` in production.
2. **PostgreSQL Testcontainers integration tests:** Add end-to-end `@SpringBootTest` + Testcontainers specs exercising `BulkTaskService` `REQUIRES_NEW` rollbacks and `TaskSpecifications` queries against real PostgreSQL.
3. **Timeline pagination & `pg_trgm` indexes:** Add cursor/page parameters to `GET /api/tasks/{taskId}/timeline` and trigram GIN indexes on `tasks(title, description)`.
4. **Kanban drag-and-drop & keyboard shortcuts:** Add an optional board toggle on `ProjectDetailPage` constrained by `allowedTransitions`, plus `Cmd+K` quick task jump.

## What are you least happy with in this codebase, and why?

1. **`ddl-auto: update` instead of Flyway migrations:** Convenient for rapid iteration, but unsafe for zero-downtime column renames or index changes in production.
2. **Hard-deleting a task clears its audit rows:** `TaskService.deleteTask` removes child `task_activity_logs` rows via `EntityManager` JPQL before deleting the task so foreign keys don't fail. Supporting soft-deleted/archived tasks (`deleted_at`) would preserve historical audit records even after a manager deletes a task.
3. **In-memory `DataSeeder` gating via `userRepository.count() == 0`:** Works reliably for initial demo seeding, but does not top up new seed records if an existing database already has users; an idempotent upsert keyed by email/projectKey would be cleaner for evolving demo datasets.
