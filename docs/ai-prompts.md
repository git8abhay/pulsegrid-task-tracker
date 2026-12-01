# AI prompts

## Phase 1: Monorepo Scaffolding, Domain Schema, JWT Auth & RBAC

### Prompt
Scaffold the PulseGrid monorepo with a Spring Boot 3.x (Java 21, Maven, PostgreSQL, Lombok, jjwt 0.12.x) backend and Vite + React 18 + TypeScript + Tailwind CSS frontend (`lucide-react`, `axios`, `recharts`). Model all 8 domain entities (`User`, `Project`, `ProjectMember`, `Task`, `TaskAssignee`, `TaskDependency`, `TaskActivityLog` with an append-only repository exposing only `save` and `findByTaskIdOrderByCreatedAtAsc`, and `AlertDismissal` with a `(task_id, user_id)` unique constraint), implement stateless JWT auth (`POST /api/auth/login`, `GET /api/auth/me`), `@EnableMethodSecurity` + `@Component("projectGuard")`, structured JSON error handling via `@RestControllerAdvice`, and update `/docs` with incremental git commits per milestone.

### What you got
- Complete `/backend` Spring Boot `3.4.5` Maven project with `application.yml` env-var configuration, all 8 JPA entities, composite IDs, repositories, `JwtService`, `JwtAuthenticationFilter`, `SecurityConfig`, `ProjectGuard`, `AuthService`, `AuthController`, `GlobalExceptionHandler`, and 11 unit/security tests.
- Complete `/frontend` Vite + React 18 + TypeScript + Tailwind CSS setup with `Inter` & `JetBrains Mono` typography and Axios client (`src/lib/api.ts`).
- Initial technical documentation in `docs/schema.md`, `docs/architecture.md`, `docs/plan.md`, and `docs/ai-prompts.md`.

### What you corrected
1. **Frontend `postcss` peer dependency conflict:** The initial `frontend/package.json` specified `"postcss": "^10.4.21"`, which failed `npm install` because `autoprefixer@^10.4.20` requires `postcss@^8.1.0`. Corrected to `"postcss": "^8.4.49"`.
2. **Vite `ImportMeta.env` TypeScript error (`TS2339`):** Initial `tsc && vite build` failed on `import.meta.env.VITE_API_BASE_URL` in `src/lib/api.ts` because `vite/client` types were not referenced. Added `frontend/src/vite-env.d.ts` (`/// <reference types="vite/client" />`), after which `npm run build` passed.
3. **Local toolchain resolution:** `java`, `mvn`, `node`, and `npm` were not exposed on the default shell `PATH`, so builds were wired to the installed Microsoft OpenJDK 21 (`~/Library/Java/JavaVirtualMachines/ms-21.0.12.1/Contents/Home`), IntelliJ's bundled Maven `3.9.16`, and nvm Node `v24.21.0`.

---

## Phase 2 (Attempt 1 — Blocked): Monolithic 4-Milestone Backend Prompt

### Incident Note
An initial attempt bundled 4 backend milestones into a single large prompt (Projects + Dependencies + Task State Machine + Search/Bulk/CSV + Dashboard/Alerts + DataSeeder). Generating that much multi-file boilerplate in one turn triggered output generation / recitation blocking before code could be emitted.

### Resolution
We split the backend phase into smaller, focused single-domain prompts (Projects & Dependencies first, Task State Machine & Timeline second, then Search/Bulk/CSV + Dashboard/Alerts + Seeding & Docs), keeping each turn narrow and verifiable with `mvn clean compile` and unit tests before committing.

---

## Phase 2A: Project Lifecycle, Member Cascades & Dependency Cycle Detection (Milestone 1)

### Prompt
Implement project CRUD, archive/restore, membership management with cascading unassignment + `UNASSIGNED` audit logging on member removal, and directed task blocking dependencies with DFS cycle detection (`ProjectService`, `ProjectController`, `TaskDependencyService`, `TaskDependencyController`, `UserService`, `UserController`, and unit tests). Commit with `feat(projects): implement project lifecycle, member cascade unassignment, and DFS cycle detection`.

### What you got
- `ProjectService` and `ProjectController` (`/api/projects`, archive/restore, add/remove members with cascading `TaskAssignee` cleanup and `TaskActivityLog` entries).
- `TaskDependencyService` and `TaskDependencyController` (`/api/tasks/{taskId}/blockers`) enforcing same-project constraints, no self-blocking, and DFS cycle path reporting (`A -> B -> C -> A`).
- `UserService`, `UserController`, `ProjectServiceTest`, and `TaskDependencyServiceTest`.

