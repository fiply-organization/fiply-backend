package com.fiply.blocks.internal.web;

import com.fiply.blocks.internal.AdminBlocks;
import com.fiply.blocks.internal.BlockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminBlockController {

    private final BlockService blockService;

    @Operation(summary = "Blocks around a player",
            description = "Both directions, which no player can see: whom they blocked and who blocked them. An "
                    + "unknown account reads as two empty lists.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/users/{userId}/blocks")
    AdminBlocks blocks(@Parameter(description = "Account id") @PathVariable UUID userId) {
        return blockService.blocksAround(userId);
    }
}
