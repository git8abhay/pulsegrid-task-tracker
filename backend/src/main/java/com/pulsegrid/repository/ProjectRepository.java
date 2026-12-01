package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence gateway for {@link Project} records.
 */
public interface ProjectRepository extends JpaRepository<Project, UUID> {

    Optional<Project> findByProjectKeyIgnoreCase(String projectKey);

    boolean existsByProjectKeyIgnoreCase(String projectKey);
}
