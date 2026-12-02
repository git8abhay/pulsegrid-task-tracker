# Submission

## Links

- **GitHub repository:** https://github.com/git8abhay/pulsegrid-task-tracker
- **Live application (Frontend):** https://frontend-gilt-tau-59.vercel.app
- **Live API (Backend):** https://pulsegrid-api-r4x1.onrender.com

## Notes for the reviewer

- **Cold starts on free tier:** The backend API is packaged for Render's free tier (`backend/Dockerfile` binding `${PORT:-8080}`) with PostgreSQL on Supabase/Render and the React SPA on Vercel (`frontend/vercel.json`, pointing to `https://pulsegrid-api-r4x1.onrender.com/api`). Free-tier backend instances sleep when idle, so the very first request after inactivity can take ~45–60 seconds to wake.
- **One-click demo sign-in:** `/login` includes **Demo Manager** (`Abhay Chauhan` — `abhay@pulsegrid.io`) and **Demo Member** (`Yash Gupta` — `yash@pulsegrid.io`) one-click autofill buttons, a Show/Hide password toggle, and a Light/Dark theme switch in the top-right corner.
- **Seeded demo workspace:** On boot against an empty database (or when obsolete demo rows exist), `DataSeeder` cleanly populates **6 users** (1 manager + 5 members), **4 projects** (3 active + 1 archived `LEG-MIG`), **22 tasks** across all 5 statuses (`BACKLOG`, `IN_PROGRESS`, `IN_REVIEW`, `BLOCKED`, `DONE`), blocking dependencies, overdue items, 8-week completion history, and immutable timeline comments.

## Demo credentials

| Role | Name | Email | Password |
|------|------|-------|----------|
| Manager (full portfolio & roster control) | Abhay Chauhan | `abhay@pulsegrid.io` | `Manager@123` |
| Member (scoped to `FIN-CORE`, `MED-SYNC`) | Yash Gupta | `yash@pulsegrid.io` | `Member@123` |
| Member (scoped to `FIN-CORE`, `MED-SYNC`) | Aditi Yadav | `aditi@pulsegrid.io` | `Member@123` |
| Member (scoped to `FIN-CORE`, `ZEP-LOG`) | Aaditya Upadhyay | `aaditya@pulsegrid.io` | `Member@123` |
| Member (scoped to `ZEP-LOG`, `MED-SYNC`) | Vishu Srivastava | `vishu@pulsegrid.io` | `Member@123` |
| Member (scoped to `FIN-CORE`, `ZEP-LOG`) | Snehil Saxena | `snehil@pulsegrid.io` | `Member@123` |

## Architecture Design Note (Why Self-Signup Is Excluded)

