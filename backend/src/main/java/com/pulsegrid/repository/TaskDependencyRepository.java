package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.TaskDependency;
import com.pulsegrid.domain.entity.TaskDependencyId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link TaskDependency} blocking relationships.
 */
public interface TaskDependencyRepository extends JpaRepository<TaskDependency, TaskDependencyId> {

    List<TaskDependency> findByIdTaskId(UUID taskId);

    List<TaskDependency> findByIdBlockingTaskId(UUID blockingTaskId);
}
