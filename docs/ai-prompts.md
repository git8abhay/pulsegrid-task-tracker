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
