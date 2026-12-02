# Architecture

## System Overview

PulseGrid runs as a decoupled React + TypeScript SPA backed by a stateless Spring Boot 3.4 REST API and PostgreSQL:

- **Frontend (`frontend/`):** React 19, Vite, Tailwind CSS (`https://frontend-gilt-tau-59.vercel.app`). Attaches JWT bearer tokens via Axios interceptors (`localStorage` key `pulsegrid_jwt`), handles light/dark theme persistence, and exposes List and Kanban Board task views, `localStorage`-persisted filter presets, and `/team` administration for `MANAGER` accounts.
- **Backend (`backend/`):** Java 21, Spring Boot 3.4.5, Spring Security (`STATELESS`), Spring Data JPA / Hibernate (`ddl-auto: update`) (`https://pulsegrid-api-r4x1.onrender.com`).
- **Database:** PostgreSQL 16 (production on Render; H2 PostgreSQL-mode test profile locally) with 10 relational tables, explicit join entities (`project_members`, `task_assignees`, `task_dependencies`), and an append-only `task_activity_logs` audit trail.

```
Browser (Vercel SPA)
  │ HTTPS + Authorization: Bearer <JWT>
  ▼
Spring Security FilterChain (JwtAuthenticationFilter -> @PreAuthorize -> @projectGuard)
  │
  ├── AuthController ──────────────► POST /api/auth/login, GET /api/auth/me
  ├── UserController (/team) ──────► Team list, create/edit/delete, project roster sync
  │     └── WelcomeEmailService ───► HTTPS Resend API (fallback: SMTP / manual copy card)
  ├── ProjectController ───────────► Project CRUD, member add/remove + task unassignment
  ├── TaskController ──────────────► Filterable search, status machine, blockers, @-mentions, time logs
  ├── AlertController ─────────────► Overdue task alerts + unread mention notifications
  ├── BulkTaskController ──────────► Manager-only multi-task reporting & CSV/HTML export
  └── DashboardController ─────────► Role-scoped completion charts & workload metrics
```

---

## Security & Access Control

1. **Authentication:** Passwords use BCrypt (`PasswordEncoder`). `JwtTokenProvider` validates signing keys on startup (failing fast outside local/test defaults) and stamps each user's UUID, email, and `Role` into stateless tokens. Unauthenticated self-registration does not exist; all accounts come from `DataSeeder` or Manager provisioning via `/team`.
2. **RBAC + Project Membership Isolation:**
   - `@PreAuthorize("hasRole('MANAGER')")` guards workspace-wide actions: `/team` provisioning (`POST/PUT/DELETE /api/users`), project creation/archival, member management, and bulk reporting.
   - `@projectGuard` (`ProjectGuard`) checks `project_members` membership before allowing `MEMBER` reads or writes on a project, task, dependency, comment, or time log (`403 Forbidden` otherwise).

---

## Core Domain Flows

### 1. Manager Onboarding, Membership Sync & Invite Links
- `Abhay Chauhan` creates teammates on `/team` (`POST /api/users`) with optional initial `projectIds` and edits/removes them via `PUT`/`DELETE /api/users/{userId}`.
- **Project sync:** Updating `projectIds` adds newly checked memberships (immediately surfacing the user in project task assignee dropdowns) and removes unchecked ones while automatically unassigning them from that project's tasks and recording `UNASSIGNED` audit events.
- **Safe deletion:** Deleting a user blocks self-deletion, transfers owned projects to the acting manager, removes memberships, task assignments, mentions, time entries, and dismissals, and updates `TaskActivityLog.actor` to the manager so historical timelines remain intact.
- **Email & `?email=` login link flow:** `WelcomeEmailService` calls Resend over HTTPS (`POST https://api.resend.com/emails`, defaulting sender to `PulseGrid <onboarding@resend.dev>`) to bypass Render's blocked SMTP ports (`587`/`465`), falling back to SMTP if configured. Errors or missing credentials never fail provisioning; the API returns `emailSent: false` and `/team` shows a one-time **Copy Credentials** panel. Email CTAs point to `/login?email=<urlEncodedEmail>`, and `AppRoutes` clears any mismatched cached JWT in `localStorage` on `/login` so invited users immediately see a pre-filled sign-in form.

### 2. Task State Machine, Blockers & Kanban Board
- **Transition graph:** `TaskStateMachine` allows `BACKLOG` → `{IN_PROGRESS, BLOCKED}`, `IN_PROGRESS` ↔ `IN_REVIEW`, `IN_REVIEW` → `DONE`, controlled reopen (`DONE` → `IN_PROGRESS`), and `BLOCKED` ↔ captured `previousStatusBeforeBlock`.
- **Blocker & cycle checks:** Moving into `DONE` fails (`409` / `400`) when any blocking prerequisite is not `DONE`. Adding a dependency in `TaskDependencyService` rejects self-dependencies, cross-project links, and cycles via iterative DFS across project edges.
- **Kanban Board UI:** Both `/projects/:id` and `/tasks` switch between List and 5-column Board views. Dropping a card triggers `PUT /api/tasks/{id}`; rejected transitions immediately snap the card back and surface the exact server error banner.

### 3. Collaboration, Time Logging & Alerts
- **`@`-Mentions:** `CommentMentionParser` resolves `@Full Name`, `@FirstName`, and `@email` tokens strictly against active project members (excluding the comment author), writes deduplicated `TaskCommentMention` rows, and attaches `{ userId, name }` metadata to comment responses.
- **Alerts Drawer:** `GET /api/alerts` merges deadline-based overdue task alerts (with per-user `alert_dismissals` keyed by task + due date so due-date extensions auto-resurface alerts) and unread `TaskCommentMention` rows cleanly inside the navbar alert bell.
- **Per-Task Time Tracking:** Project members record entries (`0.01` to `24.00` hours plus optional note) via `TaskDetailDrawer`. Totals badge onto list rows and Kanban cards, and each entry appends a `"{userName} logged {hours}h"` activity row.
- **Search & Keyboard Shortcuts:** `/tasks` combines multi-criteria filtering (`projectId`, `status`, `priority`, `assigneeId`, `overdueOnly`, `search`) with `"My Overdue"` and `"High Priority Open"` smart pills plus custom `localStorage` views per user. Global shortcuts (`/` search focus, `?` shortcut modal, `Esc` modal close) speed up navigation.
