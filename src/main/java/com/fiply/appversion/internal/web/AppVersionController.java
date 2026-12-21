package com.fiply.appversion.internal.web;

import com.fiply.appversion.internal.AppPlatform;
import com.fiply.appversion.internal.AppVersions;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@SecurityRequirements
@Tag(name = "App version", description = "Which version of the mobile app the stores have.")
@RestController
@RequiredArgsConstructor
class AppVersionController {

    private final AppVersions appVersions;

    @Schema(name = "AppVersion", description = "The newest version in one store and the oldest one still allowed")
    record AppVersionView(
            @Schema(description = "Newest version available in the store. An older app suggests an update",
                    example = "1.0.1")
            String latestVersion,
            @Nullable @Schema(description = "An app older than this has to update before it can be used. Null "
                    + "blocks nobody. Never higher than latestVersion", example = "1.0.0")
            String minSupportedVersion,
            @Schema(description = "0 to 3 short points about the newest version; empty hides the section")
            List<String> whatsNew) {
    }

    @Operation(summary = "Newest and oldest supported app version",
            description = "Set separately for each store, because they release at different times. Public: asked "
                    + "before sign-in too. Compare versions number by number, not as text: 1.0.10 is newer "
                    + "than 1.0.9.")
    @ApiResponse(responseCode = "400", description = "platform is missing or is neither IOS nor ANDROID")
    @GetMapping("/api/app-version")
    AppVersionView appVersion(@RequestParam AppPlatform platform) {
        AppVersions.AppVersion version = appVersions.of(platform);
        return new AppVersionView(version.latestVersion(), version.minSupportedVersion(), version.whatsNew());
    }
}
