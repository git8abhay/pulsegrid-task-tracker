# Plan

## How the Work Is Split Into Sessions

We structured delivery into incremental vertical phases so foundational invariants (schema integrity, RBAC, and audit immutability) are locked in before building feature workflows and UI views:

1. **Phase 1 — Foundation, Database Schema, Auth & RBAC (Completed):**
   - Milestone 1: Monorepo scaffolding (`/backend` Spring Boot 3.4.5 + Java 21, `/frontend` React 18 + TypeScript + Tailwind CSS, `.gitignore` verification).
   - Milestone 2: Full relational domain schema (8 JPA entities, composite keys, database indexes, and compile-time append-only `TaskActivityLogRepository`).
   - Milestone 3: Stateless JWT authentication (`JwtService`, `JwtAuthenticationFilter`, `SecurityConfig`), `AuthController` (`/api/auth/login`, `/api/auth/me`), `@EnableMethodSecurity` + `ProjectGuard` RBAC, and `GlobalExceptionHandler` + unit/security tests.
   - Milestone 4: Live documentation sync (`schema.md`, `architecture.md`, `plan.md`, `ai-prompts.md`).
2. **Phase 2 — Core Backend Services & REST APIs (Planned):**
   - Seed demo data (`MANAGER` and `MEMBER` accounts, sample projects, tasks, dependencies, activity logs).
   - Project & membership CRUD + archive/restore + cascading unassignment on member removal.
   - Task CRUD, sequential `taskKey` allocation, enforced lifecycle state transitions (`BACKLOG -> IN_PROGRESS -> IN_REVIEW -> DONE`, `BLOCKED` save/restore, blocker enforcement), server-side search/filter/sort/pagination (`Specification`), bulk update with per-task outcome reporting, CSV export, dashboard metrics, immutable timeline/comments, and overdue alert dismissal/resurfacing.
3. **Phase 3 — Frontend UI & End-to-End Integration (Planned):**
   - Login flow, role-aware navigation, overdue alert badge & popover, dashboard KPIs & Recharts charts, global task explorer with bulk action bar and CSV download, project views, and task detail drawer with legal-move-only controls and immutable activity timeline.
4. **Phase 4 — Deployment, End-to-End Verification & Submission Polish (Planned):**
   - Finalize `docs/decisions.md` and `SUBMISSION.md`, deploy DB + backend + frontend, verify live URLs.

---

## Build Order & Rationale

We built **database schema → stateless auth/RBAC → docs** first before any project/task controllers or frontend pages because:
- Requirement #1 (server-enforced RBAC) and Requirement #9 (uneditable/undeletable timeline) are structural constraints. Establishing `ProjectGuard` and restricting `TaskActivityLogRepository` to `Repository<TaskActivityLog, UUID>` early prevents accidentally exposing unsafe endpoints or `JpaRepository.delete*` methods later.
- Having `GlobalExceptionHandler` and `ApiErrorResponse` ready in Phase 1 guarantees every Phase 2 endpoint returns consistent JSON error shapes from day one.

---

## Estimated vs Actual (Phase 1)

| Milestone | Estimated Scope | Actual Outcome & Notes |
|---|---|---|
| M1: Monorepo Initialization | Scaffold Spring Boot 3.x + React 18/TS/Tailwind | Completed; fixed `postcss` version constraint (`^8.4.49`) and added `vite-env.d.ts` for `import.meta.env` typing. |
| M2: Domain Schema & Repositories | 8 JPA entities + 8 repositories | Completed cleanly; verified `mvn -o clean compile` across 24 source files. |
| M3: Stateless JWT & RBAC | JWT filter, `AuthController`, `ProjectGuard`, `GlobalExceptionHandler` | Completed + added 11 automated tests (`TaskActivityLogRepositoryTest`, `JwtServiceTest`, `ProjectGuardTest`, `AuthControllerSecurityTest`). |
| M4: Documentation Sync | Update `schema.md`, `architecture.md`, `plan.md`, `ai-prompts.md` | Completed alongside Phase 1 verification. |

---

## What Was Deferred / Cut in Phase 1

- **Project/Task business endpoints and data seeding:** Deliberately deferred to Phase 2 so Phase 1 stays tightly focused on verified schema, authentication, and RBAC primitives.
- **Flyway migrations:** Deferred in favor of `ddl-auto: update` during initial schema construction; tracked as a candidate hardening step once Phase 2 queries settle.
