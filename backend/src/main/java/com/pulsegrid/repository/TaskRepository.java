package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.Task;
import com.pulsegrid.domain.enums.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence gateway for {@link Task} records with dynamic specification support.
 */
public interface TaskRepository extends JpaRepository<Task, UUID>, JpaSpecificationExecutor<Task> {

    Optional<Task> findByTaskKeyIgnoreCase(String taskKey);

    List<Task> findByProjectId(UUID projectId);

    @Query("select t.project.id from Task t where t.id = :taskId")
    Optional<UUID> findProjectIdByTaskId(@Param("taskId") UUID taskId);

    @Query("select t.status, count(t) from Task t where t.project.id = :projectId group by t.status")
    List<Object[]> countStatusByProjectId(@Param("projectId") UUID projectId);

    @Query("select t.project.id, t.status, count(t) from Task t where t.project.id in :projectIds group by t.project.id, t.status")
    List<Object[]> countStatusByProjectIds(@Param("projectIds") Collection<UUID> projectIds);

    @Query("""
            select distinct ta.task
            from TaskAssignee ta
            join fetch ta.task.project
            where ta.user.id = :userId
              and ta.task.project.archived = false
            order by ta.task.dueDate asc nulls last, ta.task.updatedAt desc
            """)
    List<Task> findActiveTasksAssignedToUser(@Param("userId") UUID userId);

    @Query("""
            select t from Task t
            join fetch t.project
            where t.project.archived = false
              and t.project.id in :projectIds
            """)
    List<Task> findActiveTasksByProjectIds(@Param("projectIds") Collection<UUID> projectIds);

    @Query("""
            select t from Task t
            join fetch t.project
            where t.project.archived = false
              and t.dueDate is not null
              and t.dueDate < :today
              and t.status <> :doneStatus
              and t.project.id in :projectIds
            order by t.dueDate asc, t.priority desc
            """)
    List<Task> findOverdueTasksInProjects(
            @Param("projectIds") Collection<UUID> projectIds,
            @Param("today") LocalDate today,
            @Param("doneStatus") TaskStatus doneStatus
    );

    @Query("""
            select t from Task t
            join fetch t.project
            where t.project.archived = false
              and t.status = :doneStatus
              and t.completedAt >= :since
              and t.project.id in :projectIds
            """)
    List<Task> findCompletedSinceInProjects(
            @Param("projectIds") Collection<UUID> projectIds,
            @Param("doneStatus") TaskStatus doneStatus,
            @Param("since") Instant since
    );
}
