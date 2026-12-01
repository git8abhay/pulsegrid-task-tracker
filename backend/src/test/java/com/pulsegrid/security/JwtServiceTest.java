package com.pulsegrid.security;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private final JwtService jwtService = new JwtService(
            "pulsegrid-unit-test-secret-key-with-at-least-32-bytes",
            3600000L
    );

    @Test
    void generatesAndValidatesTokenForPrincipal() {
        UUID userId = UUID.randomUUID();
        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(userId)
                .email("alex@pulsegrid.dev")
                .passwordHash("hashed")
                .fullName("Alex Rivera")
                .role(Role.MANAGER)
                .avatarColor("#4F46E5")
                .build());

        String token = jwtService.generateToken(principal);

        assertThat(jwtService.extractUserId(token)).isEqualTo(userId);
        assertThat(jwtService.isTokenValid(token, principal)).isTrue();
    }

    @Test
    void rejectsTamperedToken() {
        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(UUID.randomUUID())
                .email("alex@pulsegrid.dev")
                .passwordHash("hashed")
                .fullName("Alex Rivera")
                .role(Role.MEMBER)
                .avatarColor("#0EA5E9")
                .build());

        String token = jwtService.generateToken(principal);
        String tampered = token.substring(0, token.length() - 4) + "abcd";

        assertThatThrownBy(() -> jwtService.extractUserId(tampered))
                .isInstanceOf(JwtException.class);
    }
}
