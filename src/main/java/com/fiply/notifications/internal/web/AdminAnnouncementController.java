package com.fiply.notifications.internal.web;

import com.fiply.notifications.internal.AdminAnnouncementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminAnnouncementController {

    private final AdminAnnouncementService announcementService;

    @Schema(name = "AdminAnnouncementRequest", description = "A push from the team, sent as written.")
    record AnnouncementRequest(
            @Schema(description = "Push title, 1-60 characters", example = "Przerwa techniczna")
            @NotBlank(message = "title is required")
            @Size(max = 60, message = "title is at most 60 characters")
            String title,
            @Schema(description = "Push body, 1-240 characters",
                    example = "W nocy z soboty na niedzielę aplikacja będzie niedostępna przez godzinę.")
            @NotBlank(message = "body is required")
            @Size(max = 240, message = "body is at most 240 characters")
            String body
    ) {
    }

    @Schema(name = "AdminAnnouncementResult", description = "How many players the push went to.")
    record AnnouncementResult(@Schema(description = "Players with at least one device that can show it") int players) {
    }

    @Operation(summary = "Send a push to every player",
            description = "Goes to every player with a device whose app build knows announcement texts "
                    + "(pushTexts 4 or more); older builds get nothing rather than a raw key. No notification "
                    + "switch turns it off, so keep it for news that matters to everyone. It is sent in one go, "
                    + "before the answer comes back. For one group's members use POST "
                    + "/api/admin/groups/{groupId}/announcement.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing or too long title or body"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @PostMapping("/api/admin/announcements")
    AnnouncementResult announce(@Valid @RequestBody AnnouncementRequest request) {
        return new AnnouncementResult(announcementService.announceToEveryone(request.title(), request.body()));
    }
}
