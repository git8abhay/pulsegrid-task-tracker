package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.TaskDependencyId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link TaskDependency} blocking relationships.
 */
public interface TaskDependencyRepository extends JpaRepository<TaskDependency, TaskDependencyId> {

    @Query("select td from TaskDependency td join fetch td.blockingTask where td.id.taskId = :taskId")
    List<TaskDependency> findByTaskIdWithBlockingTask(@Param("taskId") UUID taskId);

    @Query("select td from TaskDependency td join fetch td.blockingTask where td.id.taskId in :taskIds")
    List<TaskDependency> findByTaskIdInWithBlockingTask(@Param("taskIds") Collection<UUID> taskIds);

    @Query("""
            select td from TaskDependency td
            join fetch td.task t
            join fetch td.blockingTask bt
            where t.project.id = :projectId
            """)
    List<TaskDependency> findByProjectIdWithTasks(@Param("projectId") UUID projectId);

    List<TaskDependency> findByIdTaskId(UUID taskId);

    List<TaskDependency> findByIdBlockingTaskId(UUID blockingTaskId);

    @Modifying
    @Query("delete from TaskDependency td where td.id.taskId = :taskId or td.id.blockingTaskId = :taskId")
    void deleteAllForTask(@Param("taskId") UUID taskId);
}
