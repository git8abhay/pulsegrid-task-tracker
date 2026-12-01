package com.pulsegrid.dto.project;

import com.pulsegrid.domain.entity.ProjectMember;
import com.pulsegrid.domain.enums.Role;

import java.time.Instant;
import java.util.UUID;

/**
 * Project membership representation with user identity and join timestamp.
 */
public record ProjectMemberDto(
        UUID userId,
        String email,
        String fullName,
        Role role,
        String avatarColor,
        Instant joinedAt
) {
    public static ProjectMemberDto from(ProjectMember member) {
        return new ProjectMemberDto(
                member.getUser().getId(),
                member.getUser().getEmail(),
                member.getUser().getFullName(),
                member.getUser().getRole(),
                member.getUser().getAvatarColor(),
                member.getJoinedAt()
        );
    }
}
