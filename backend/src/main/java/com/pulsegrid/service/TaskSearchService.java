package com.pulsegrid.service;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.dto.common.PagedResponse;
import com.pulsegrid.dto.task.TaskDto;
import com.pulsegrid.dto.task.TaskFilterCriteria;
import com.pulsegrid.exception.DomainRuleException;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Provides database-level task search, personal task listings, and RFC 4180 CSV exports.
 */
@Service
@RequiredArgsConstructor
public class TaskSearchService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("dueDate", "priority", "updatedAt");
    private static final String CSV_HEADER = "Task Key,Project,Title,Status,Priority,Due Date,Assignees,Updated At";

    private final TaskRepository taskRepository;
    private final TaskDtoMapper taskDtoMapper;

    @Transactional(readOnly = true)
    public PagedResponse<TaskDto> searchTasks(
            TaskFilterCriteria filter,
            int page,
            int size,
            UserPrincipal principal
    ) {
        String resolvedSortBy = resolveSortBy(filter.sortBy());
        boolean ascending = resolveAscending(filter.sortDir());

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(normalizedPage, normalizedSize);

        Specification<Task> spec = TaskSpecifications.withFilter(filter, principal, resolvedSortBy, ascending);
        Page<Task> taskPage = taskRepository.findAll(spec, pageable);
        List<TaskDto> dtos = taskDtoMapper.toDtos(taskPage.getContent());

        return new PagedResponse<>(
                dtos,
                taskPage.getTotalElements(),
                taskPage.getTotalPages(),
                taskPage.getNumber(),
                taskPage.getSize()
        );
    }

    @Transactional(readOnly = true)
    public List<TaskDto> getMyTasks(UUID userId) {
        return taskDtoMapper.toDtos(taskRepository.findActiveTasksAssignedToUser(userId));
    }

    @Transactional(readOnly = true)
    public void writeTasksCsv(
            TaskFilterCriteria filter,
            UserPrincipal principal,
            OutputStream outputStream
    ) throws IOException {
        String resolvedSortBy = resolveSortBy(filter.sortBy());
        boolean ascending = resolveAscending(filter.sortDir());

        Specification<Task> spec = TaskSpecifications.withFilter(filter, principal, resolvedSortBy, ascending);
        List<TaskDto> tasks = taskDtoMapper.toDtos(taskRepository.findAll(spec));

        BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
        writer.write(CSV_HEADER);
        writer.newLine();

        for (TaskDto task : tasks) {
            String assignees = task.assignees().stream()
                    .map(UserSummaryDto::fullName)
                    .collect(Collectors.joining(", "));
            String row = String.join(",",
                    escapeCsv(task.taskKey()),
                    escapeCsv(task.projectName()),
                    escapeCsv(task.title()),
                    escapeCsv(task.status().name()),
                    escapeCsv(task.priority().name()),
                    escapeCsv(task.dueDate() != null ? task.dueDate().toString() : ""),
                    escapeCsv(assignees),
                    escapeCsv(task.updatedAt() != null ? task.updatedAt().toString() : "")
            );
            writer.write(row);
            writer.newLine();
        }
        writer.flush();
    }

    private String resolveSortBy(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "updatedAt";
        }
        String trimmed = sortBy.trim();
        if (!ALLOWED_SORT_FIELDS.contains(trimmed)) {
            throw new DomainRuleException("Unsupported sortBy field '" + trimmed + "'. Allowed: dueDate, priority, updatedAt.");
        }
        return trimmed;
    }

    private boolean resolveAscending(String sortDir) {
        if (sortDir == null || sortDir.isBlank()) {
            return false;
        }
        String normalized = sortDir.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "asc" -> true;
            case "desc" -> false;
            default -> throw new DomainRuleException("Unsupported sortDir '" + sortDir + "'. Allowed: asc, desc.");
        };
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuoting = value.contains(",")
                || value.contains("\"")
                || value.contains("\n")
                || value.contains("\r");
        if (!needsQuoting) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
