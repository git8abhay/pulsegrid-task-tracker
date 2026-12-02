# Architecture

## Moving Pieces & Communication

PulseGrid is a two-tier web application backed by PostgreSQL:

1. **Frontend SPA (`/frontend` — React 18, TypeScript, Vite, Tailwind CSS):**
   - Renders the responsive, warm Light/Dark themed workspace (`ThemeContext` persisting `pulsegrid-theme` with `#FAF8F5` warm ivory / `#161514` deep charcoal surfaces and `#D97706` amber accents), workspace shell (`AppShell` with global keyboard shortcuts `/`, `g d`/`g p`/`g t`, `Escape`, and `?` shortcuts modal), centered single-card login (`LoginPage` with Show/Hide password toggle and 1-click Demo Manager `Abhay Chauhan` / Demo Member `Yash Gupta` autofill), portfolio analytics (`DashboardPage` using `recharts`), cross-project task explorer (`AllTasksPage` with List/Board Kanban toggle, user-scoped `localStorage` saved filter views + smart presets, `BulkReportModal`, and CSV export), personal assignment queue (`MyTasksPage`), project directory & roster controls (`ProjectsPage`, `ProjectDetailPage` with List/Board Kanban toggle), manager-only team provisioning directory (`TeamPage` at `/team` with **Add Member** project-assignment checkboxes, temporary password generator, **Copy Credentials** fallback, and **Edit Member** modal with live project roster sync and safe member deletion), overdue & `@`-mention alerts drawer (`AlertsDrawer`), and task detail drawer (`TaskDetailDrawer` with `@`-mention autocomplete, amber mention pills, and per-task Time Tracking).
   - Uses a lightweight History API router (`src/lib/router.tsx`), React context for auth state (`src/context/AuthContext.tsx`), and a centralized Axios client (`src/lib/api.ts`) configured with `VITE_API_BASE_URL || VITE_API_URL || 'https://pulsegrid-api-r4x1.onrender.com/api'` that injects `Authorization: Bearer <token>` on outgoing requests, redirects to `/login` on `401 Unauthorized` responses, and dispatches cross-view refresh events (`ALERTS_REFRESH_EVENT`, `DASHBOARD_REFRESH_EVENT`, `PROJECTS_REFRESH_EVENT`) after mutations.
   - Synchronizes the top navbar bell badge directly with active undismissed overdue tasks and unread `@`-mentions returned by `GET /api/alerts` (`myAlerts` + `mentions` for members; `myAlerts` + team-wide `teamAlerts` + `mentions` for managers), never resetting on drawer open.
2. **Backend REST API (`/backend` — Java 21, Spring Boot 3.4.5, Spring Security, Spring Data JPA, Spring Boot Mail):**
   - **Controllers (`controller/`):** Handle HTTP routing, `@Valid` request DTO validation, status codes, streaming CSV responses, and `@PreAuthorize` guards (`AuthController`, `UserController` with `GET /api/users`, `GET /api/users/team`, and manager-only `POST/PUT/DELETE /api/users`, `ProjectController`, `TaskController` including `/time-entries`, `TaskDependencyController`, `DashboardController`, `AlertController` including `/mentions` and `/mentions/{mentionId}/dismiss`). Controllers strictly return immutable record DTOs or `StreamingResponseBody` — never JPA entities.
   - **Security Layer (`security/`):** Enforces stateless JWT authentication (`JwtService`, `JwtAuthenticationFilter`, `CustomUserDetailsService`), CORS configuration (`SecurityConfig` supporting comma-separated `CORS_ALLOWED_ORIGINS` without wildcard/credential conflicts), portfolio-wide `MANAGER` access + `MEMBER` project-membership enforcement (`@Component("projectGuard")` via `@EnableMethodSecurity`), and authenticated actor resolution (`UserPrincipal.resolveAuthenticatedUserId`).
   - **Services & Domain Layer (`service/`, `domain/`):** Own `@Transactional` boundaries, pure lifecycle validation (`TaskStateMachine`), multi-hop DFS cycle detection (`TaskDependencyService`), per-task `REQUIRES_NEW` bulk execution (`BulkTaskService` + `BulkTaskItemProcessor`), JPA `Specification` search & RFC 4180 CSV export (`TaskSearchService` + `TaskSpecifications`), live portfolio metrics (`DashboardService`), due-date-bound overdue alerts & unread mention tracking (`AlertService`), comment `@`-mention parsing (`CommentMentionParser`), per-task time tracking (`TaskService`, `TaskDtoMapper`), manager-only member lifecycle, instant project roster sync & HTTPS/SMTP welcome email delivery (`UserService`, `WelcomeEmailService`), manager-only task reassignment and `dueDate` modification enforcement (`TaskService`, `BulkTaskService`), append-only audit logging (`TaskActivityLogger` with `@EntityGraph(attributePaths = "actor")` and `TaskActivityLogDto.actorName()`), and stale-demo-safe seeding (`DataSeeder` populating `Abhay Chauhan` and 5 members).
   - **Global Error Handler (`exception/`):** Translates Bean Validation errors, `IllegalStateTransitionException`, `DomainRuleException`, `DuplicateResourceException`, `ResourceNotFoundException`, and security denials (preserving explicit domain `AccessDeniedException` messages) into uniform `ApiErrorResponse` JSON payloads.
3. **Database (PostgreSQL):**
   - Stores **10 relational tables** (`users`, `projects`, `project_members`, `tasks`, `task_assignees`, `task_dependencies`, `task_activity_logs`, `alert_dismissals`, `task_comment_mentions`, `task_time_entries`) mapped via JPA with `spring.jpa.open-in-view: false`.

---

## Where Each Piece Runs

