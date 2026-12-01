package com.pulsegrid.service;

import com.pulsegrid.domain.entity.User;
import com.pulsegrid.dto.auth.AuthResponse;
import com.pulsegrid.dto.auth.LoginRequest;
import com.pulsegrid.dto.auth.UserSummaryDto;
import com.pulsegrid.exception.ResourceNotFoundException;
import com.pulsegrid.repository.UserRepository;
import com.pulsegrid.security.JwtService;
import com.pulsegrid.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

/**
 * Handles credential verification, JWT issuance, and authenticated user profile queries.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        String token = jwtService.generateToken(principal);
        return new AuthResponse(token, UserSummaryDto.fromPrincipal(principal));
    }

    @Transactional(readOnly = true)
    public UserSummaryDto getCurrentUser(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
        return UserSummaryDto.fromUser(user);
    }
}
