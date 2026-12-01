package com.pulsegrid.repository;

import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.entity.ProjectMemberId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Persistence gateway for {@link ProjectMember} associations.
 */
public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {

    boolean existsByIdProjectIdAndIdUserId(UUID projectId, UUID userId);

    List<ProjectMember> findByIdProjectId(UUID projectId);

    List<ProjectMember> findByIdUserId(UUID userId);

    void deleteByIdProjectIdAndIdUserId(UUID projectId, UUID userId);
}
