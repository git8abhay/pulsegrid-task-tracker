# Architecture

## Moving Pieces & Communication

PulseGrid is structured as a clean two-tier web application backed by a relational database:

1. **Frontend SPA (`/frontend` — React 18, TypeScript, Vite, Tailwind CSS):**
   - Renders the workspace shell, authentication flow, task/project views, bulk actions, and Recharts workload visualizations.
   - Communicates exclusively over HTTPS/JSON with the Spring Boot API via a centralized Axios client (`src/lib/api.ts`) that attaches `Authorization: Bearer <token>` from client storage.
2. **Backend REST API (`/backend` — Java 21, Spring Boot 3.4.5, Spring Security, Spring Data JPA):**
   - **Controllers (`controller/`):** Strictly handle HTTP routing, request DTO binding (`@Valid`), response status codes, and security annotations (`@PreAuthorize`).
   - **Services (`service/`):** Own all transactional boundaries (`@Transactional`), domain state transitions, audit logging, and persistence orchestration.
   - **Security Layer (`security/`):** Enforces stateless JWT authentication (`JwtService`, `JwtAuthenticationFilter`) and method-level RBAC (`SecurityConfig`, `ProjectGuard`).
   - **Global Error Handler (`exception/`):** Maps validation errors, domain rule violations, illegal state transitions, and access denials into uniform `ApiErrorResponse` JSON payloads.
3. **Database (PostgreSQL):**
   - Stores users, projects, memberships, tasks, assignees, dependencies, append-only activity logs, and overdue alert dismissals.
   - All schema constraints, indexes, and foreign keys are mapped via JPA entities (`domain/entity/`) with `spring.jpa.open-in-view: false`.

---

## Where Each Piece Runs

- **Local Development:**
  - Frontend Vite dev server on `http://localhost:5173`.
  - Backend Spring Boot embedded Tomcat on `http://localhost:8080`, configured via environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`).
  - PostgreSQL running locally on port `5432` (database `pulsegrid`).
- **Target Free-Tier Deployment:**
  - Frontend static bundle (`npm run build`) on **Vercel**.
  - Backend Spring Boot container/service on **Render**.
  - Managed PostgreSQL instance on **Supabase** (or Render Postgres), wired via environment variables.

---

## Representative Request Path (End-to-End)

### Example: Authenticated User Request (`GET /api/auth/me` or Guarded Project/Task Request)

1. The browser sends `GET /api/auth/me` with `Authorization: Bearer <jwt>` (preflighted via CORS against `CORS_ALLOWED_ORIGINS`).
2. `JwtAuthenticationFilter` (`OncePerRequestFilter`) extracts the bearer token, validates its HMAC-SHA256 signature and expiration via `JwtService`, extracts the `sub` UUID, and loads `UserPrincipal` through `CustomUserDetailsService.loadUserById`.
3. `SecurityContextHolder` is populated with `UserPrincipal` and `ROLE_MANAGER` or `ROLE_MEMBER`.
4. For project/task endpoints annotated with `@PreAuthorize("hasRole('MANAGER')")` or `@PreAuthorize("@projectGuard.canAccessProject(#projectId, authentication)")`, Spring's `MethodSecurityInterceptor` invokes `ProjectGuard` before entering the controller. If a `MEMBER` attempts to access a project they do not belong to, `AccessDeniedException` is thrown and formatted as HTTP `403 Forbidden` JSON (`ApiErrorResponse`).
5. Once authorized, the controller delegates to the `@Service` layer (`AuthService`), which executes inside a `@Transactional(readOnly = true)` boundary, queries the repository, maps to an immutable record DTO (`UserSummaryDto`), and returns HTTP `200 OK` JSON.

---

## What We Decided *Not* to Build (Phase 1 Scope)

- **Self-service public user registration (`POST /api/auth/register`):** PulseGrid is an internal agency tool where accounts and roles (`MANAGER` vs `MEMBER`) are provisioned/seeded rather than open to public sign-up.
- **Refresh token rotation / server-side session store:** Stateless short-lived JWTs (24h default) keep horizontal scaling and free-tier deployment simple without Redis or session tables.
- **WebSockets / real-time push:** Standard request/response REST endpoints + explicit UI refreshes avoid socket connection overhead on free-tier hosts that sleep when idle.
- **Flyway migration scripts (Phase 1):** Using `spring.jpa.hibernate.ddl-auto: ${DDL_AUTO:update}` during rapid Phase 1–2 schema iteration; Flyway can be introduced once schema columns stabilize.
