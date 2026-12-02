# AI Prompts

## Phase 1: Monorepo Scaffolding, Domain Schema, JWT Auth & RBAC

### Prompt
Scaffold the PulseGrid monorepo with a Spring Boot 3.x (Java 21, Maven, PostgreSQL, Lombok, `jjwt` 0.12.x) backend and Vite + React 18 + TypeScript + Tailwind CSS frontend (`lucide-react`, `axios`, `recharts`). Model all 8 domain entities (`User`, `Project`, `ProjectMember`, `Task`, `TaskAssignee`, `TaskDependency`, `TaskActivityLog` with an append-only repository exposing only `save` and `findByTaskIdOrderByCreatedAtAsc`, and `AlertDismissal` with a `(task_id, user_id)` unique constraint), implement stateless JWT auth (`POST /api/auth/login`, `GET /api/auth/me`), `@EnableMethodSecurity` + `@Component("projectGuard")`, structured JSON error handling via `@RestControllerAdvice`, and update `/docs` with incremental git commits per milestone.

### Output & Verification
- Generated `/backend` Spring Boot `3.4.5` Maven project with `application.yml` env-var config, 8 JPA entities + composite IDs, repositories, `JwtService`, `JwtAuthenticationFilter`, `SecurityConfig`, `ProjectGuard`, `AuthService`, `AuthController`, `GlobalExceptionHandler`, and 11 unit/security tests.
- Generated `/frontend` Vite + React 18 + TypeScript + Tailwind CSS setup with `src/lib/api.ts`.
- Initial docs (`schema.md`, `architecture.md`, `plan.md`, `ai-prompts.md`) committed incrementally.

### Manual Fixes & Audits
1. **Frontend `postcss` peer dependency conflict:** Initial `frontend/package.json` used `"postcss": "^10.4.21"`, which failed `npm install` against `autoprefixer@^10.4.20`. Corrected to `"postcss": "^8.4.49"`.
2. **Vite `ImportMeta.env` TypeScript error (`TS2339`):** Initial `tsc && vite build` failed on `import.meta.env.VITE_API_BASE_URL` in `src/lib/api.ts`. Added `frontend/src/vite-env.d.ts` (`/// <reference types="vite/client" />`), after which `npm run build` passed.
3. **Local toolchain resolution:** Resolved Microsoft OpenJDK 21 (`ms-21.0.12.1`) and IntelliJ's bundled Maven `3.9.16` explicitly for reproducible local builds.

---

## Phase 2 (Attempt 1 — Failed / Blocked): Oversized Multi-Milestone Prompt

### Incident Note
An initial attempt bundled 4 full backend milestones into a single large prompt (Projects + Dependencies + Task State Machine + Search/Bulk/CSV + Dashboard/Alerts + DataSeeder). Generating that volume of multi-file boilerplate in one turn exceeded output generation limits and failed before code could be emitted.

### Resolution
Decomposed Phase 2 into three focused, atomic service-level prompts — committing and verifying `mvn compile` + unit tests after each milestone:
1. **Phase 2A:** Projects, Membership Cascades & DFS Cycle Detection (`0b210c0`)
2. **Phase 2B:** Task State Machine, Sequential Keys & Append-Only Audit Timeline (`c5aac7c`)
3. **Phase 2C:** JPA Specification Search, `REQUIRES_NEW` Bulk Actions, CSV Export, Dashboard Analytics, Due-Date-Bound Alerts & `DataSeeder` (`9305389`, `d82c7a7`, `2bd84c7`)

---

## Phase 2A–2C: Atomic Backend Service Prompts

### Prompts Used
- **2A:** Implement `ProjectService`, `ProjectController` (create/edit/archive/restore, member add/remove with cascading `TaskAssignee` cleanup and `UNASSIGNED` logs), `TaskDependencyService`, `TaskDependencyController` (DFS cycle detection reporting `A -> B -> C -> A`), `UserService`, `UserController`, and unit tests.
- **2B:** Implement `TaskStateMachine` (`BACKLOG -> IN_PROGRESS -> IN_REVIEW -> DONE`, `BLOCKED` save/restore via `previousStatusBeforeBlock`, unfinished blocker guard before `DONE`, `completedAt` lifecycle), pessimistic-locked sequential `taskKey` allocation, `TaskActivityLogger`, `TaskService`, `TaskDtoMapper`, `TaskController`, and tests.
- **2C:** Implement `TaskSpecifications` + `TaskSearchService` (`GET /api/tasks`, `GET /api/tasks/my`, RFC 4180 CSV streaming), `BulkTaskService` + `BulkTaskItemProcessor` (`Propagation.REQUIRES_NEW`), `DashboardService` (KPIs, `byStatus`, `byAssignee`, 8-week completions), `AlertService` (`dismissedForDueDate` resurfacing), and idempotent `DataSeeder`.

