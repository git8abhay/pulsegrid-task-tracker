package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Project;
import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.dashboard.AssigneeWorkloadDto;
import com.pulsegrid.dto.dashboard.DashboardResponse;
import com.pulsegrid.dto.dashboard.WeeklyCompletionDto;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.ProjectRepository;
import com.pulsegrid.repository.TaskAssigneeRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Computes portfolio KPIs, status distribution, team workload, and 8-week completion trends
 * scoped to active projects visible to the authenticated caller.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final int WEEKS_IN_SERIES = 8;
    private static final DateTimeFormatter WEEK_LABEL_FORMAT =
            DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final TaskAssigneeRepository taskAssigneeRepository;

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(UserPrincipal principal) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate currentWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate currentWeekEnd = currentWeekStart.plusDays(6);
        Instant sevenDaysAgo = Instant.now().minus(7, ChronoUnit.DAYS);

        List<Project> visibleProjects = principal.getRole() == Role.MANAGER
                ? projectRepository.findByArchivedFalseOrderByUpdatedAtDesc()
                : projectRepository.findActiveProjectsByMemberId(principal.getId());

        Map<TaskStatus, Long> byStatus = emptyStatusMap();
        Map<LocalDate, Long> weeklyBuckets = initWeeklyBuckets(currentWeekStart);

        if (visibleProjects.isEmpty()) {
            return new DashboardResponse(
                    0L,
                    0L,
                    0L,
                    0L,
                    byStatus,
                    List.of(),
                    toWeeklySeries(weeklyBuckets)
            );
        }

        List<UUID> projectIds = visibleProjects.stream().map(Project::getId).toList();
        List<Task> tasks = taskRepository.findActiveTasksByProjectIds(projectIds);

        long openTasks = 0L;
        long overdueTasks = 0L;
        long dueThisWeek = 0L;
        long completedThisWeek = 0L;

        for (Task task : tasks) {
            TaskStatus status = task.getStatus();
            byStatus.merge(status, 1L, Long::sum);

            if (status != TaskStatus.DONE) {
                openTasks++;
                LocalDate dueDate = task.getDueDate();
                if (dueDate != null) {
                    if (dueDate.isBefore(today)) {
                        overdueTasks++;
                    }
                    if (!dueDate.isBefore(currentWeekStart) && !dueDate.isAfter(currentWeekEnd)) {
                        dueThisWeek++;
                    }
                }
            } else if (task.getCompletedAt() != null) {
                if (!task.getCompletedAt().isBefore(sevenDaysAgo)) {
                    completedThisWeek++;
                }
                LocalDate completedDate = LocalDate.ofInstant(task.getCompletedAt(), ZoneOffset.UTC);
                LocalDate completedWeekStart = completedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                if (weeklyBuckets.containsKey(completedWeekStart)) {
                    weeklyBuckets.merge(completedWeekStart, 1L, Long::sum);
                }
            }
        }

        List<AssigneeWorkloadDto> byAssignee = buildAssigneeWorkload(projectIds, tasks, today);

        return new DashboardResponse(
                openTasks,
                overdueTasks,
                dueThisWeek,
                completedThisWeek,
                byStatus,
                byAssignee,
                toWeeklySeries(weeklyBuckets)
        );
    }

    private List<AssigneeWorkloadDto> buildAssigneeWorkload(
            List<UUID> projectIds,
            List<Task> tasks,
            LocalDate today
    ) {
        Map<UUID, WorkloadAccumulator> accumulators = new LinkedHashMap<>();
        for (ProjectMember member : projectMemberRepository.findByProjectIdInWithUser(projectIds)) {
            User user = member.getUser();
            accumulators.putIfAbsent(user.getId(), new WorkloadAccumulator(user));
        }

        if (!tasks.isEmpty()) {
            List<UUID> taskIds = tasks.stream().map(Task::getId).toList();
            for (TaskAssignee assignment : taskAssigneeRepository.findByTaskIdInWithUser(taskIds)) {
                User user = assignment.getUser();
                Task task = assignment.getTask();
                WorkloadAccumulator acc = accumulators.computeIfAbsent(user.getId(), ignored -> new WorkloadAccumulator(user));
                acc.record(task, today);
            }
        }

        return accumulators.values().stream()
                .map(WorkloadAccumulator::toDto)
                .sorted(Comparator.comparingLong(AssigneeWorkloadDto::openCount).reversed()
                        .thenComparing(AssigneeWorkloadDto::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private Map<TaskStatus, Long> emptyStatusMap() {
        Map<TaskStatus, Long> map = new EnumMap<>(TaskStatus.class);
        for (TaskStatus status : TaskStatus.values()) {
            map.put(status, 0L);
        }
        return map;
    }

    private Map<LocalDate, Long> initWeeklyBuckets(LocalDate currentWeekStart) {
        Map<LocalDate, Long> buckets = new LinkedHashMap<>();
        for (int i = WEEKS_IN_SERIES - 1; i >= 0; i--) {
            buckets.put(currentWeekStart.minusWeeks(i), 0L);
        }
        return buckets;
    }

    private List<WeeklyCompletionDto> toWeeklySeries(Map<LocalDate, Long> buckets) {
        return buckets.entrySet().stream()
                .map(entry -> new WeeklyCompletionDto(
                        entry.getKey(),
                        WEEK_LABEL_FORMAT.format(entry.getKey()),
                        entry.getValue()
                ))
                .toList();
    }

    private static final class WorkloadAccumulator {
        private final UUID userId;
        private final String fullName;
        private final String email;
        private final String avatarColor;
        private long openCount;
        private long inProgressCount;
        private long overdueCount;
        private long completedCount;

        private WorkloadAccumulator(User user) {
            this.userId = user.getId();
            this.fullName = user.getFullName();
            this.email = user.getEmail();
            this.avatarColor = user.getAvatarColor();
        }

        private void record(Task task, LocalDate today) {
            if (task.getStatus() == TaskStatus.DONE) {
                completedCount++;
                return;
            }
            openCount++;
            if (task.getStatus() == TaskStatus.IN_PROGRESS) {
                inProgressCount++;
            }
            if (task.getDueDate() != null && task.getDueDate().isBefore(today)) {
                overdueCount++;
            }
        }

        private AssigneeWorkloadDto toDto() {
            return new AssigneeWorkloadDto(
                    userId,
                    fullName,
                    email,
                    avatarColor,
                    openCount,
                    inProgressCount,
                    overdueCount,
                    completedCount
            );
        }
    }
}
