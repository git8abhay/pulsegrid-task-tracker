package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link TaskAssignee} links.
 */
public interface TaskAssigneeRepository extends JpaRepository<TaskAssignee, TaskAssigneeId> {

    boolean existsByIdTaskIdAndIdUserId(UUID taskId, UUID userId);

    @Query("select ta from TaskAssignee ta join fetch ta.user where ta.id.taskId = :taskId order by ta.user.fullName asc")
    List<TaskAssignee> findByTaskIdWithUser(@Param("taskId") UUID taskId);

    @Query("select ta from TaskAssignee ta join fetch ta.user where ta.id.taskId in :taskIds order by ta.user.fullName asc")
    List<TaskAssignee> findByTaskIdInWithUser(@Param("taskIds") Collection<UUID> taskIds);

    @Query("""
            select ta from TaskAssignee ta
            join fetch ta.task t
            where t.project.id = :projectId
              and ta.id.userId = :userId
            """)
    List<TaskAssignee> findByProjectIdAndUserId(@Param("projectId") UUID projectId, @Param("userId") UUID userId);

    List<TaskAssignee> findByIdTaskId(UUID taskId);

    List<TaskAssignee> findByIdUserId(UUID userId);

    @Query("select ta from TaskAssignee ta join fetch ta.task where ta.id.userId = :userId")
    List<TaskAssignee> findByIdUserIdWithTask(@Param("userId") UUID userId);

    void deleteByIdTaskId(UUID taskId);

    void deleteByTaskProjectIdAndIdUserId(UUID projectId, UUID userId);
}