PulseGrid models an internal B2B agency delivery workspace with strict RBAC boundaries (`MANAGER` portfolio control vs. project-scoped `MEMBER` isolation). Unauthenticated public self-registration (`POST /api/auth/register`) was **intentionally omitted** to prevent privilege escalation (`MANAGER` self-assignment) and orphaned zero-project accounts that would leak or break project-membership guarantees. Instead, user onboarding and roster administration are handled through **Manager-only provisioning & lifecycle controls** (`POST/PUT/DELETE /api/users` and the dedicated `/team` sidebar workspace), which create accounts with BCrypt-hashed credentials, synchronize project memberships with cascading task unassignments, and optionally deliver HTML welcome emails via **HTTPS (Resend API)** (`RESEND_API_KEY`, `RESEND_FROM_EMAIL`) first—avoiding cloud SMTP port blocks—falling back to `spring-boot-starter-mail` SMTP (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`) or a one-time manual **Copy Credentials** card when no email provider is configured.

## Stack

| Layer | What you used | Why |
|-------|---------------|-----|
| Frontend | React 18, TypeScript, Vite, Tailwind CSS, Axios, Recharts, Lucide | Fast SPA iteration with strict type contracts (`src/types/api.ts`), warm Light/Dark theme tokens, drag-and-drop Kanban board, saved filter presets, keyboard navigation, and lightweight workload charts. |
| Backend | Java 21, Spring Boot 3.4.5, Spring Security (JWT `jjwt`), Spring Data JPA | Strong compile-time safety, declarative `@PreAuthorize` + custom `ProjectGuard` RBAC, `JpaSpecificationExecutor` for SQL-level search/pagination, and `Propagation.REQUIRES_NEW` for resilient bulk updates. |
| Database | PostgreSQL | Relational integrity across 10 tables for composite memberships, self-referential task dependencies, pessimistic row locking (`task_sequence`), comment `@`-mentions, and per-task time entries. |
| Hosting | Vercel (Frontend), Render Docker (Backend), Supabase / Render (PostgreSQL) | Zero-cost free tiers with native SPA rewrites (`frontend/vercel.json`) and portable Java 21 multi-stage container builds (`backend/Dockerfile`). |

## Goal checklist

| # | Goal | Status | Notes |
|---|------|--------|-------|
| 1 | Accounts and roles (`MANAGER` vs `MEMBER` enforced server-side) | Done | Stateless JWT auth (`POST /api/auth/login`, `GET /api/auth/me`), `@PreAuthorize` + `ProjectGuard` portfolio/member scoping, and manager-only reassignment & due-date rules verified by `AuthControllerSecurityTest`, `ProjectGuardTest`, and `RoleAndWorkflowIntegrationTest`. |
| 2 | Projects (create, edit, archive, restore without data loss) | Done | `ProjectController` + `ProjectService` with uppercase unique `projectKey` (`2–10` chars) and archive/restore endpoints hiding archived projects from default views. |
| 3 | Tasks inside projects (single project, blockers, CRUD, project task view) | Done | Sequential `taskKey` allocation (`FIN-CORE-1`), blockers within same project, and `ProjectDetailPage` List/Board task views + creation/edit drawer. |
| 4 | Task lifecycle with rules (`BACKLOG → IN_PROGRESS → IN_REVIEW → DONE`, `BLOCKED` restore, unfinished blocker guard) | Done | Pure `TaskStateMachine` enforces legal transitions, restores exact `previousStatusBeforeBlock`, blocks `DONE` with unfinished blockers, and reverts invalid Kanban drags with backend error banners. |
| 5 | Assignment (multi-assignee, member-only validation, cascading removal, My Tasks) | Done | `TaskService` validates project membership (allowing `MANAGER` portfolio users), restricts reassignment/due-date changes to `MANAGER`, cascades unassignments on member removal, and powers `GET /api/tasks/my` & `MyTasksPage`. |
| 6 | Finding things (server-side search, multi-filter, sort, pagination with totals) | Done | `TaskSpecifications` (`JpaSpecificationExecutor` + `EXISTS` subqueries + semantic `CASE` priority sort) powering `GET /api/tasks` and `AllTasksPage` with saved filter views. |
| 7 | Acting on many tasks at once (per-task bulk results + filtered CSV export) | Done | `BulkTaskItemProcessor` (`REQUIRES_NEW`) produces per-task success/rejection reports (`BulkReportModal`) with manager-only `ASSIGN_USER` / `SET_DUE_DATE` checks; RFC 4180 streaming `GET /api/tasks/export.csv`. |
| 8 | Dashboard (KPIs, status & assignee breakdowns, 8-week completions) | Done | `GET /api/dashboard` + `DashboardPage` displaying live auto-refreshed KPIs, status distribution, assignee workload table, and 8-week Recharts chart. |
| 9 | History you cannot rewrite (immutable timeline + comments) | Done | `@Immutable` `TaskActivityLog` + narrowed `Repository<TaskActivityLog, UUID>` with `SecurityContextHolder`-resolved actor attribution (`actorName`), `@EntityGraph` actor loading, creation, diffs, assignments, blockers, `@`-mentions, and time-entry logs. |
| 10 | Overdue alerts (nav badge, assignee dismissal, resurfaces on due-date change) | Done | `AlertService` + `AlertsDrawer` with `dismissedForDueDate` resurfacing, unread `@`-mention alerts + dismissal (`GET /api/alerts`, `GET /api/alerts/mentions`, `POST /api/alerts/mentions/{id}/dismiss`), and exact navbar bell badge synchronization. |

## Stretch Goals Implemented

- **Drag-and-Drop Kanban Board:** List/Board toggle on `ProjectDetailPage` and `AllTasksPage` with 5 status columns (`BACKLOG`, `IN_PROGRESS`, `IN_REVIEW`, `BLOCKED`, `DONE`), task key, priority, due date, logged hours badge, assignee avatars, optimistic moves, and immediate rollback + error banner on backend state-machine/blocker rejection.
- **Multi-Hop DFS Dependency Cycle Detection:** Transitive DFS in `TaskDependencyService` rejecting multi-hop cycles (`A -> B -> C -> A`) with `400 Bad Request` and the full cycle chain, verified end-to-end by `rejectsMultiHopCircularDependencyChain` in `RoleAndWorkflowIntegrationTest`.
- **Saved Filter Views:** Built-in smart presets (`"My Overdue"`, `"High Priority Open"`) plus user-scoped `localStorage` custom filter presets (`"Save View"`, clickable pills, `×` delete) on `AllTasksPage`.
- **Keyboard-Driven Navigation:** Global shortcuts across the workspace (`/` to focus search, `g d` / `g p` / `g t` to navigate, `Escape` to dismiss drawers/modals, and `?` or navbar keyboard button to toggle the Keyboard Shortcuts modal).
- **`@`-Mentions in Comments:** Project-member `@Full Name` / `@FirstName` / `@email` parsing on `POST /api/tasks/{taskId}/comments` (`TaskCommentMention`), `@`-autocomplete dropdown and amber mention pills in `TaskDetailDrawer`, and unread mention alerts with click-to-open-task and Dismiss in `AlertsDrawer`.
- **Per-Task Time Tracking:** `TaskTimeEntry` entity, `GET/POST /api/tasks/{taskId}/time-entries` guarded by `ProjectGuard`, `totalLoggedHours` on `TaskDto` & Kanban cards, immutable `"{userName} logged {hours}h"` audit log entries, and inline Time Tracking log/list UI in `TaskDetailDrawer`.
- **Manager-Driven Team Lifecycle & Welcome Email:** Manager-only `/team` sidebar directory (`GET /api/users/team`, `POST/PUT/DELETE /api/users`) with an **Add Member** modal (including initial project assignment checkboxes, temporary password generator, Resend HTTPS / SMTP email delivery, and **Copy Credentials** fallback) plus an **Edit Member** modal (name/role updates, live project roster sync with cascading `UNASSIGNED` logs on deselection, and safe member deletion with self-protection guards).

## How much time did you actually spend?

Approximately **14.5 hours** across 6 structured sessions:
- **Phase 1 (~2.5h):** Monorepo scaffolding, initial 8-table relational schema, stateless JWT auth, `ProjectGuard` RBAC, and initial tests.
- **Phase 2 (~3.5h):** Project/membership cascades, DFS dependency cycle detection, `TaskStateMachine`, JPA `Specification` search, `REQUIRES_NEW` bulk updates, CSV export, dashboard/alerts, and `DataSeeder`.
- **Phase 3 (~3.0h):** React + TypeScript SPA across 6 views (`LoginPage`, `DashboardPage`, `ProjectsPage`, `ProjectDetailPage`, `AllTasksPage`, `MyTasksPage`) and 2 interactive drawers (`AlertsDrawer`, `TaskDetailDrawer`).
- **Phase 4 (~1.5h):** Security/DTO audit (`@JsonIgnore`, CORS hardening), `TaskStateMachineAndCycleTest`, `Dockerfile` + `vercel.json`, and documentation completion.
- **Phase 5 (~1.5h):** Post-deployment manual QA, `RoleAndWorkflowIntegrationTest` end-to-end suite, strict `TaskActivityLog` actor attribution, manager-only reassignment/due-date enforcement, warm Light/Dark theme + centered login card, and alert badge synchronization.
- **Phase 6 (~2.5h):** Real team roster migration with stale-demo cleanup (`DataSeederIntegrationTest`), `@`-mentions + mention alerts, per-task time tracking, multi-hop cycle integration test, drag-and-drop Kanban board, saved filter views, keyboard shortcuts, and doc synchronization.

## What would you do next, with another 12 hours?

1. **Flyway database migrations:** Replace `ddl-auto: update` with versioned SQL migrations (`V1__init.sql`, etc.) and `ddl-auto: validate` in production.
2. **PostgreSQL Testcontainers integration tests:** Add end-to-end `@SpringBootTest` + Testcontainers specs exercising `BulkTaskService` `REQUIRES_NEW` rollbacks and `TaskSpecifications` queries against real PostgreSQL.
3. **Timeline pagination & `pg_trgm` indexes:** Add cursor/page parameters to `GET /api/tasks/{taskId}/timeline` and trigram GIN indexes on `tasks(title, description)`.
4. **Invite-token / password-reset flow:** Extend `POST /api/users` with time-bound email reset links so newly onboarded members can set their own password on first login.

## What are you least happy with in this codebase, and why?

1. **`ddl-auto: update` instead of Flyway migrations:** Convenient for rapid iteration, but unsafe for zero-downtime column renames or altering Hibernate-generated enum `CHECK` constraints in production.
2. **Hard-deleting a task clears its audit & time-entry rows:** `TaskService.deleteTask` removes child `task_comment_mentions`, `task_time_entries`, and `task_activity_logs` rows before deleting the task so foreign keys don't fail. Supporting soft-deleted/archived tasks (`deleted_at`) would preserve historical audit and time-tracking records even after a manager deletes a task.
3. **Time-entry audit logs reuse `ActivityEventType.COMMENT`:** Done intentionally so Hibernate `ddl-auto: update` on an existing PostgreSQL `task_activity_logs_event_type_check` constraint never fails at runtime; once Flyway migrations are introduced, migrating `TIME_LOGGED` into the enum constraint will allow dedicated timeline styling.
