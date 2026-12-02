package com.pulsegrid.seed;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.ProjectMemberId;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskActivityLog;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.TaskDependencyId;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.ActivityEventType;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.repository.AlertDismissalRepository;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskActivityLogRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskCommentMentionRepository;
import com.pulsegrid.repository.TaskDependencyRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.repository.TaskTimeEntryRepository;
import com.pulsegrid.repository.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/**
 * Idempotent agency demo dataset initializer triggered on startup when the {@code users} table
 * is empty or still holds obsolete demo accounts from an earlier seed revision.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    static final List<String> STALE_DEMO_EMAILS = List.of(
            "manager@pulsegrid.io",
            "priya@pulsegrid.io",
            "rohan@pulsegrid.io",
            "neha@pulsegrid.io",
            "kabir@pulsegrid.io"
    );

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;
    private final TaskDependencyRepository taskDependencyRepository;
    private final TaskActivityLogRepository taskActivityLogRepository;
    private final TaskCommentMentionRepository taskCommentMentionRepository;
    private final TaskTimeEntryRepository taskTimeEntryRepository;
    private final AlertDismissalRepository alertDismissalRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityManager entityManager;

    @Override
    @Transactional
    public void run(String... args) {
        long existingUserCount = userRepository.count();
        if (existingUserCount > 0) {
            boolean hasStaleDemoUsers = STALE_DEMO_EMAILS.stream()
                    .anyMatch(userRepository::existsByEmailIgnoreCase);
            if (!hasStaleDemoUsers) {
                return;
            }
            log.info("Detected obsolete demo seed users; resetting demo dataset before re-seeding team roster...");
            resetDemoDataset();
        }

        log.info("Seeding initial PulseGrid agency dataset...");

        User abhay = saveUser("abhay@pulsegrid.io", "Manager@123", "Abhay Chauhan", Role.MANAGER, "#4F46E5");
        User yash = saveUser("yash@pulsegrid.io", "Member@123", "Yash Gupta", Role.MEMBER, "#0D9488");
        User aditi = saveUser("aditi@pulsegrid.io", "Member@123", "Aditi Yadav", Role.MEMBER, "#E11D48");
        User aaditya = saveUser("aaditya@pulsegrid.io", "Member@123", "Aaditya Upadhyay", Role.MEMBER, "#D97706");
        User vishu = saveUser("vishu@pulsegrid.io", "Member@123", "Vishu Srivastava", Role.MEMBER, "#2563EB");
        User snehil = saveUser("snehil@pulsegrid.io", "Member@123", "Snehil Saxena", Role.MEMBER, "#7C3AED");

        Project finCore = saveProject(
                "FIN-CORE",
                "FinTech Core Ledger",
                "Multi-currency settlement engine, reconciliation webhooks, and compliance audit exports.",
                abhay,
                false,
                7
        );
        addMembers(finCore, abhay, yash, aditi, aaditya, snehil);

        Project zepLog = saveProject(
                "ZEP-LOG",
                "Fleet Dispatch Portal",
                "Real-time route telemetry, driver shift handoffs, and dispatch SLA alerting.",
                abhay,
                false,
                6
        );
        addMembers(zepLog, abhay, aaditya, vishu, snehil);

        Project medSync = saveProject(
                "MED-SYNC",
                "Clinic Appointment Engine",
                "HL7-ready patient scheduling, SMS reminders, and provider calendar sync.",
                abhay,
                false,
                6
        );
        addMembers(medSync, abhay, yash, aditi, vishu);

        Project legMig = saveProject(
                "LEG-MIG",
                "Legacy ERP Migration",
                "Decommissioned Phase-1 batch ETL migration from on-prem Oracle to PostgreSQL.",
                abhay,
                true,
                3
        );
        addMembers(legMig, abhay, yash, aaditya);

        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate weekEnd = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusDays(6);

        // --- FIN-CORE tasks ---
        Task fin1 = saveTask(finCore, "FIN-CORE-1",
                "Implement double-entry ledger journal schema",
                "Create immutable debit/credit postings table with currency scale constraints.",
                TaskStatus.DONE, null, TaskPriority.HIGH,
                today.minusDays(40), now.minus(45, ChronoUnit.DAYS), now.minus(42, ChronoUnit.DAYS));
        assign(fin1, yash);
        seedCompletedTimeline(fin1, abhay, yash, now.minus(45, ChronoUnit.DAYS), now.minus(42, ChronoUnit.DAYS),
                "Verified zero-sum balance check across multi-leg settlements.");

        Task fin2 = saveTask(finCore, "FIN-CORE-2",
                "Verify HMAC-SHA256 webhook signature validator",
                "Reject replayed settlement callbacks older than 300 seconds.",
                TaskStatus.DONE, null, TaskPriority.URGENT,
                today.minusDays(26), now.minus(31, ChronoUnit.DAYS), now.minus(28, ChronoUnit.DAYS));
        assign(fin2, aaditya);
        seedCompletedTimeline(fin2, abhay, aaditya, now.minus(31, ChronoUnit.DAYS), now.minus(28, ChronoUnit.DAYS),
                "Constant-time signature comparison deployed and verified in staging.");

        Task fin3 = saveTask(finCore, "FIN-CORE-3",
                "Add idempotency key deduplication on settlement API",
                "Prevent duplicate ledger postings when client payment gateways retry requests.",
                TaskStatus.DONE, null, TaskPriority.MEDIUM,
                today.minusDays(1), now.minus(6, ChronoUnit.DAYS), now.minus(2, ChronoUnit.DAYS));
        assign(fin3, yash, aditi);
        seedCompletedTimeline(fin3, abhay, yash, now.minus(6, ChronoUnit.DAYS), now.minus(2, ChronoUnit.DAYS),
                "Load-tested 500 concurrent retries with zero duplicate journal rows.");

        Task fin4 = saveTask(finCore, "FIN-CORE-4",
                "Reconcile multi-currency FX rounding variance",
                "Investigate 1-cent residual discrepancy on EUR-to-INR batch settlements.",
                TaskStatus.IN_PROGRESS, null, TaskPriority.URGENT,
                today.minusDays(3), now.minus(8, ChronoUnit.DAYS), null);
        assign(fin4, yash, abhay);
        seedActiveTimeline(fin4, abhay, yash, now.minus(8, ChronoUnit.DAYS),
                "Isolated rounding drift to intermediate BigDecimal scale=2 truncation; switching to HALF_EVEN at scale=6.");

        Task fin5 = saveTask(finCore, "FIN-CORE-5",
                "Publish automated daily settlement CSV report",
                "Generate signed S3 export for finance ops after FX reconciliation stabilizes.",
                TaskStatus.BLOCKED, TaskStatus.IN_REVIEW, TaskPriority.HIGH,
                today.minusDays(1), now.minus(7, ChronoUnit.DAYS), null);
        assign(fin5, aditi);
        addBlocker(fin5, fin4);
        seedBlockedTimeline(fin5, abhay, aditi, fin4, "IN_REVIEW", now.minus(7, ChronoUnit.DAYS),
                "Held in BLOCKED until FIN-CORE-4 FX rounding fix lands in main.");

        Task fin6 = saveTask(finCore, "FIN-CORE-6",
                "Configure Stripe SEPA payout retry backoff",
                "Implement exponential retry schedule with dead-letter notification.",
                TaskStatus.IN_REVIEW, null, TaskPriority.HIGH,
                weekEnd, now.minus(5, ChronoUnit.DAYS), null);
        assign(fin6, snehil);
        seedActiveTimeline(fin6, abhay, snehil, now.minus(5, ChronoUnit.DAYS),
                "PR #142 open with WireMock timeout coverage; awaiting Abhay's review.");

        Task fin7 = saveTask(finCore, "FIN-CORE-7",
                "Build treasury balance anomaly alert rule",
                "Trigger Slack webhook when intraday net outflow exceeds 15% rolling baseline.",
                TaskStatus.BACKLOG, null, TaskPriority.MEDIUM,
                today.plusDays(10), now.minus(3, ChronoUnit.DAYS), null);
        assign(fin7, aaditya);
        seedCreatedTimeline(fin7, abhay, aaditya, now.minus(3, ChronoUnit.DAYS));

        // --- ZEP-LOG tasks ---
        Task zep1 = saveTask(zepLog, "ZEP-LOG-1",
                "Ingest GPS telemetry stream from fleet OBD-II gateways",
                "Normalize 10-second coordinate pings and filter invalid odometer spikes.",
                TaskStatus.DONE, null, TaskPriority.HIGH,
                today.minusDays(47), now.minus(52, ChronoUnit.DAYS), now.minus(49, ChronoUnit.DAYS));
        assign(zep1, vishu);
        seedCompletedTimeline(zep1, abhay, vishu, now.minus(52, ChronoUnit.DAYS), now.minus(49, ChronoUnit.DAYS),
                "Throughput benchmark steady at 4k pings/sec.");

        Task zep2 = saveTask(zepLog, "ZEP-LOG-2",
                "Implement driver shift handoff QR verification",
                "Require dual scan confirmation before transferring cold-chain custody.",
                TaskStatus.DONE, null, TaskPriority.MEDIUM,
                today.minusDays(19), now.minus(24, ChronoUnit.DAYS), now.minus(21, ChronoUnit.DAYS));
        assign(zep2, aaditya);
        seedCompletedTimeline(zep2, abhay, aaditya, now.minus(24, ChronoUnit.DAYS), now.minus(21, ChronoUnit.DAYS),
                "Signed off by fleet operations lead.");

        Task zep3 = saveTask(zepLog, "ZEP-LOG-3",
                "Add geofence breach SLA threshold evaluator",
                "Emit dispatch exception when dock arrival slips past 20-minute window.",
                TaskStatus.DONE, null, TaskPriority.HIGH,
                today.minusDays(6), now.minus(12, ChronoUnit.DAYS), now.minus(8, ChronoUnit.DAYS));
        assign(zep3, vishu, snehil);
        seedCompletedTimeline(zep3, abhay, vishu, now.minus(12, ChronoUnit.DAYS), now.minus(8, ChronoUnit.DAYS),
                "Merged after fixing boundary check on UTC midnight crossings.");

        Task zep4 = saveTask(zepLog, "ZEP-LOG-4",
                "Fix WebSocket reconnect storm on dead-zone tunnels",
                "Add jittered backoff to mobile telemetry client after cellular drop.",
                TaskStatus.IN_PROGRESS, null, TaskPriority.URGENT,
                today.minusDays(4), now.minus(9, ChronoUnit.DAYS), null);
        assign(zep4, aaditya);
        seedActiveTimeline(zep4, abhay, aaditya, now.minus(9, ChronoUnit.DAYS),
                "Reproduced connection burst locally; testing randomized 2s-30s backoff.");

        Task zep5 = saveTask(zepLog, "ZEP-LOG-5",
                "Roll out live ETA recalculation banner on dispatcher console",
                "Display revised arrival window once tunnel reconnect jitter is stabilized.",
                TaskStatus.BLOCKED, TaskStatus.IN_PROGRESS, TaskPriority.HIGH,
                weekEnd, now.minus(6, ChronoUnit.DAYS), null);
        assign(zep5, snehil);
        addBlocker(zep5, zep4);
        seedBlockedTimeline(zep5, abhay, snehil, zep4, "IN_PROGRESS", now.minus(6, ChronoUnit.DAYS),
                "Waiting on ZEP-LOG-4 telemetry stability before enabling live ETA banner.");

        Task zep6 = saveTask(zepLog, "ZEP-LOG-6",
                "Export monthly carrier detention hours summary",
                "Aggregate dock wait time per carrier hub for billing reconciliation.",
                TaskStatus.BACKLOG, null, TaskPriority.LOW,
                today.plusDays(14), now.minus(2, ChronoUnit.DAYS), null);
        assign(zep6, vishu);
        seedCreatedTimeline(zep6, abhay, vishu, now.minus(2, ChronoUnit.DAYS));

        // --- MED-SYNC tasks ---
        Task med1 = saveTask(medSync, "MED-SYNC-1",
                "Design HL7 FHIR slot availability adapter",
                "Map external EHR practitioner schedules into normalized appointment slots.",
                TaskStatus.DONE, null, TaskPriority.HIGH,
                today.minusDays(33), now.minus(38, ChronoUnit.DAYS), now.minus(35, ChronoUnit.DAYS));
        assign(med1, aditi);
        seedCompletedTimeline(med1, abhay, aditi, now.minus(38, ChronoUnit.DAYS), now.minus(35, ChronoUnit.DAYS),
                "Validated against sandbox Epic FHIR R4 endpoint.");

        Task med2 = saveTask(medSync, "MED-SYNC-2",
                "Build patient consent SMS opt-in webhook handler",
                "Persist STOP/START SMS preferences with immutable audit timestamp.",
                TaskStatus.DONE, null, TaskPriority.MEDIUM,
                today.minusDays(12), now.minus(17, ChronoUnit.DAYS), now.minus(14, ChronoUnit.DAYS));
        assign(med2, yash);
        seedCompletedTimeline(med2, abhay, yash, now.minus(17, ChronoUnit.DAYS), now.minus(14, ChronoUnit.DAYS),
                "HIPAA compliance checklist verified.");

        Task med3 = saveTask(medSync, "MED-SYNC-3",
                "Enforce double-booking lock on practitioner calendar",
                "Use pessimistic row lock on slot reservation to eliminate race conditions.",
                TaskStatus.DONE, null, TaskPriority.MEDIUM,
                today.minusDays(2), now.minus(7, ChronoUnit.DAYS), now.minus(4, ChronoUnit.DAYS));
        assign(med3, vishu);
        seedCompletedTimeline(med3, abhay, vishu, now.minus(7, ChronoUnit.DAYS), now.minus(4, ChronoUnit.DAYS),
                "Parallel booking stress test passed 100/100 runs.");

        Task med4 = saveTask(medSync, "MED-SYNC-4",
                "Patch timezone DST drift on recurring clinic slots",
                "Preserve clinic wall-clock time across spring/fall daylight transitions.",
                TaskStatus.IN_REVIEW, null, TaskPriority.URGENT,
                today.minusDays(2), now.minus(6, ChronoUnit.DAYS), null);
        assign(med4, yash, vishu);
        seedActiveTimeline(med4, abhay, yash, now.minus(6, ChronoUnit.DAYS),
                "Switched recurrence expansion to ZoneId instead of fixed UTC offset; awaiting final QA.");

        Task med5 = saveTask(medSync, "MED-SYNC-5",
                "Add automated 24-hour pre-visit SMS reminder job",
                "Queue reminders for confirmed appointments respecting patient opt-out flags.",
                TaskStatus.IN_PROGRESS, null, TaskPriority.HIGH,
                today, now.minus(4, ChronoUnit.DAYS), null);
        assign(med5, aditi);
        seedActiveTimeline(med5, abhay, aditi, now.minus(4, ChronoUnit.DAYS),
                "Twilio template approved; wiring idempotent dispatch window.");

        Task med6 = saveTask(medSync, "MED-SYNC-6",
                "Enable multi-location provider roster sync",
                "Allow clinicians to float across downtown and suburban clinic schedules.",
                TaskStatus.BLOCKED, TaskStatus.IN_REVIEW, TaskPriority.MEDIUM,
                today.plusDays(7), now.minus(5, ChronoUnit.DAYS), null);
        assign(med6, yash);
        addBlocker(med6, med5);
        seedBlockedTimeline(med6, abhay, yash, med5, "IN_REVIEW", now.minus(5, ChronoUnit.DAYS),
                "Blocked until MED-SYNC-5 reminder routing supports multi-site clinic IDs.");

        // --- LEG-MIG (archived) tasks ---
        Task leg1 = saveTask(legMig, "LEG-MIG-1",
                "Migrate legacy Oracle chart-of-accounts snapshot",
                "One-time ETL backfill into archived accounting tables.",
                TaskStatus.DONE, null, TaskPriority.HIGH,
                today.minusDays(65), now.minus(70, ChronoUnit.DAYS), now.minus(60, ChronoUnit.DAYS));
        assign(leg1, yash);
        seedCreatedTimeline(leg1, abhay, yash, now.minus(70, ChronoUnit.DAYS));

        Task leg2 = saveTask(legMig, "LEG-MIG-2",
                "Validate row-count parity across archived invoices",
                "Compare checksum totals between Oracle export and Postgres target.",
                TaskStatus.DONE, null, TaskPriority.MEDIUM,
                today.minusDays(58), now.minus(63, ChronoUnit.DAYS), now.minus(55, ChronoUnit.DAYS));
        assign(leg2, aaditya);
        seedCreatedTimeline(leg2, abhay, aaditya, now.minus(63, ChronoUnit.DAYS));

        Task leg3 = saveTask(legMig, "LEG-MIG-3",
                "Decommission read-only Oracle staging replica",
                "Retained for historical reference after project archival.",
                TaskStatus.BACKLOG, null, TaskPriority.LOW,
                today.minusDays(10), now.minus(50, ChronoUnit.DAYS), null);
        assign(leg3, yash);
        seedCreatedTimeline(leg3, abhay, yash, now.minus(50, ChronoUnit.DAYS));

        log.info("Seeded 6 users, 4 projects, and 22 tasks successfully.");
    }

    private void resetDemoDataset() {
        alertDismissalRepository.deleteAllInBatch();
        taskCommentMentionRepository.deleteAllInBatch();
        taskTimeEntryRepository.deleteAllInBatch();
        entityManager.createQuery("delete from TaskActivityLog").executeUpdate();
        taskDependencyRepository.deleteAllInBatch();
        taskAssigneeRepository.deleteAllInBatch();
        taskRepository.deleteAllInBatch();
        projectMemberRepository.deleteAllInBatch();
        projectRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        entityManager.flush();
        entityManager.clear();
    }

    private User saveUser(String email, String rawPassword, String fullName, Role role, String avatarColor) {
        return userRepository.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .fullName(fullName)
                .role(role)
                .avatarColor(avatarColor)
                .build());
    }

    private Project saveProject(
            String key,
            String name,
            String description,
            User owner,
            boolean archived,
            int taskSequence
    ) {
        return projectRepository.save(Project.builder()
                .projectKey(key)
                .name(name)
                .description(description)
                .owner(owner)
                .archived(archived)
                .taskSequence(taskSequence)
                .build());
    }

    private void addMembers(Project project, User... members) {
        for (User member : members) {
            projectMemberRepository.save(ProjectMember.builder()
                    .id(new ProjectMemberId(project.getId(), member.getId()))
                    .project(project)
                    .user(member)
                    .build());
        }
    }

    private Task saveTask(
            Project project,
            String taskKey,
            String title,
            String description,
            TaskStatus status,
            TaskStatus previousStatusBeforeBlock,
            TaskPriority priority,
            LocalDate dueDate,
            Instant createdAt,
            Instant completedAt
    ) {
        return taskRepository.save(Task.builder()
                .taskKey(taskKey)
                .project(project)
                .title(title)
                .description(description)
                .status(status)
                .previousStatusBeforeBlock(previousStatusBeforeBlock)
                .priority(priority)
                .dueDate(dueDate)
                .createdAt(createdAt)
                .completedAt(completedAt)
                .build());
    }

    private void assign(Task task, User... assignees) {
        for (User user : assignees) {
            taskAssigneeRepository.save(TaskAssignee.builder()
                    .id(new TaskAssigneeId(task.getId(), user.getId()))
                    .task(task)
                    .user(user)
                    .build());
        }
    }

    private void addBlocker(Task task, Task blockingTask) {
        taskDependencyRepository.save(TaskDependency.builder()
                .id(new TaskDependencyId(task.getId(), blockingTask.getId()))
                .task(task)
                .blockingTask(blockingTask)
                .build());
    }

    private void seedCreatedTimeline(Task task, User creator, User assignee, Instant createdAt) {
        logEntry(task, creator, ActivityEventType.CREATED, null, null, task.getTitle(), null, createdAt);
        logEntry(task, creator, ActivityEventType.ASSIGNED, "assignees", null, assignee.getFullName(), null,
                createdAt.plus(5, ChronoUnit.MINUTES));
    }

    private void seedActiveTimeline(Task task, User manager, User assignee, Instant startAt, String comment) {
        seedCreatedTimeline(task, manager, assignee, startAt);
        logEntry(task, assignee, ActivityEventType.STATUS_CHANGED, "status", "BACKLOG", "IN_PROGRESS", null,
                startAt.plus(4, ChronoUnit.HOURS));
        if (task.getStatus() == TaskStatus.IN_REVIEW) {
            logEntry(task, assignee, ActivityEventType.STATUS_CHANGED, "status", "IN_PROGRESS", "IN_REVIEW", null,
                    startAt.plus(2, ChronoUnit.DAYS));
        }
        logEntry(task, assignee, ActivityEventType.COMMENT, null, null, null, comment,
                startAt.plus(2, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS));
    }

    private void seedBlockedTimeline(
            Task task,
            User manager,
            User assignee,
            Task blocker,
            String priorStatus,
            Instant startAt,
            String comment
    ) {
        seedCreatedTimeline(task, manager, assignee, startAt);
        logEntry(task, assignee, ActivityEventType.STATUS_CHANGED, "status", "BACKLOG", "IN_PROGRESS", null,
                startAt.plus(3, ChronoUnit.HOURS));
        if ("IN_REVIEW".equals(priorStatus)) {
            logEntry(task, assignee, ActivityEventType.STATUS_CHANGED, "status", "IN_PROGRESS", "IN_REVIEW", null,
                    startAt.plus(1, ChronoUnit.DAYS));
        }
        logEntry(task, manager, ActivityEventType.BLOCKER_ADDED, "blockers", null, blocker.getTaskKey(), null,
                startAt.plus(1, ChronoUnit.DAYS).plus(1, ChronoUnit.HOURS));
        logEntry(task, assignee, ActivityEventType.STATUS_CHANGED, "status", priorStatus, "BLOCKED", null,
                startAt.plus(1, ChronoUnit.DAYS).plus(2, ChronoUnit.HOURS));
        logEntry(task, assignee, ActivityEventType.COMMENT, null, null, null, comment,
                startAt.plus(1, ChronoUnit.DAYS).plus(3, ChronoUnit.HOURS));
    }

    private void seedCompletedTimeline(
            Task task,
            User manager,
            User assignee,
            Instant startAt,
            Instant completedAt,
            String comment
    ) {
        seedCreatedTimeline(task, manager, assignee, startAt);
        logEntry(task, assignee, ActivityEventType.STATUS_CHANGED, "status", "BACKLOG", "IN_PROGRESS", null,
                startAt.plus(2, ChronoUnit.HOURS));
        logEntry(task, assignee, ActivityEventType.STATUS_CHANGED, "status", "IN_PROGRESS", "IN_REVIEW", null,
                completedAt.minus(6, ChronoUnit.HOURS));
        logEntry(task, manager, ActivityEventType.STATUS_CHANGED, "status", "IN_REVIEW", "DONE", null, completedAt);
        logEntry(task, assignee, ActivityEventType.COMMENT, null, null, null, comment,
                completedAt.plus(10, ChronoUnit.MINUTES));
    }

    private void logEntry(
            Task task,
            User actor,
            ActivityEventType eventType,
            String fieldName,
            String oldValue,
            String newValue,
            String commentText,
            Instant createdAt
    ) {
        taskActivityLogRepository.save(TaskActivityLog.builder()
                .task(task)
                .actor(actor)
                .eventType(eventType)
                .fieldName(fieldName)
                .oldValue(oldValue)
                .newValue(newValue)
                .commentText(commentText)
                .createdAt(createdAt)
                .build());
    }
}
