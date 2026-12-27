package com.businessmanagementplateform.backend.controller;

import com.businessmanagementplateform.backend.dto.ChangePasswordRequest;
import com.businessmanagementplateform.backend.dto.LoginRequest;
import com.businessmanagementplateform.backend.dto.LoginResponse;
import com.businessmanagementplateform.backend.dto.SetPosPinRequest;
import com.businessmanagementplateform.backend.dto.UserProfileResponse;
import com.businessmanagementplateform.backend.security.ClientAddress;
import com.businessmanagementplateform.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return authService.login(request, ClientAddress.of(http));
    }

    @GetMapping("/me")
    public UserProfileResponse me(Authentication authentication) {
        return authService.getProfile(authentication.getName());
    }

    /**
     * Ends the session on the server: the token is refused until it expires, even if it was copied.
     * Recorded as LOGOUT in the audit trail.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Se déconnecter",
            description = "Révoque le jeton présenté : toute requête suivante avec ce jeton reçoit 401. "
                    + "Une déconnexion répétée est sans effet supplémentaire.")
    public void logout(@AuthenticationPrincipal Jwt jwt) {
        authService.logout(jwt.getTokenValue(), jwt.getExpiresAt());
    }

    /** Any logged-in user changes his own password (the route is not public: the token identifies him). */
    @PutMapping("/pos-pin")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Choisir son code PIN de caisse",
            description = "4 à 6 chiffres, tapés sur la caisse pour accepter l'annulation d'une vente. Mot de passe actuel requis.")
    public void setPosPin(Authentication authentication, @Valid @RequestBody SetPosPinRequest request) {
        authService.setPosPin(authentication.getName(), request);
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(Authentication authentication, @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(authentication.getName(), request);
    }
}
