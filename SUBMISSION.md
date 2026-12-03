# PulseGrid — Submission Overview

PulseGrid is a multi-project delivery tracker built for agency teams. A workspace Manager owns projects, staffs members onto them, provisions new teammates, and tracks deadlines/loads; team members execute work inside their assigned projects through an explicit task state machine, blocker DAG, `@`-mention threads, and per-task time logs.

---

## Live Links

- **Frontend (Vercel):** https://frontend-gilt-tau-59.vercel.app
- **Backend API (Render):** https://pulsegrid-api-r4x1.onrender.com
- **Demo Video:** https://youtu.be/Z6VJ1uW-NHg or [Drive URL](https://drive.google.com/file/d/1j5IkOkbwSd4Affo57xQ_OfAYpS1K1iF0/view?usp=sharing)
- **Health Check:** https://pulsegrid-api-r4x1.onrender.com/api/health

*(Note: Render's free web tier sleeps after inactivity, so the first API request after an idle period can take ~30–50s to cold-start.)*

---

## Demo Accounts

All seeded users are idempotently provisioned by `DataSeeder` (with obsolete starter demo emails cleaned up automatically on startup):

| Name | Email | Password | Role | Seeded Scope |
|---|---|---|---|---|
| **Abhay Chauhan** | `abhay@pulsegrid.io` | `Manager@123` | `MANAGER` | All projects (`FIN-CORE`, `PLT-API`, `MKT-WEB`, `OPS-SEC`), `/team` provisioning, bulk reporting |
| **Yash Gupta** | `yash@pulsegrid.io` | `Member@123` | `MEMBER` | Assigned to `FIN-CORE` and `PLT-API` |
| **Aditi Yadav** | `aditi@pulsegrid.io` | `Member@123` | `MEMBER` | Assigned to `FIN-CORE` and `MKT-WEB` |
| **Aaditya Upadhyay** | `aaditya@pulsegrid.io` | `Member@123` | `MEMBER` | Assigned across `FIN-CORE`, `PLT-API`, and `MKT-WEB` |
| **Vishu Srivastava** | `vishu@pulsegrid.io` | `Member@123` | `MEMBER` | Assigned across `PLT-API`, `MKT-WEB`, and `OPS-SEC` |
| **Snehil Saxena** | `snehil@pulsegrid.io` | `Member@123` | `MEMBER` | Assigned to `FIN-CORE` and `OPS-SEC` (plus overdue test task verification) |

The `/login` screen provides one-click autofill buttons for `Abhay Chauhan` and `Yash Gupta`.

---

## Key Architecture & Engineering Choices

1. **Manager-Driven Onboarding (`/team`) Instead of Public Self-Signup**
   - Unauthenticated self-registration (`POST /api/auth/register`) was intentionally omitted so outside callers can neither bind/escalate to `MANAGER` nor create orphaned zero-project accounts.
   - `Abhay Chauhan` manages teammates directly from `/team` via `MANAGER`-gated endpoints:
     - `POST /api/users`: creates a user (with BCrypt password hash and optional initial `projectIds` memberships) and immediately attempts welcome email delivery.
     - `PUT /api/users/{userId}`: updates name/role (blocking self-demotion) and synchronizes `project_members` in both directions. Removing a user from a project automatically unassigns them from active tasks in that project and records `UNASSIGNED` rows in `TaskActivityLog`; newly added members become selectable in task assignee dropdowns right away.
     - `DELETE /api/users/{userId}`: prevents self-deletion, transfers owned projects to the acting manager, removes project memberships/task assignments/mentions/time entries/dismissals, and re-attributes immutable `TaskActivityLog` actor rows so audit history stays intact without FK errors.

2. **Resend HTTPS Email Delivery, Copy-Credentials Fallback & Smart Invite Links**
   - Render blocks outbound SMTP ports `587` and `465`, so `WelcomeEmailService` delivers HTML onboarding emails over HTTPS (`POST https://api.resend.com/emails`) using `RESEND_API_KEY` and `onboarding@resend.dev` as the default sender (with `JavaMailSender` SMTP retained as a local/custom-host fallback).
   - Resend's unverified sandbox tier restricts `onboarding@resend.dev` to verified account addresses unless a custom domain is verified. Non-2xx responses (logged with HTTP status and body) or missing keys never roll back user creation; `POST /api/users` returns `emailSent: false` with a diagnostic message, and `/team` renders a one-time **Copy Credentials** card so the manager can hand off login details directly.
   - Invite emails embed `/login?email=<urlEncodedEmail>`. When opened in a browser that already holds a cached JWT for a different user (for example, testing right after provisioning as `Abhay Chauhan`), `AppRoutes` clears the stale session instead of bouncing to `/dashboard` and pre-fills the login email field.

3. **Explicit State Machine, Multi-Hop Dependency Cycle Guard & Kanban Board**
   - `TaskStateMachine` validates every status change (`BACKLOG` ↔ `IN_PROGRESS` ↔ `IN_REVIEW` → `DONE`, plus `BLOCKED` capturing `previousStatusBeforeBlock`), rejects transitions into `DONE` if any prerequisite blocker is incomplete, and logs every change to an append-only `@Immutable` `TaskActivityLog`.
   - `TaskDependencyService` blocks self-links, cross-project dependencies, and cyclic graphs using iterative DFS across project task edges (covered for multi-hop `A -> B -> C -> A` cycles in `TaskStateMachineAndCycleTest`).
   - Both `/projects/:id` and `/tasks` toggle between List and a 5-column **Kanban Board** (`BACKLOG`, `IN_PROGRESS`, `IN_REVIEW`, `BLOCKED`, `DONE`). Invalid board drops revert immediately and display the backend error message.

4. **Collaboration & Productivity Extensions**
   - **`@`-Mentions (`TaskCommentMention`):** `CommentMentionParser` parses `@Full Name`, `@FirstName`, and `@email` tokens against active members of the task's project, deduplicates them (excluding the author), stores unread mention alerts surfaced in the topbar `AlertsDrawer`, and supports autocomplete + badge rendering in comments.
   - **Per-Task Time Tracking (`TaskTimeEntry`):** Project members can log `0.01–24.00` hours with notes inside `TaskDetailDrawer`, aggregated onto task cards/Kanban badges and recorded in the task timeline.
   - **Saved Filter Views & Keyboard Shortcuts:** `/tasks` persists named per-user filter presets in `localStorage` alongside `"My Overdue"` and `"High Priority Open"` smart pills; `/` focuses search, `?` opens the shortcut modal, and `Esc` closes active overlays.

---

## Verification

- **Backend (`cd backend && mvn test`):** **63** JUnit 5 / Spring Boot integration and unit tests passing (`0` failures, `0` errors), covering RBAC matrix rules, JWT fail-fast config, stale-demo seeding (`DataSeederIntegrationTest`), multi-hop cycle detection, `@`-mentions, time tracking, and Resend/SMTP `WelcomeEmailServiceTest`.
- **Frontend (`cd frontend && npm run build`):** `tsc && vite build` passes cleanly with zero TypeScript or Vite bundling errors.

---

## Documentation Index

- [README.md](file:///Users/yashgupta/Downloads/takehome-01-project-task-tracker/README.md) — Local setup, environment variables, and team credentials
- [docs/architecture.md](file:///Users/yashgupta/Downloads/takehome-01-project-task-tracker/docs/architecture.md) — Runtime topology, RBAC boundaries, and core request flows
- [docs/decisions.md](file:///Users/yashgupta/Downloads/takehome-01-project-task-tracker/docs/decisions.md) — Recorded architecture trade-offs and constraints
- [docs/schema.md](file:///Users/yashgupta/Downloads/takehome-01-project-task-tracker/docs/schema.md) — Relational tables, indexes, and invariants across all 10 tables
- [docs/ai-prompts.md](file:///Users/yashgupta/Downloads/takehome-01-project-task-tracker/docs/ai-prompts.md) — Implementation log and manual audits