### What you corrected
- Added `findActiveTasksAssignedToUser`, `findActiveTasksByProjectIds`, `findOverdueTasksInProjects`, and `findCompletedSinceInProjects` to `TaskRepository` early so downstream search, dashboard, and alert services could share clean queries.

---

## Phase 2B: Task State Machine, Sequential Keys & Append-Only Audit Timeline (Milestone 2)

### Prompt
Implement the task lifecycle state machine (`TaskStateMachine`: `BACKLOG -> IN_PROGRESS -> IN_REVIEW -> DONE`, `BLOCKED` save/restore via `previousStatusBeforeBlock`, unfinished blocker guard before `DONE`, `completedAt` lifecycle), sequential `taskKey` allocation under pessimistic project row lock, field-diffing audit logger (`TaskActivityLogger`), `TaskService`, `TaskDtoMapper`, `TaskController`, and tests. Commit with `feat(tasks): enforce task state machine and append-only audit timeline`.

### What you got
- Pure `TaskStateMachine` domain component with `getAllowedTransitions(...)` and `transition(...)` + `TaskStateMachineTest`.
- `TaskService` and `TaskController` (`/api/projects/{projectId}/tasks`, `/api/tasks/{taskId}`, `/timeline`, `/comments`) with `TaskActivityLogger` recording `CREATED`, `FIELD_CHANGED`, `STATUS_CHANGED`, `ASSIGNED`, `UNASSIGNED`, and `COMMENT` events.
- `TaskControllerTest` (`@WebMvcTest` with `ProjectGuard`) and `TaskServiceTest`.

### What you corrected
- Ensured `TaskService.deleteTask` explicitly clears `TaskDependency`, `TaskAssignee`, `AlertDismissal`, and `TaskActivityLog` via `EntityManager` JPQL while preserving `TaskActivityLogRepository` strictly append-only (`Repository<TaskActivityLog, UUID>`).

---

## Phase 2C: Search, Resilient Bulk Actions, CSV Export, Dashboard, Alerts & Seeding (Milestones 3, 4 & 5)

### Prompt
Implement JPA `Specification` search (`GET /api/tasks`, `GET /api/tasks/my`), `Propagation.REQUIRES_NEW` per-task bulk operations (`POST /api/tasks/bulk`), RFC 4180 CSV export (`GET /api/tasks/export.csv`), portfolio dashboard analytics (`GET /api/dashboard`), due-date-bound overdue alerts (`GET /api/alerts`, `POST /api/alerts/{taskId}/dismiss`), idempotent `DataSeeder`, and updated `docs/decisions.md` + `docs/ai-prompts.md`, committing each milestone separately.

### What you got
- `TaskSpecifications`, `TaskSearchService`, `BulkTaskService`, and `BulkTaskItemProcessor` (separate Spring bean so `REQUIRES_NEW` proxy isolation is never bypassed by self-invocation), plus `PagedResponse` and CSV streaming in `TaskController`.
- `DashboardService` + `DashboardController` (KPIs, `byStatus`, `byAssignee`, 8-week `weeklyCompletions` series) and `AlertService` + `AlertController` (`dismissedForDueDate`-bound dismissal and automatic resurfacing).
- `DataSeeder` (`CommandLineRunner` seeding 5 users, 4 projects including archived `LEG-MIG`, 22 tasks across all 5 statuses with blocked dependencies, overdue items, 8-week historical completions, and timeline comments) plus unit tests (`BulkTaskServiceTest`, `TaskSearchServiceTest`, `DashboardServiceTest`, `AlertServiceTest`, `DataSeederTest`).

### What you corrected
1. **Semantic `priority` sorting in `TaskSpecifications`:** String-stored `@Enumerated(EnumType.STRING)` priorities (`LOW`, `MEDIUM`, `HIGH`, `URGENT`) sort alphabetically (`HIGH < LOW < MEDIUM < URGENT`) under plain `ORDER BY priority`. Added a Criteria `CASE` rank mapping (`LOW=1..URGENT=4`) and `NULLS LAST` handling for `dueDate` sorting so both `GET /api/tasks` and `GET /api/tasks/export.csv` share accurate SQL ordering.
2. **Rollback preservation on per-task bulk failures:** Introduced `BulkItemFailureException` carrying `taskKey` and `reason` out of `BulkTaskItemProcessor.processTask` so Spring's `REQUIRES_NEW` transaction interceptor always rolls back failed items cleanly before `BulkTaskService` records the failure entry.