### Manual Fixes & Audits
1. **Semantic `priority` sorting in `TaskSpecifications`:** String-stored enums (`LOW`, `MEDIUM`, `HIGH`, `URGENT`) sort alphabetically (`HIGH` before `LOW`) under plain `ORDER BY priority`. Added a Criteria `CASE` rank (`LOW=1..URGENT=4`) plus `NULLS LAST` handling for `dueDate` sorting.
2. **Per-task rollback isolation in `BulkTaskService`:** Introduced `BulkItemFailureException` carrying `taskKey` and `reason` out of `BulkTaskItemProcessor.processTask` so Spring's `REQUIRES_NEW` interceptor rolls back failed items cleanly without tainting sibling commits.
3. **Task deletion vs append-only log repository:** Verified `TaskService.deleteTask` clears dependent rows via scoped `EntityManager` JPQL while leaving `TaskActivityLogRepository` strictly narrowed to `Repository<TaskActivityLog, UUID>`.

---

## Phase 3: Incremental Frontend UI Prompts

### Prompts Used
Built the React + TypeScript UI incrementally across six focused commits (`7d25a10`, `f9333ee`, `4655691`, `3776582`, `a9998a0`, `b810324`):
1. App shell (`AppShell`), JWT `AuthContext`, `LoginPage`, and `AlertsDrawer` with due-date-bound dismissal.
2. `DashboardPage` with KPI cards, status distribution, member workload breakdown, and Recharts 8-week trend chart.
3. `ProjectsPage` and `ProjectDetailPage` with manager-only project creation/edit/archive/restore and member roster controls.
4. `AllTasksPage` with server-side search/filter/sort/pagination, multi-select bulk action bar, `BulkReportModal`, and CSV export download.
5. `MyTasksPage` cross-project personal queue.
6. `TaskDetailDrawer` offering only `task.allowedTransitions` status moves, blocker management, assignee selection, and immutable timeline + comments.

### Manual Fixes & Audits
- Verified `extractApiErrorMessage` surfaces structured `ApiErrorResponse` validation field errors and domain rule messages (e.g., circular dependency chains and unfinished blocker keys).
- Verified `frontend/src/lib/api.ts` clears expired JWTs and redirects to `/login` on `401` without triggering redirect loops during failed login attempts.

---

## Phase 4: Security Audit, Unit Test Hardening, Deployment Prep & Final Docs

### Prompt
Perform a final production audit (`User.passwordHash` `@JsonIgnore`, `SecurityConfig` CORS comma-separated/wildcard safety, `TaskStateMachine` & `ProjectService` verification), add `TaskStateMachineAndCycleTest.java` and run `mvn test`, add multi-stage `/backend/Dockerfile` + `/frontend/vercel.json`, and finalize all 5 `docs/*.md` files + `SUBMISSION.md`.

### Manual Fixes & Audits
1. **Added `@JsonIgnore` defense-in-depth:** Verified every controller returns DTO projections (`UserSummaryDto`, `ProjectMemberDto`, etc.) rather than entities, and added `@JsonIgnore` on `User.passwordHash` and `UserPrincipal.passwordHash` / `getPassword()`.
2. **Hardened `SecurityConfig` CORS origin handling:** Added safe branching in `corsConfigurationSource()` so exact comma-separated origins, wildcard subdomain patterns (`setAllowedOriginPatterns`), and `"*"` (`allowCredentials(false)`) never trigger Spring's wildcard + `allowCredentials(true)` startup conflict.
3. **Sandboxed Java 21 Mockito agent execution:** Running `mvn test` in a sandboxed macOS environment blocked ByteBuddy's external self-attach; passing `-DargLine="-javaagent:...byte-buddy-agent-1.15.11.jar"` allowed all 40 JUnit 5 tests (including `TaskStateMachineAndCycleTest`) to execute and pass cleanly.

---

## Phase 5: Post-Deployment QA, RBAC & Audit Hardening, and Warm Studio UI Refinements

### Prompts Used
1. **Production API & End-to-End RBAC Verification (`ab1b598`, `860fed8`, `c275177`, `4ed67c5`, `941ae20`):**
   - Configured the Vercel SPA production fallback API base URL (`https://pulsegrid-api-r4x1.onrender.com/api`) in `frontend/src/lib/api.ts`.
   - Audited `MANAGER` vs `MEMBER` permission boundaries end-to-end (`RoleAndWorkflowIntegrationTest`), granted managers full portfolio write/assignment access across projects and tasks without requiring explicit membership rows, exposed `GET /api/users` to authenticated callers (`@PreAuthorize("isAuthenticated()")`) for filter/assignee selectors, aligned manager/member UI controls with backend RBAC, and removed all hardcoded placeholders.
