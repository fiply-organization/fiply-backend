package com.fiply.appversion.internal.web;

import com.fiply.appversion.internal.AppPlatform;
import com.fiply.appversion.internal.AppVersions;
import com.fiply.appversion.internal.InvalidAppVersionException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin/app-versions")
@RequiredArgsConstructor
class AdminAppVersionController {

    private static final String VERSION = "\\d{1,4}\\.\\d{1,4}\\.\\d{1,4}";

    private final AppVersions appVersions;

    @Schema(name = "AdminAppVersion", description = "What GET /api/app-version answers for one platform")
    record AdminAppVersionView(AppPlatform platform, String latestVersion, @Nullable String minSupportedVersion,
                               List<String> whatsNew, OffsetDateTime changedAt) {
    }

    @Schema(name = "SetAppVersionRequest")
    record SetAppVersionRequest(
            @NotNull @Pattern(regexp = VERSION) @Schema(example = "1.0.1") String latestVersion,
            @Nullable @Pattern(regexp = VERSION)
            @Schema(description = "Older apps are locked out until they update. Null or left out blocks nobody",
                    example = "1.0.0") String minSupportedVersion,
            @NotNull @Size(max = 3) List<@NotBlank @Size(max = 120) String> whatsNew) {
    }

    @Operation(summary = "App versions of both platforms")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping
    List<AdminAppVersionView> appVersions() {
        return appVersions.all().stream().map(AdminAppVersionController::toView).toList();
    }

    @Operation(summary = "Set the app version of one platform",
            description = "Replaces all three values at once and works right away. Raise latestVersion only once "
                    + "the store really offers that version.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A version is not in the 1.2.3 form, whatsNew is "
                    + "missing, too long or has more than 3 points, or minSupportedVersion is higher than "
                    + "latestVersion"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @PutMapping("/{platform}")
    AdminAppVersionView setAppVersion(@PathVariable AppPlatform platform,
                                      @Valid @RequestBody SetAppVersionRequest request,
                                      @AuthenticationPrincipal Jwt admin) {
        return toView(appVersions.set(UUID.fromString(admin.getSubject()), platform, request.latestVersion(),
                request.minSupportedVersion(), request.whatsNew()));
    }

    @ExceptionHandler(InvalidAppVersionException.class)
    ProblemDetail handleInvalid(InvalidAppVersionException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    private static AdminAppVersionView toView(AppVersions.AppVersion version) {
        return new AdminAppVersionView(version.platform(), version.latestVersion(), version.minSupportedVersion(),
                version.whatsNew(), version.changedAt());
    }
}
