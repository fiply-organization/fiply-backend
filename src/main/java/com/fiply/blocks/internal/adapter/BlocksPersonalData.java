package com.fiply.blocks.internal.adapter;

import com.fiply.blocks.internal.domain.PlayerBlockRepository;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class BlocksPersonalData implements PersonalDataContributor {

    private final PlayerBlockRepository blockRepository;

    @Override
    @Transactional(readOnly = true)
    public PersonalDataSection exportFor(UUID userId) {
        List<BlockMade> blocks = blockRepository.findByBlockerIdOrderByBlockedAtDescIdDesc(userId).stream()
                .map(block -> new BlockMade(block.getBlockedId(), block.getBlockedAt()))
                .toList();
        return new PersonalDataSection("blocks", blocks);
    }

    private record BlockMade(UUID blockedUserId, OffsetDateTime blockedAt) {
    }
}
