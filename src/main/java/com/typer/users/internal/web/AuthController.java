package com.typer.users.internal.web;

import com.typer.users.internal.AuthService;
import com.typer.users.internal.web.dto.EmailCodeStartRequest;
import com.typer.users.internal.web.dto.EmailCodeVerifyRequest;
import com.typer.users.internal.web.dto.RefreshRequest;
import com.typer.users.internal.web.dto.SocialLoginRequest;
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

@Tag(name = "Auth", description = "Passwordless authentication. The backend issues its own tokens; social identity is verified from the provider id_token, magic links are sent by email.")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
class AuthController {

    private final AuthService authService;

    @Operation(summary = "Log in with Apple or Google",
            description = "Verifies the provider id_token, provisions or links the local user, and returns access and refresh tokens.")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Invalid or untrusted identity token"),
            @ApiResponse(responseCode = "409", description = "Email is already associated with another account"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PostMapping("/social")
    TokenResponse social(@Valid @RequestBody SocialLoginRequest request) {
        return TokenResponse.from(authService.loginWithSocial(request.provider(), request.idToken()));
    }

    @Operation(summary = "Request a 6-digit sign-in code by email",
            description = "Always responds 200 regardless of whether an account exists, to avoid leaking account existence.")
    @ApiResponses(@ApiResponse(responseCode = "400", description = "Validation failed"))
    @PostMapping("/email/start")
    @ResponseStatus(HttpStatus.OK)
    void startEmailCode(@Valid @RequestBody EmailCodeStartRequest request) {
        authService.startEmailCode(request.email());
    }

    @Operation(summary = "Exchange an emailed 6-digit code for tokens",
            description = "Verifies the code against the email and returns access and refresh tokens.")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Code is invalid, expired or too many attempts"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PostMapping("/email/verify")
    TokenResponse verifyEmailCode(@Valid @RequestBody EmailCodeVerifyRequest request) {
        return TokenResponse.from(authService.verifyEmailCode(request.email(), request.code()));
    }

    @Operation(summary = "Refresh tokens",
            description = "Rotates the refresh token (reuse is detected) and returns a new access and refresh token pair.")
    @ApiResponses(@ApiResponse(responseCode = "401", description = "Refresh token is invalid, expired or reused"))
    @PostMapping("/refresh")
    TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return TokenResponse.from(authService.refresh(request.refreshToken()));
    }

    @Operation(summary = "Log out",
            description = "Revokes the supplied refresh token.")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.refreshToken());
    }
}
