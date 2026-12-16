package com.fiply.ranks.internal.web;

import com.fiply.ranks.internal.AdminRankTestPushService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminRankTestPushController {

    private final AdminRankTestPushService testPushService;

    @Operation(summary = "Send a player one sample push of every rank and act kind",
            description = "For checking the texts on a phone: first rank, promotion, demotion, act started, act "
                    + "ending, act ended and season ended, with made-up ranks and the dates of the next season "
                    + "with acts. Nothing about the player's rank changes and no rank news is stored, so the pushes "
                    + "carry no eventId. They reach only the player's devices whose build knows the rank texts "
                    + "(pushTexts 3 or more) and only with rank notifications switched on.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @PostMapping("/api/admin/users/{userId}/test-pushes/ranks")
    AdminRankTestPushes send(@PathVariable UUID userId) {
        return new AdminRankTestPushes(testPushService.sendEveryKind(userId));
    }

    @Schema(description = "The rank pushes handed over for delivery.")
    record AdminRankTestPushes(
            @Schema(description = "The data.type of each push, in the order sent",
                    example = "[\"RANK_FIRST\", \"RANK_UP\"]") List<String> types
    ) {
    }
}
