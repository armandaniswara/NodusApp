package com.example.nodus.controller;

import com.example.nodus.config.AuthInterceptor;
import com.example.nodus.dto.AuthTokenResponse;
import com.example.nodus.dto.LoginRequest;
import com.example.nodus.dto.UserProfileResponse;
import com.example.nodus.entity.User;
import com.example.nodus.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Auth", description = "Login, logout, dan profil user yang sedang login")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/auth/login")
    @SecurityRequirements
    @Operation(summary = "Login user dengan email", description = "Memverifikasi email dan password lalu mengembalikan Bearer token JWT untuk digunakan pada tombol Authorize")
    public ResponseEntity<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/auth/logout")
    @Operation(summary = "Logout user", description = "Mencabut Bearer token yang sedang digunakan")
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_TOKEN) String token
    ) {
        authService.logout(token);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Operation(summary = "Profil user saat ini", description = "Mengambil profil user yang sedang login berdasarkan Bearer token")
    public ResponseEntity<UserProfileResponse> me(
            @Parameter(hidden = true)
            @RequestAttribute(AuthInterceptor.ATTR_CURRENT_USER) User currentUser
    ) {
        return ResponseEntity.ok(authService.toUserProfile(currentUser));
    }
}
