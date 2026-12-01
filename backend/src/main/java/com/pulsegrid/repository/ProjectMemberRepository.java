package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.ProjectMemberId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link ProjectMember} associations.
 */
public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {

    boolean existsByIdProjectIdAndIdUserId(UUID projectId, UUID userId);

    @Query("select pm from ProjectMember pm join fetch pm.user where pm.id.projectId = :projectId order by pm.user.fullName asc")
    List<ProjectMember> findByProjectIdWithUser(@Param("projectId") UUID projectId);

    List<ProjectMember> findByIdProjectId(UUID projectId);

    List<ProjectMember> findByIdUserId(UUID userId);

    long countByIdProjectId(UUID projectId);

    void deleteByIdProjectIdAndIdUserId(UUID projectId, UUID userId);
}
