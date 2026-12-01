package com.pulsegrid.security;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import lombok.Getter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Authenticated Spring Security principal wrapping domain user identity and role authority.
 */
@Getter
public class UserPrincipal implements UserDetails {

    private final UUID id;
    private final String email;
    @JsonIgnore
    private final String passwordHash;
    private final String fullName;
    private final Role role;
    private final String avatarColor;
    private final List<GrantedAuthority> authorities;

    private UserPrincipal(User user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.passwordHash = user.getPasswordHash();
        this.fullName = user.getFullName();
        this.role = user.getRole();
        this.avatarColor = user.getAvatarColor();
        this.authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
    }

    public static UserPrincipal from(User user) {
        return new UserPrincipal(user);
    }

    /**
     * Returns the authenticated user's ID from {@link SecurityContextHolder} when present,
     * falling back to {@code fallbackUserId} for non-web unit test invocations.
     */
    public static UUID resolveAuthenticatedUserId(UUID fallbackUserId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof UserPrincipal principal) {
            return principal.getId();
        }
        return fallbackUserId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @JsonIgnore
    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }
}
