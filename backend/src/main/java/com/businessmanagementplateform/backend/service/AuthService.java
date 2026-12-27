package com.businessmanagementplateform.backend.service;

import com.businessmanagementplateform.backend.dto.ChangePasswordRequest;
import com.businessmanagementplateform.backend.dto.LoginRequest;
import com.businessmanagementplateform.backend.dto.LoginResponse;
import com.businessmanagementplateform.backend.dto.SetPosPinRequest;
import com.businessmanagementplateform.backend.dto.UserProfileResponse;
import com.businessmanagementplateform.backend.entity.User;
import com.businessmanagementplateform.backend.exception.ConflictException;
import com.businessmanagementplateform.backend.exception.ErrorCode;
import com.businessmanagementplateform.backend.repository.UserRepository;
import com.businessmanagementplateform.backend.security.JwtService;
import com.businessmanagementplateform.backend.security.LoginAttemptService;
import com.businessmanagementplateform.backend.security.TokenRevocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String LOGIN_PATH = "/api/auth/login";

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final TokenRevocationService tokenRevocationService;
    private final LoginAttemptService loginAttempts;

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request, String clientAddress) {
        String email = request.email().trim().toLowerCase();
        // A blocked login is refused before the password is even checked.
        loginAttempts.check(email, clientAddress);

        try {
            authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        } catch (AuthenticationException ex) {
            // Who tried and when, never the password. The login route is public: the user is not known yet.
            auditService.record(new AuditEntry(email, AuditActions.LOGIN_FAILED, "USER", null, null,
                    "POST", LOGIN_PATH, "Invalid credentials or inactive account"));
            if (loginAttempts.recordFailure(email, clientAddress)) {
                auditService.record(new AuditEntry(email, AuditActions.LOGIN_BLOCKED, "USER", null, null,
                        "POST", LOGIN_PATH, "Too many failed logins from " + clientAddress));
            }
            throw ex;
        }
        loginAttempts.recordSuccess(email, clientAddress);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("Authenticated user not found"));
        String role = user.getRole().getName().name();

        auditService.record(new AuditEntry(email, AuditActions.LOGIN, "USER", user.getId(), email,
                "POST", LOGIN_PATH, null));

        String token = jwtService.generateToken(email, role);
        return new LoginResponse(token, "Bearer", jwtService.getExpirationSeconds(), email, role);
    }

    /** Ends the session: the token is refused from now on (the audit interceptor records the LOGOUT). */
    public void logout(String tokenValue, Instant expiresAt) {
        tokenRevocationService.revoke(tokenValue, expiresAt);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        return new UserProfileResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhone(),
                user.getRole().getName().name(),
                user.getStatus().name(),
                user.getPosPinHash() != null);
    }

    /**
     * Changes the password of the logged-in user. The current password is asked again so that a stolen
     * token alone is not enough to take the account over. Refusals are 409 (a business rule), never 401:
     * the frontend would take a 401 for an expired session and log the user out.
     */
    /** The PIN a manager or an administrator types on a register to agree to cancel a sale (D54). */
    @Transactional
    public void setPosPin(String email, SetPosPinRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new ConflictException(ErrorCode.INVALID_CURRENT_PASSWORD, "Current password is incorrect");
        }
        user.setPosPinHash(passwordEncoder.encode(request.pin()));
        userRepository.save(user);
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new ConflictException(ErrorCode.INVALID_CURRENT_PASSWORD, "Current password is incorrect");
        }
        if (request.newPassword().equals(request.currentPassword())) {
            throw new ConflictException(ErrorCode.NEW_PASSWORD_SAME_AS_CURRENT,
                    "The new password must be different from the current one");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }
}