2. **Warm Studio Theme & Responsive Polish (`911e359`):**
   - Implemented `ThemeContext` (`light` / `dark` persisted via `pulsegrid-theme`) with warm ivory (`#FAF8F5`) / charcoal (`#161514`) semantic CSS variables and amber (`#D97706`) accents, `ThemeToggle`, a Show/Hide password eye toggle on `LoginPage`, and a responsive mobile/tablet sidebar drawer in `AppShell`.
3. **Audit Attribution, Manager-Only Reassignment/Due-Date Guards & Live Refresh (`67b7358`, `eb3214c`):**
   - Enforced `SecurityContextHolder`-resolved actor attribution (`UserPrincipal.resolveAuthenticatedUserId`), `@EntityGraph(attributePaths = "actor")` on `TaskActivityLogRepository`, and `actorName` on `TaskActivityLogDto`.
   - Restricted task reassignment and `dueDate` modifications exclusively to `MANAGER` in `TaskService.updateTask` and `BulkTaskService.executeBulk` (preserving domain `AccessDeniedException` messages in `GlobalExceptionHandler`), locked member reassignment/due-date controls in `TaskDetailDrawer` and bulk actions in `AllTasksPage`, and wired `notifyDashboardChanged()` / `notifyProjectsChanged()` / `notifyAlertsChanged()` for live metric updates.
4. **Alert Badge Synchronization & Login Card Simplification (`2a32ccd`, `97f64ca`):**
   - Synced the navbar bell badge in `AppShell` and header counters in `AlertsDrawer` strictly to the active undismissed overdue tasks returned by `GET /api/alerts`, ensuring opening the drawer never resets the count prematurely.
   - Simplified `LoginPage` to a clean centered single card (`max-w-md w-full`) on the warm canvas while preserving the top-right theme toggle, password eye toggle, and 1-click Demo Manager / Demo Member buttons.

### Manual Fixes & Audits
- Verified via `RoleAndWorkflowIntegrationTest` (`mvn test`) that `MEMBER` requests attempting to alter `dueDate` or `assigneeIds` receive `403 Forbidden` (`"Only managers can assign tasks or modify due dates"`), while `MANAGER` portfolio actions succeed without `ProjectMember` rows.
- Verified `npm run build` (`tsc && vite build`) in `/frontend` completes with zero TypeScript or bundle errors after all UI refinements.

---

## Phase 6: Team Roster Migration, `@`-Mentions, Time Tracking, Kanban Board, Saved Views & Keyboard Navigation

### Prompts Used
1. **Team Roster & Stale-Demo Safety (`951b79e`, `feat(auth)`):**
   - Replaced the seeded demo roster with Manager `Abhay Chauhan` (`abhay@pulsegrid.io`) and 5 project-scoped members (`Yash Gupta`, `Aditi Yadav`, `Aaditya Upadhyay`, `Vishu Srivastava`, `Snehil Saxena`), added `resetDemoDataset()` to `DataSeeder` so existing Render/Supabase databases holding obsolete demo rows reset cleanly in FK-safe order (`DataSeederIntegrationTest`), and updated `LoginPage` 1-click demo presets.
2. **Backend `@`-Mentions, Per-Task Time Tracking & Multi-Hop Cycle Test (`112fa3e`, `fb72db5`, `07c81c6`):**
   - Added `TaskCommentMention`, `CommentMentionParser`, mention fields on `TaskActivityLogDto` and `GET /api/alerts`, plus `GET /api/alerts/mentions` and `POST /api/alerts/mentions/{mentionId}/dismiss`.
   - Added `TaskTimeEntry`, `GET/POST /api/tasks/{taskId}/time-entries` guarded by `@projectGuard.canAccessTask`, `totalLoggedHours` on `TaskDto`, and immutable `"{userName} logged {hours}h"` audit entries.
   - Verified multi-hop DFS cycle detection (`A -> B -> C -> A`) in `RoleAndWorkflowIntegrationTest`.
3. **Frontend Kanban Board, Saved Filter Views, Keyboard Navigation, `@`-Mentions & Time Tracking (`4ba16aa`, `517837e`, `b623fa9`):**
   - Added `KanbanBoard` with List/Board toggle on `ProjectDetailPage` and `AllTasksPage` and optimistic drag-and-drop with immediate rollback + error banner on backend rejection.
   - Added user-scoped `localStorage` Saved Filter Views + 2 built-in smart presets (`"My Overdue"`, `"High Priority Open"`) on `AllTasksPage`, and global keyboard shortcuts (`/`, `g d`/`g p`/`g t`, `Escape`, `?` shortcuts modal) in `AppShell`.
   - Added `@`-mentions autocomplete, amber mention pills, unread mention cards in `AlertsDrawer` (with click-to-open-task and Dismiss), and Time Tracking form + history in `TaskDetailDrawer`.

