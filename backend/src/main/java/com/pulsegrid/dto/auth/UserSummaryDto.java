package com.pulsegrid.dto.auth;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.security.UserPrincipal;

import java.util.UUID;

/**
 * Public user profile representation safe to expose to authenticated clients.
 */
public record UserSummaryDto(
        UUID id,
        String email,
        String fullName,
        Role role,
        String avatarColor
) {
    public static UserSummaryDto fromUser(User user) {
        return new UserSummaryDto(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getAvatarColor()
        );
    }

    public static UserSummaryDto fromPrincipal(UserPrincipal principal) {
        return new UserSummaryDto(
                principal.getId(),
                principal.getEmail(),
                principal.getFullName(),
                principal.getRole(),
                principal.getAvatarColor()
        );
    }
}
