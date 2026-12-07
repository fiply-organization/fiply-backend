package com.fiply.blocks.internal.web;

import com.fiply.blocks.internal.BlockService;
import com.fiply.blocks.internal.BlockView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Blocks", description = "Blocking players. A block works both ways: neither player can invite the "
        + "other to be friends or to a group. The blocked player is never told.")
@RestController
@RequestMapping("/api/me/blocks")
@RequiredArgsConstructor
class BlockController {

    private final BlockService blockService;

    @Operation(summary = "Players I blocked",
            description = "Only the blocks the caller set, the most recent first. Blocks set against the caller "
                    + "are never shown.")
    @GetMapping
    List<BlockView> blocks() {
        return blockService.blocks();
    }

    @Operation(summary = "Block a player",
            description = "Ends the friendship and every waiting friend invitation between the two, and takes "
                    + "back the group invitations either of them sent the other. From then on neither can invite "
                    + "the other: the caller is answered 409 PLAYER_BLOCKED, the blocked player hears the same as "
                    + "if the caller did not exist. Shared groups, rankings, predictions and profiles stay as they "
                    + "are. Blocking again keeps the first time and changes nothing else. A nickname is not needed.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The player is blocked"),
            @ApiResponse(responseCode = "404", description = "No active player with that id"),
            @ApiResponse(responseCode = "409", description = "The caller has already blocked as many players as a "
                    + "player may: \"reason\" is BLOCK_LIMIT_REACHED and \"limit\" that number (500)"),
            @ApiResponse(responseCode = "422", description = "The player is the caller")
    })
    @PutMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(@Parameter(description = "The player to block") @PathVariable UUID userId) {
        blockService.block(userId);
    }

    @Operation(summary = "Unblock a player",
            description = "Invitations work again both ways. A friendship ended by the block does not come back. "
                    + "With no block it does nothing, so it is safe to repeat.")
    @ApiResponse(responseCode = "204", description = "The player is not blocked")
    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@Parameter(description = "The player to unblock") @PathVariable UUID userId) {
        blockService.unblock(userId);
    }
}
