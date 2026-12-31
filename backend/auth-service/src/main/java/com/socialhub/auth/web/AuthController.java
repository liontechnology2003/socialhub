package com.socialhub.auth.web;

import com.socialhub.auth.config.AuthProperties;
import com.socialhub.auth.service.AuthRateLimiter;
import com.socialhub.auth.service.AuthService;
import com.socialhub.auth.web.dto.AuthResponse;
import com.socialhub.auth.web.dto.ChangeEmailRequest;
import com.socialhub.auth.web.dto.ChangePasswordRequest;
import com.socialhub.auth.web.dto.ChangeUsernameRequest;
import com.socialhub.auth.web.dto.LoginRequest;
import com.socialhub.auth.web.dto.RegisterRequest;
import com.socialhub.auth.web.dto.UserSummary;
import com.socialhub.platform.common.security.CurrentUser;
import com.socialhub.platform.common.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public static final String REFRESH_COOKIE = "refresh_token";

    private final AuthService authService;
    private final AuthRateLimiter rateLimiter;
    private final AuthProperties properties;
    private final com.socialhub.auth.repository.AuthUserRepository userRepository;

    public AuthController(
            AuthService authService, AuthRateLimiter rateLimiter, AuthProperties properties,
            com.socialhub.auth.repository.AuthUserRepository userRepository) {
        this.authService = authService;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.userRepository = userRepository;
    }

    @PostMapping("/register")
    public ResponseEntity<UserSummary> register(
            @Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        rateLimiter.check("register", clientKey(httpRequest));
        UserSummary user = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(user);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        rateLimiter.check("login", clientKey(httpRequest));
        AuthService.SessionResult session = authService.login(request);
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.SET_COOKIE,
                        refreshCookie(session.refreshToken(), properties.getRefreshTokenTtl())
                                .toString())
                .body(session.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletRequest httpRequest) {
        rateLimiter.check("refresh", clientKey(httpRequest));
        AuthService.SessionResult session = authService.refresh(refreshToken);
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.SET_COOKIE,
                        refreshCookie(session.refreshToken(), properties.getRefreshTokenTtl())
                                .toString())
                .body(session.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(properties.isRefreshCookieSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build();
    }

    @GetMapping("/users/by-username/{username}")
    public ResponseEntity<UUID> getUserIdByUsername(@PathVariable String username) {
        String normalizedUsername = username.trim().toLowerCase(java.util.Locale.ROOT);
        return userRepository.findByNormalizedUsername(normalizedUsername)
                .map(user -> ResponseEntity.ok(user.getId()))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found."));
    }

    @PatchMapping("/me/username")
    public UserSummary changeUsername(@Valid @RequestBody ChangeUsernameRequest request) {
        UUID userId = CurrentUser.requireId();
        return authService.changeUsername(userId, request.username());
    }

    @PatchMapping("/me/password")
    public AuthResponse changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        UUID userId = CurrentUser.requireId();
        return authService.changePassword(userId, request.currentPassword(), request.newPassword()).response();
    }

    @PatchMapping("/me/email")
    public UserSummary changeEmail(@Valid @RequestBody ChangeEmailRequest request) {
        UUID userId = CurrentUser.requireId();
        return authService.changeEmail(userId, request.currentPassword(), request.newEmail());
    }

    private static String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
