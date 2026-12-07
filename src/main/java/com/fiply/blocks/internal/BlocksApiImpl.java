package com.fiply.blocks.internal;

import com.fiply.blocks.BlocksApi;
import com.fiply.blocks.internal.domain.PlayerBlockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class BlocksApiImpl implements BlocksApi {

    private final PlayerBlockRepository blockRepository;

    @Override
    @Transactional(readOnly = true)
    public boolean blockedEitherWay(UUID one, UUID other) {
        return blockRepository.existsEitherWay(one, other);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasBlocked(UUID blockerId, UUID blockedId) {
        return blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId);
    }
}
