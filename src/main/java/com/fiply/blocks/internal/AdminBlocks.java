package com.fiply.blocks.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Blocks around one player, for weighing a report: whom they blocked and who blocked them.")
public record AdminBlocks(
        @Schema(description = "Players this one has blocked, newest first") List<BlockView> blocked,
        @Schema(description = "Players who have blocked this one, newest first; blockedAt is when they did")
        List<BlockView> blockedBy
) {
}
