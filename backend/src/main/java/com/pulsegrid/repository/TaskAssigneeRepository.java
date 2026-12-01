package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.TaskAssignee;
import com.pulsegrid.domain.entity.TaskAssigneeId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link TaskAssignee} links.
 */
public interface TaskAssigneeRepository extends JpaRepository<TaskAssignee, TaskAssigneeId> {

    boolean existsByIdTaskIdAndIdUserId(UUID taskId, UUID userId);

    List<TaskAssignee> findByIdTaskId(UUID taskId);

    List<TaskAssignee> findByIdUserId(UUID userId);

    void deleteByTaskProjectIdAndIdUserId(UUID projectId, UUID userId);
}
