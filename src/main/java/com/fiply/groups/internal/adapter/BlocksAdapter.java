package com.fiply.groups.internal.adapter;

import com.fiply.blocks.BlocksApi;
import com.fiply.groups.internal.port.BlockListPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component("groupsBlocksAdapter")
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
