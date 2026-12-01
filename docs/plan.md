# Plan

## How the Work Was Split Into Sessions

We delivered PulseGrid across four structured sessions, locking in structural invariants (schema constraints, append-only audit log, and server-side RBAC) before building business endpoints, the React UI, and deployment readiness:

1. **Session 1 — Phase 1: Foundation, Schema, Auth & RBAC (~2.5h):**
   - Monorepo initialization (`/backend` Spring Boot 3.4.5 + Java 21 + PostgreSQL + Lombok + `jjwt` 0.12.6; `/frontend` React 18 + TypeScript + Vite + Tailwind CSS + Recharts + Lucide).
   - Modeled all 8 JPA entities, composite keys, database indexes, and compile-time append-only `TaskActivityLogRepository`.
   - Implemented stateless JWT authentication (`JwtService`, `JwtAuthenticationFilter`, `SecurityConfig`), `AuthController` (`/api/auth/login`, `/api/auth/me`), `@EnableMethodSecurity` + `ProjectGuard` RBAC, `GlobalExceptionHandler`, and initial security/repository tests.
2. **Session 2 — Phase 2: Core Backend Services, Search/Bulk/CSV, Dashboard/Alerts & Seeding (~3.5h):**
   - Built `ProjectService` / `ProjectController` (lifecycle, archive/restore, member roster with cascading unassignment + `UNASSIGNED` audit logs) and `TaskDependencyService` / `TaskDependencyController` (DFS circular dependency detection).
   - Built `TaskStateMachine` (`BACKLOG -> IN_PROGRESS -> IN_REVIEW -> DONE`, `BLOCKED` save/restore via `previousStatusBeforeBlock`, unfinished blocker rejection, `completedAt`), pessimistic-locked sequential `taskKey` allocation, `TaskActivityLogger`, and `TaskService` / `TaskController`.
   - Built `TaskSpecifications` + `TaskSearchService` (`GET /api/tasks`, `GET /api/tasks/my`, RFC 4180 `GET /api/tasks/export.csv`), `BulkTaskService` + `BulkTaskItemProcessor` (`Propagation.REQUIRES_NEW` per-task isolation), `DashboardService`, `AlertService` (due-date-bound dismissal & resurfacing), and idempotent `DataSeeder` (5 users, 4 projects, 22 tasks).
3. **Session 3 — Phase 3: React TypeScript UI & End-to-End Integration (~3.0h):**
   - Built `AuthContext`, History API `RouterProvider`, `AppShell` navigation, `LoginPage` with demo quick-fill hints, and interactive `AlertsDrawer` with overdue badge counts.
   - Built `DashboardPage` (4 KPI cards, status breakdown, assignee workload table, Recharts 8-week completion trend), `ProjectsPage` + `ProjectDetailPage` (create/edit/archive/restore, member roster controls), `AllTasksPage` (server-side search/filter/sort/pagination, bulk action toolbar + `BulkReportModal`, CSV download), `MyTasksPage`, and `TaskDetailDrawer` (legal-move-only status buttons, blockers manager, immutable timeline + comment composer).
4. **Session 4 — Phase 4: Security Audit, Deployment Prep & Documentation Completion (~1.5h):**
   - Audited DTOs and entities (`@JsonIgnore` on `User.passwordHash` and `UserPrincipal`), hardened `SecurityConfig` CORS origin/wildcard handling, added `TaskStateMachineAndCycleTest` and security serialization/CORS tests (`40` backend tests passing).
   - Added multi-stage `/backend/Dockerfile` (`eclipse-temurin:21-jdk-alpine` -> `eclipse-temurin:21-jre-alpine`, `${PORT:-8080}`) and `/frontend/vercel.json` SPA rewrites.
   - Completed all 5 `docs/*.md` files and `SUBMISSION.md`.

---

## Build Order & Rationale

We built **database schema & audit constraints → stateless JWT & RBAC guards → domain services & state machine → React SPA → deployment & final audit** for three reasons:
- **Security & immutability cannot be bolted on later:** Defining `ProjectGuard` (`@PreAuthorize`) and restricting `TaskActivityLogRepository` to Spring Data `Repository<TaskActivityLog, UUID>` in Phase 1 ensured no unsafe endpoint or accidental `delete*`/`update*` log mutation could slip into Phase 2 services.
- **Uniform error contracts:** Establishing `GlobalExceptionHandler` and `ApiErrorResponse` early meant every domain rejection (`IllegalStateTransitionException`, `DomainRuleException`, validation errors) surfaced cleanly in both backend tests and frontend `extractApiErrorMessage` toasts.
- **Backend-first verification:** Having seeded realistic agency data and verified REST endpoints before building React pages eliminated mock-data drift and let each frontend view integrate directly with real server responses.

---

## Estimated vs Actual Time

| Phase | Estimated | Actual | Outcome & Notes |
|---|---|---|---|
| Phase 1: Foundation, Schema, Auth & RBAC | 2.5h | ~2.5h | Fixed `postcss` peer dependency (`^8.4.49`) and added `vite-env.d.ts` for `ImportMeta.env` typing. |
| Phase 2: Backend Services, Search, Bulk, Analytics & Seed | 4.0h | ~3.5h | Decomposed an oversized multi-milestone prompt into 3 focused commits; added semantic `CASE` priority sort in `TaskSpecifications`. |
| Phase 3: Frontend UI & Full Integration | 4.0h | ~3.0h | Built lightweight History API `RouterProvider` and integrated all 6 views + 2 drawers cleanly with `npm run build`. |
| Phase 4: Audit, Tests, Docker/Vercel & Docs | 1.5h | ~1.5h | Hardened `@JsonIgnore` & CORS, added `TaskStateMachineAndCycleTest` (40/40 tests passing), added Dockerfile + `vercel.json`, completed docs. |
| **Total** | **12.0h** | **~10.5h** | Delivered within the ~12h budget with all 10 required goals + DFS cycle detection stretch. |

---

## Stretch Features: Included vs Intentionally Cut

- **Included:**
  - **Transitive DFS circular dependency detection (`TaskDependencyService`):** Rejects multi-hop dependency cycles (`A -> B -> C -> A`) with the exact cycle path, beyond single-edge checks.
- **Intentionally Cut (to protect core quality within the 12h budget):**
  - Drag-and-drop Kanban board view (table/list + `TaskDetailDrawer` covers status progression without DnD edge cases).
  - Saved filter views, time tracking, @-mentions in comments, email digests for overdue work, per-project custom fields, cross-project activity feed, and keyboard-driven command palette.
