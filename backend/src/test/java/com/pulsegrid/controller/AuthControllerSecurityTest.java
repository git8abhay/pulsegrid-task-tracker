package com.pulsegrid.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsegrid.domain.entity.User;
import com.pulsegrid.domain.enums.Role;
import com.pulsegrid.dto.auth.AuthResponse;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.repository.ProjectMemberRepository;
import com.pulsegrid.repository.TaskRepository;
import com.pulsegrid.security.CustomUserDetailsService;
import com.pulsegrid.security.JwtAuthenticationFilter;
import com.pulsegrid.security.JwtService;
import com.pulsegrid.security.ProjectGuard;
import com.pulsegrid.security.SecurityConfig;
import com.pulsegrid.security.UserPrincipal;
import com.pulsegrid.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, ProjectGuard.class})
class AuthControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private ProjectMemberRepository projectMemberRepository;

    @MockitoBean
    private TaskRepository taskRepository;

    @Test
    void loginReturnsTokenAndUserSummary() throws Exception {
        UUID userId = UUID.randomUUID();
        UserSummaryDto summary = new UserSummaryDto(userId, "maya@pulsegrid.dev", "Maya Lin", Role.MANAGER, "#4F46E5");
        when(authService.login(any())).thenReturn(new AuthResponse("jwt-token-value", summary));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "maya@pulsegrid.dev", "password": "secret"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-token-value"))
                .andExpect(jsonPath("$.user.email").value("maya@pulsegrid.dev"))
                .andExpect(jsonPath("$.user.role").value("MANAGER"));
    }

    @Test
    void loginReturnsStructuredValidationErrors() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "not-an-email", "password": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Validation Failed"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void loginReturns401OnBadCredentials() throws Exception {
        when(authService.login(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "maya@pulsegrid.dev", "password": "wrong"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void meRejectsUnauthenticatedRequestsWith401Json() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    void meReturnsAuthenticatedUserProfileWithValidBearerToken() throws Exception {
        UUID userId = UUID.randomUUID();
        UserPrincipal principal = UserPrincipal.from(User.builder()
                .id(userId)
                .email("dev@pulsegrid.dev")
                .passwordHash("hash")
                .fullName("Dev Patel")
                .role(Role.MEMBER)
                .avatarColor("#0D9488")
                .build());

        when(jwtService.extractUserId("valid-jwt")).thenReturn(userId);
        when(userDetailsService.loadUserById(userId)).thenReturn(principal);
        when(jwtService.isTokenValid("valid-jwt", principal)).thenReturn(true);
        when(authService.getCurrentUser(userId))
                .thenReturn(new UserSummaryDto(userId, "dev@pulsegrid.dev", "Dev Patel", Role.MEMBER, "#0D9488"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer valid-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.email").value("dev@pulsegrid.dev"))
                .andExpect(jsonPath("$.role").value("MEMBER"));
    }

    @Test
    void userAndPrincipalNeverSerializePasswordHash() throws Exception {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("secret@pulsegrid.io")
                .passwordHash("$2a$10$supersecrethashvalue")
                .fullName("Secret User")
                .role(Role.MEMBER)
                .avatarColor("#0D9488")
                .build();

        String userJson = objectMapper.writeValueAsString(user);
        String principalJson = objectMapper.writeValueAsString(UserPrincipal.from(user));

        assertThat(userJson).doesNotContain("passwordHash").doesNotContain("supersecrethashvalue");
        assertThat(principalJson).doesNotContain("passwordHash").doesNotContain("password").doesNotContain("supersecrethashvalue");
    }

    @Test
    void corsSupportsCommaSeparatedAndWildcardOriginsWithoutCredentialsConflict() {
        SecurityConfig config = new SecurityConfig(
                new JwtAuthenticationFilter(jwtService, userDetailsService),
                objectMapper
        );
        ReflectionTestUtils.setField(config, "allowedOrigins", "https://pulsegrid.vercel.app, http://localhost:5173 ");

        CorsConfigurationSource source = config.corsConfigurationSource();
        CorsConfiguration multi = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/tasks"));
        assertThat(multi).isNotNull();
        assertThat(multi.getAllowedOrigins()).containsExactly("https://pulsegrid.vercel.app", "http://localhost:5173");
        assertThat(multi.getAllowCredentials()).isTrue();

        ReflectionTestUtils.setField(config, "allowedOrigins", "*");
        CorsConfiguration wildcard = config.corsConfigurationSource().getCorsConfiguration(new MockHttpServletRequest("GET", "/api/tasks"));
        assertThat(wildcard).isNotNull();
        assertThat(wildcard.getAllowedOrigins()).containsExactly("*");
        assertThat(wildcard.getAllowCredentials()).isFalse();
    }
}
