package com.typer.users.internal.web;

import com.typer.users.internal.AuthService;
import com.typer.users.internal.web.dto.LoginRequest;
import com.typer.users.internal.web.dto.RefreshRequest;
import com.typer.users.internal.web.dto.RegisterRequest;
import com.typer.users.internal.web.dto.TokenResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "Account registration and token issuance. The backend fronts Keycloak; passwords are never stored here.")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
class AuthController {

    private final AuthService authService;

    @Operation(summary = "Register a new account",
            description = "Creates the identity in Keycloak, provisions the local user and immediately logs in, returning access and refresh tokens.")
    @ApiResponses({
            @ApiResponse(responseCode = "409", description = "Email or login is already in use"),
            @ApiResponse(responseCode = "400", description = "Validation failed (email format, login/password length)"),
            @ApiResponse(responseCode = "502", description = "Identity provider (Keycloak) is unavailable")
    })
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    TokenResponse register(@Valid @RequestBody RegisterRequest request) {
        return TokenResponse.from(authService.register(request));
    }

    @Operation(summary = "Log in with username or email and password",
            description = "Password grant against Keycloak. Returns access and refresh tokens.")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Invalid credentials"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PostMapping("/login")
    TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return TokenResponse.from(authService.login(request.usernameOrEmail(), request.password()));
    }

    @Operation(summary = "Refresh tokens",
            description = "Exchanges a valid refresh token for a new access and refresh token pair.")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Refresh token is invalid or expired")
    })
    @PostMapping("/refresh")
    TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return TokenResponse.from(authService.refresh(request.refreshToken()));
    }
}
