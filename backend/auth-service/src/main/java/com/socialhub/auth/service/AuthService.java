package com.socialhub.auth.service;

import com.socialhub.auth.config.AuthProperties;
import com.socialhub.auth.domain.AccountStatus;
import com.socialhub.auth.domain.AuthUser;
import com.socialhub.auth.domain.RefreshSession;
import com.socialhub.auth.domain.Role;
import com.socialhub.auth.domain.UserRole;
import com.socialhub.auth.repository.AuthUserRepository;
import com.socialhub.auth.repository.RefreshSessionRepository;
import com.socialhub.auth.repository.RoleRepository;
import com.socialhub.auth.repository.UserRoleRepository;
import com.socialhub.auth.web.dto.AuthResponse;
import com.socialhub.auth.web.dto.LoginRequest;
import com.socialhub.auth.web.dto.RegisterRequest;
import com.socialhub.auth.web.dto.UserSummary;
import com.socialhub.platform.common.outbox.OutboxService;
import com.socialhub.platform.common.security.JwtProperties;
import com.socialhub.platform.common.web.ApiException;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final String DEFAULT_ROLE = "USER";

    private final AuthUserRepository userRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final OutboxService outboxService;
    private final AuthProperties authProperties;
    private final JwtProperties jwtProperties;

    public AuthService(
            AuthUserRepository userRepository,
            RefreshSessionRepository refreshSessionRepository,
            RoleRepository roleRepository,
            UserRoleRepository userRoleRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            OutboxService outboxService,
            AuthProperties authProperties,
            JwtProperties jwtProperties) {
        this.userRepository = userRepository;
        this.refreshSessionRepository = refreshSessionRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.outboxService = outboxService;
        this.authProperties = authProperties;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public UserSummary register(RegisterRequest request) {
        String email = request.email().trim();
        String normalizedEmail = email.toLowerCase(Locale.ROOT);
        String username = request.username().trim();
        String normalizedUsername = username.toLowerCase(Locale.ROOT);

        if (userRepository.existsByNormalizedEmail(normalizedEmail)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists.");
        }
        if (userRepository.existsByNormalizedUsername(normalizedUsername)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "USERNAME_TAKEN", "This username is already taken.");
        }

        Instant now = Instant.now();
        AuthUser user = new AuthUser(
                UUID.randomUUID(),
                email,
                normalizedEmail,
                username,
                normalizedUsername,
                passwordEncoder.encode(request.password()),
                AccountStatus.ACTIVE,
                now,
                now);
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "ACCOUNT_ALREADY_EXISTS", "Email or username is already in use.");
        }

        Role role = roleRepository
                .findByName(DEFAULT_ROLE)
                .orElseGet(() -> roleRepository.save(new Role(UUID.randomUUID(), DEFAULT_ROLE)));
        userRoleRepository.save(new UserRole(user.getId(), role.getId()));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", user.getId());
        payload.put("email", user.getEmail());
        payload.put("username", user.getUsername());
        payload.put("registeredAt", now);
        outboxService.enqueue("UserRegistered", user.getId(), payload);

        return UserSummary.from(user);
    }

    @Transactional
    public SessionResult login(LoginRequest request) {
        String identifier = request.identifier().trim().toLowerCase(Locale.ROOT);
        AuthUser user = userRepository
                .findByIdentifier(identifier)
                .orElseThrow(AuthService::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "This account is not active.");
        }
        return issueSession(user);
    }

    @Transactional
    public SessionResult refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw invalidRefreshToken();
        }
        RefreshSession session = refreshSessionRepository
                .findByTokenHash(TokenHashing.sha256Hex(rawRefreshToken))
                .orElseThrow(AuthService::invalidRefreshToken);
        Instant now = Instant.now();
        if (session.getRevokedAt() != null) {
            throw invalidRefreshToken();
        }
        if (!session.getExpiresAt().isAfter(now)) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_EXPIRED", "Refresh token has expired.");
        }
        AuthUser user = userRepository
                .findById(session.getUserId())
                .orElseThrow(AuthService::invalidRefreshToken);
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", "This account is not active.");
        }
        session.revoke(now);
        refreshSessionRepository.save(session);
        return issueSession(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshSessionRepository
                .findByTokenHash(TokenHashing.sha256Hex(rawRefreshToken))
                .ifPresent(session -> {
                    session.revoke(Instant.now());
                    refreshSessionRepository.save(session);
                });
    }

    private SessionResult issueSession(AuthUser user) {
        Instant now = Instant.now();
        String rawRefreshToken = TokenHashing.generateToken();
        Duration refreshTtl = authProperties.getRefreshTokenTtl();
        RefreshSession session = new RefreshSession(
                UUID.randomUUID(),
                user.getId(),
                TokenHashing.sha256Hex(rawRefreshToken),
                now.plus(refreshTtl),
                now);
        refreshSessionRepository.saveAndFlush(session);

        List<String> roles = userRoleRepository.findRoleNamesByUserId(user.getId());
        if (roles.isEmpty()) {
            roles = List.of(DEFAULT_ROLE);
        }
        JwtTokenService.IssuedAccessToken accessToken =
                jwtTokenService.issue(user.getId(), user.getUsername(), roles);
        AuthResponse response = new AuthResponse(
                accessToken.token(),
                "Bearer",
                jwtProperties.accessTokenTtl().toSeconds(),
                UserSummary.from(user));
        return new SessionResult(response, rawRefreshToken, refreshTtl);
    }

    private static ApiException invalidCredentials() {
        return new ApiException(
                HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email/username or password.");
    }

    private static ApiException invalidRefreshToken() {
        return new ApiException(
                HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh token is missing or invalid.");
    }

    @Transactional
    public UserSummary changeUsername(UUID userId, String newUsername) {
        String normalizedUsername = newUsername.toLowerCase(Locale.ROOT);

        if (userRepository.existsByNormalizedUsernameAndIdNot(normalizedUsername, userId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "USERNAME_TAKEN", "This username is already taken.");
        }

        AuthUser user = userRepository
                .findById(userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        user.setUsername(newUsername);
        userRepository.saveAndFlush(user);

        return UserSummary.from(user);
    }

    @Transactional
    public SessionResult changePassword(UUID userId, String currentPassword, String newPassword) {
        AuthUser user = userRepository
                .findById(userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.saveAndFlush(user);

        // Revoke all refresh sessions for security - force re-login on all devices
        refreshSessionRepository.revokeAllByUserId(userId, Instant.now());

        // Issue new session for current device
        return issueSession(user);
    }

    @Transactional
    public UserSummary changeEmail(UUID userId, String currentPassword, String newEmail) {
        String normalizedEmail = newEmail.trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByNormalizedEmailAndIdNot(normalizedEmail, userId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "EMAIL_TAKEN", "An account with this email already exists.");
        }

        AuthUser user = userRepository
                .findById(userId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));

        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED, "INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
        }

        user.setEmail(newEmail);
        user.setNormalizedEmail(normalizedEmail);
        userRepository.saveAndFlush(user);

        return UserSummary.from(user);
    }

    public record SessionResult(AuthResponse response, String refreshToken, Duration refreshTtl) {}
}