- **Local Development:**
  - Frontend Vite dev server on `http://localhost:5173` (`VITE_API_BASE_URL` defaults to `http://localhost:8080/api`).
  - Backend Spring Boot embedded Tomcat on `http://localhost:8080`, configured via environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, `PORT`).
  - PostgreSQL on `localhost:5432` (database `pulsegrid`).
- **Free-Tier Cloud Deployment:**
  - **Frontend:** Static production bundle (`npm run build`) hosted on **Vercel** at `https://frontend-gilt-tau-59.vercel.app` with `frontend/vercel.json` rewriting all routes to `/index.html` so direct URL loads and browser refreshes on SPA routes never 404.
  - **Backend:** Multi-stage Docker build (`backend/Dockerfile` using `eclipse-temurin:21-jdk-alpine` -> `eclipse-temurin:21-jre-alpine`, binding to `${PORT:-8080}`) deployed on **Render** at `https://pulsegrid-api-r4x1.onrender.com`, with optional HTTPS email delivery (`RESEND_API_KEY`, `RESEND_FROM_EMAIL`, avoiding Render outbound SMTP port blocks) or SMTP fallback (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `APP_FRONTEND_URL`) for HTML welcome emails.
  - **Database:** Managed PostgreSQL instance on **Supabase / Render Postgres**, connected via `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` environment variables.

---

## End-to-End Request Trace: Bulk Task Status Update (`POST /api/tasks/bulk`)

1. **Client Dispatch:** On `AllTasksPage`, a user selects multiple tasks (e.g., `FIN-CORE-5` which is `BLOCKED` or has an unfinished blocker, and `FIN-CORE-6` which is `IN_REVIEW`), chooses **Change Status → DONE**, and submits. `src/lib/api.ts` sends `POST /api/tasks/bulk` with `{ "taskIds": [...], "action": "CHANGE_STATUS", "status": "DONE" }` and `Authorization: Bearer <jwt>`.
2. **CORS & Authentication Filter:** `SecurityConfig` validates the request `Origin` against `CORS_ALLOWED_ORIGINS`. `JwtAuthenticationFilter` (`OncePerRequestFilter`) verifies the HMAC-SHA256 JWT via `JwtService`, extracts the `sub` UUID, loads `UserPrincipal` via `CustomUserDetailsService.loadUserById`, and populates `SecurityContextHolder`.
3. **Controller Binding:** `TaskController.bulkUpdateTasks` validates the `BulkTaskRequest` payload (`@Valid`) and passes `request` + `@AuthenticationPrincipal UserPrincipal` to `BulkTaskService.executeBulk`.
4. **Action Validation & Per-Item Isolation:** `BulkTaskService` verifies `request.status() != null`, deduplicates `taskIds` with a `LinkedHashSet`, and iterates through each `taskId` calling `BulkTaskItemProcessor.processTask` across a Spring AOP proxy boundary (`@Transactional(propagation = Propagation.REQUIRES_NEW)`).
5. **Authorization, Domain Rules & Persistence (Per Task):**
   - Loads `Task` by ID (throws `BulkItemFailureException` if missing).
   - Verifies visibility: `MANAGER` can mutate any task; `MEMBER` must exist in `project_members` for `task.getProject().getId()`.
   - Loads prerequisite blockers via `taskDependencyRepository.findByTaskIdWithBlockingTask(task.getId())`.
   - Invokes `TaskStateMachine.transition(task, TaskStatus.DONE, blockingTasks)`:
     - For `FIN-CORE-6` (no unfinished blockers, currently `IN_REVIEW`): sets `completedAt = Instant.now()`, transitions `status = DONE`, calls `TaskActivityLogger.logStatusChange(...)` to append a `STATUS_CHANGED` `TaskActivityLog` row, saves `Task`, and commits this `REQUIRES_NEW` transaction.
     - For `FIN-CORE-5` (blocked or has unfinished blocker `FIN-CORE-4`): `TaskStateMachine` throws `IllegalStateTransitionException` detailing the legal moves or unfinished blocker keys. `BulkTaskItemProcessor` catches it and throws `BulkItemFailureException(taskKey, reason)`, causing Spring to roll back **only** that item's `REQUIRES_NEW` transaction.
6. **Response Aggregation & UI Feedback:** `BulkTaskService` catches `BulkItemFailureException` per item, increments `succeededCount` / `failedCount`, and returns `200 OK` with `BulkTaskResponse { totalRequested, succeededCount, failedCount, results }`. The React UI opens `BulkReportModal`, showing per-task success and exact rejection reasons, and refreshes the task table and overdue alerts badge.

---

## Explicit Scope Boundaries (What We Decided *Not* to Build)

- **Public self-registration (`POST /api/auth/register`):** PulseGrid models an internal B2B agency delivery workspace with strict RBAC boundaries; unauthenticated self-signup was intentionally omitted to prevent privilege escalation (`MANAGER` self-assignment) and orphaned zero-project accounts, with user onboarding and roster lifecycle handled through the manager-only `POST/PUT/DELETE /api/users` endpoints and `/team` workspace.
- **Refresh token rotation / Redis session store:** Stateless 24-hour HMAC-SHA256 JWTs avoid extra infrastructure and keep free-tier deployment self-contained.
- **WebSockets / Server-Sent Events:** Standard REST request/response updates paired with explicit UI query refreshes avoid idle socket pressure on sleeping free-tier instances.
- **Flyway/Liquibase SQL migrations:** `ddl-auto: update` accelerated schema evolution across Phases 1–6; introducing versioned Flyway migrations is the immediate next production hardening step before multi-developer schema changes.
- **Outbound email digests & custom task fields:** Alerts and `@`-mentions are surfaced in-app via `AlertsDrawer` and `GET /api/alerts`, leaving SMTP/email notification pipelines and dynamic custom field schemas out of scope.
