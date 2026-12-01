package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.Task;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
