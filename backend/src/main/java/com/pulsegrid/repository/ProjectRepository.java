package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.Project;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence gateway for {@link Project} records.
 */
public interface ProjectRepository extends JpaRepository<Project, UUID> {

    Optional<Project> findByProjectKeyIgnoreCase(String projectKey);

    boolean existsByProjectKeyIgnoreCase(String projectKey);

    List<Project> findAllByOrderByUpdatedAtDesc();

    List<Project> findByArchivedFalseOrderByUpdatedAtDesc();

    List<Project> findByOwnerId(UUID ownerId);

    @Query("""
            select distinct pm.project
            from ProjectMember pm
            where pm.user.id = :userId
              and pm.project.archived = false
            order by pm.project.updatedAt desc
            """)
    List<Project> findActiveProjectsByMemberId(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> findByIdForUpdate(@Param("id") UUID id);
}
