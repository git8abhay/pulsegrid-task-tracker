package com.pulsegrid.service;

import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.domain.enums.TaskPriority;
import com.pulsegrid.domain.enums.TaskStatus;
import com.pulsegrid.dto.task.TaskFilterCriteria;
import com.pulsegrid.security.UserPrincipal;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds composable JPA {@link Specification} predicates and ordering rules for database-level
 * task filtering, visibility scoping, and sorting.
 */
public final class TaskSpecifications {

    private TaskSpecifications() {
    }

    public static Specification<Task> withFilter(
            TaskFilterCriteria filter,
            UserPrincipal principal,
            String resolvedSortBy,
            boolean ascending
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Visibility scoping: Managers see all non-archived projects unless explicitly filtered;
            // Members see only active projects they belong to.
            if (principal.getRole() == Role.MANAGER) {
                if (filter.projectId() == null) {
                    predicates.add(cb.isFalse(root.get("project").get("archived")));
                }
            } else {
                predicates.add(cb.isFalse(root.get("project").get("archived")));
                Subquery<Integer> memberSubquery = query.subquery(Integer.class);
                Root<ProjectMember> pm = memberSubquery.from(ProjectMember.class);
                memberSubquery.select(cb.literal(1));
                memberSubquery.where(
                        cb.equal(pm.get("project").get("id"), root.get("project").get("id")),
                        cb.equal(pm.get("user").get("id"), principal.getId())
                );
                predicates.add(cb.exists(memberSubquery));
            }

            if (filter.projectId() != null) {
                predicates.add(cb.equal(root.get("project").get("id"), filter.projectId()));
            }

            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }

            if (filter.priority() != null) {
                predicates.add(cb.equal(root.get("priority"), filter.priority()));
            }

            if (filter.search() != null && !filter.search().isBlank()) {
                String pattern = "%" + escapeLike(filter.search().trim().toLowerCase(Locale.ROOT)) + "%";
                Predicate titleMatch = cb.like(cb.lower(root.get("title")), pattern, '\\');
                Predicate descriptionMatch = cb.like(
                        cb.lower(cb.coalesce(root.get("description"), "")),
                        pattern,
                        '\\'
                );
                predicates.add(cb.or(titleMatch, descriptionMatch));
            }

            if (filter.assigneeId() != null) {
                Subquery<Integer> assigneeSubquery = query.subquery(Integer.class);
                Root<TaskAssignee> ta = assigneeSubquery.from(TaskAssignee.class);
                assigneeSubquery.select(cb.literal(1));
                assigneeSubquery.where(
                        cb.equal(ta.get("task").get("id"), root.get("id")),
                        cb.equal(ta.get("user").get("id"), filter.assigneeId())
                );
                predicates.add(cb.exists(assigneeSubquery));
            }

            if (filter.overdue() != null) {
                LocalDate today = LocalDate.now(ZoneOffset.UTC);
                if (Boolean.TRUE.equals(filter.overdue())) {
                    predicates.add(cb.isNotNull(root.get("dueDate")));
                    predicates.add(cb.lessThan(root.get("dueDate"), today));
                    predicates.add(cb.notEqual(root.get("status"), TaskStatus.DONE));
                } else {
                    predicates.add(cb.or(
                            cb.isNull(root.get("dueDate")),
                            cb.greaterThanOrEqualTo(root.get("dueDate"), today),
                            cb.equal(root.get("status"), TaskStatus.DONE)
                    ));
                }
            }

            boolean isCountQuery = query != null
                    && (Long.class.equals(query.getResultType()) || long.class.equals(query.getResultType()));
            if (!isCountQuery && query != null) {
                applyOrdering(root, query, cb, resolvedSortBy, ascending);
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void applyOrdering(
            Root<Task> root,
            jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            String resolvedSortBy,
            boolean ascending
    ) {
        switch (resolvedSortBy) {
            case "dueDate" -> {
                Expression<Integer> nullsLast = cb.<Integer>selectCase()
                        .when(cb.isNull(root.get("dueDate")), 1)
                        .otherwise(0);
                Order dueOrder = ascending ? cb.asc(root.get("dueDate")) : cb.desc(root.get("dueDate"));
                query.orderBy(cb.asc(nullsLast), dueOrder, cb.desc(root.get("updatedAt")));
            }
            case "priority" -> {
                Expression<Integer> priorityRank = cb.<Integer>selectCase()
                        .when(cb.equal(root.get("priority"), TaskPriority.LOW), 1)
                        .when(cb.equal(root.get("priority"), TaskPriority.MEDIUM), 2)
                        .when(cb.equal(root.get("priority"), TaskPriority.HIGH), 3)
                        .when(cb.equal(root.get("priority"), TaskPriority.URGENT), 4)
                        .otherwise(0);
                Order priorityOrder = ascending ? cb.asc(priorityRank) : cb.desc(priorityRank);
                query.orderBy(priorityOrder, cb.desc(root.get("updatedAt")));
            }
            default -> {
                Order updatedOrder = ascending ? cb.asc(root.get("updatedAt")) : cb.desc(root.get("updatedAt"));
                query.orderBy(updatedOrder);
            }
        }
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
