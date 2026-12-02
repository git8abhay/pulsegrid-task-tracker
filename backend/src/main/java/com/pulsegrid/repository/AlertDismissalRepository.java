package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.AlertDismissal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence gateway for {@link AlertDismissal} records.
 */
public interface AlertDismissalRepository extends JpaRepository<AlertDismissal, UUID> {

    Optional<AlertDismissal> findByTaskIdAndUserId(UUID taskId, UUID userId);

    List<AlertDismissal> findByUserId(UUID userId);

    void deleteByTaskId(UUID taskId);

    void deleteByUserId(UUID userId);
}
