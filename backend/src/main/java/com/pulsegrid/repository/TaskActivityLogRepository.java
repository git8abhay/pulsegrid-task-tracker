package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.TaskActivityLog;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Append-only persistence gateway for {@link TaskActivityLog}.
 * Intentionally extends {@link Repository} instead of {@code JpaRepository} to forbid
 * updates and deletions at compile time.
 */
public interface TaskActivityLogRepository extends Repository<TaskActivityLog, UUID> {

    TaskActivityLog save(TaskActivityLog entry);

    @EntityGraph(attributePaths = "actor")
    List<TaskActivityLog> findByTaskIdOrderByCreatedAtAsc(UUID taskId);
}