### Manual Fixes & Audits
- Verified all 56 backend unit and integration tests pass via `mvn test` (`DataSeederIntegrationTest`, `RoleAndWorkflowIntegrationTest`, `CommentMentionParserTest`, etc.), and `npm run build` (`tsc && vite build`) succeeds with zero errors.
- Confirmed `TaskActivityLogger.logTimeLogged` emits `ActivityEventType.COMMENT` so existing PostgreSQL `task_activity_logs_event_type_check` constraints remain 100% compatible under `ddl-auto: update`.

---

## Phase 7: Manager-Driven Member Onboarding & HTML Welcome Email

### Prompts Used
1. **Backend Provisioning & Mail (`7289720`):**
   - Added `spring-boot-starter-mail` and optional `MAIL_HOST`/`MAIL_PORT`/`MAIL_USERNAME`/`MAIL_PASSWORD`/`APP_FRONTEND_URL` settings in `application.yml`.
   - Built `WelcomeEmailService` with an HTML credentials email and graceful `emailSent: false` fallback when SMTP is unconfigured or unreachable, plus `@PreAuthorize("hasRole('MANAGER')")` `POST /api/users` (`409` duplicate email, `403` member, `201` created) and `GET /api/users/team`.
2. **Frontend `/team` Directory & Add Member Modal (`abb6d2d`):**
   - Added a Manager-only **Team** sidebar route (`/team`, `TeamPage`) displaying member roles, assigned projects, and active task counts, plus an **Add Member** modal with password generator, Show/Hide toggle, email-sent confirmation, and **Copy Credentials** fallback.

### Manual Fixes & Audits
- Verified `WelcomeEmailServiceTest` (blank email config, Resend HTTPS API priority, configured SMTP HTML body, transient failure handling) and `RoleAndWorkflowIntegrationTest` (`62` backend tests passing via `mvn test`), and verified `npm run build` passes cleanly with zero TypeScript errors.

---

## Phase 8: Full Team Lifecycle (`PUT`/`DELETE`), Project Roster Sync & Resend HTTPS Delivery

### Prompts Used
1. **Backend Edit, Delete, Initial `projectIds` & Resend HTTPS Email (`fbefac1`):**
   - Extended `POST /api/users` with optional `projectIds`, added `PUT /api/users/{userId}` (synchronizing `project_members` with cascading task unassignment and `UNASSIGNED` logs, blocking self-demotion), and added `DELETE /api/users/{userId}` (blocking self-deletion, transferring owned projects, cleaning up memberships/assignments/mentions/time entries/dismissals, and re-attributing immutable `TaskActivityLog` actor references to the acting manager).
   - Updated `WelcomeEmailService` to check `RESEND_API_KEY` first (`POST https://api.resend.com/emails` via `RestClient`) before SMTP fallback.
2. **Frontend Add/Edit Member Project Checkboxes & Delete (`bb8addc`):**
   - Added **Assign to Projects** multi-select checkboxes in the Add Member modal and a full **Edit Member** modal (`Name`, `Role`, **Assigned Projects** checklist, and **Danger Zone — Delete Member** confirmation) on `TeamPage`.

### Manual Fixes & Audits
- Confirmed in `RoleAndWorkflowIntegrationTest` that re-attributing `TaskActivityLog.actor` via JPQL update before `userRepository.delete` preserves historical task timelines without `actor_id` foreign-key or `NOT NULL` constraint errors.

---

## Phase 9: Smart Invite Login Links & Final Documentation Sync

### Prompts Used
1. **Resend Default Sender Fix & Error Body Logging (`1707370`):**
   - Verified `RESEND_FROM_EMAIL` defaults to `PulseGrid <onboarding@resend.dev>` and logged Resend API non-2xx HTTP status + response bodies for fast debugging in Render logs.
2. **Smart `?email=` Welcome Login Links (`15b9444`):**
   - Updated `WelcomeEmailService.buildLoginUrl(email)` to append `?email=<urlEncodedEmail>`, added `AuthContext.clearSession()`, and updated `AppRoutes` + `LoginPage` so opening an invite link clears any mismatched cached session in `localStorage` instead of redirecting to `/dashboard` and pre-fills the login email input.
3. **Submission & Architecture Documentation Update:**
   - Updated `SUBMISSION.md`, `README.md`, `docs/architecture.md`, `docs/decisions.md`, `docs/schema.md`, and `docs/ai-prompts.md` with live URLs, the 6-member team roster, `/team` manager-driven onboarding design, Resend HTTPS + Copy Credentials fallback, Kanban/filter/mention/time-tracking behaviors, and verified `mvn test` (`63` tests) + `npm run build` checks.

### Manual Fixes & Audits
- Verified `clearSession()` clears `pulsegrid_jwt` without stripping `window.location.search` (`?email=...`), avoiding a redirect loop back to `/login` without the pre-filled email query parameter.
