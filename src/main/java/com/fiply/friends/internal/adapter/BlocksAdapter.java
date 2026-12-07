package com.fiply.friends.internal.adapter;

import com.fiply.blocks.BlocksApi;
import com.fiply.friends.internal.port.BlockListPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component("friendsBlocksAdapter")
@RequiredArgsConstructor
class BlocksAdapter implements BlockListPort {

    private final BlocksApi blocksApi;

    @Override
    public boolean blockedEitherWay(UUID one, UUID other) {
        return blocksApi.blockedEitherWay(one, other);
    }

    @Override
    public boolean hasBlocked(UUID blockerId, UUID blockedId) {
        return blocksApi.hasBlocked(blockerId, blockedId);
    }
}
