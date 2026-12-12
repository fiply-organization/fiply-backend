package com.fiply.blocks.internal;

import com.fiply.blocks.internal.domain.PlayerBlock;
import com.fiply.blocks.internal.domain.PlayerBlockRepository;
import com.fiply.blocks.internal.port.CurrentUserPort;
import com.fiply.blocks.internal.port.UserDirectoryPort;
import com.fiply.shared.events.PlayerBlockedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class BlockService {

    static final int MAX_BLOCKS = 500;

    private final PlayerBlockRepository blockRepository;
    private final CurrentUserPort currentUserPort;
    private final UserDirectoryPort userDirectory;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<BlockView> blocks() {
        return views(blockRepository.findByBlockerIdOrderByBlockedAtDescIdDesc(currentUserPort.currentUserId()),
                PlayerBlock::getBlockedId);
    }

    @Transactional(readOnly = true)
    public AdminBlocks blocksAround(UUID userId) {
        return new AdminBlocks(
                views(blockRepository.findByBlockerIdOrderByBlockedAtDescIdDesc(userId), PlayerBlock::getBlockedId),
                views(blockRepository.findByBlockedIdOrderByBlockedAtDescIdDesc(userId), PlayerBlock::getBlockerId));
    }

    private List<BlockView> views(List<PlayerBlock> blocks, Function<PlayerBlock, UUID> other) {
        if (blocks.isEmpty()) {
            return List.of();
        }
        Map<UUID, UserDirectoryPort.PlayerProfile> profiles = userDirectory.profiles(
                blocks.stream().map(other).toList());
        return blocks.stream()
                .map(block -> {
                    UUID otherId = other.apply(block);
                    UserDirectoryPort.PlayerProfile profile = profiles.get(otherId);
                    return new BlockView(otherId, profile == null ? null : profile.login(),
                            profile == null ? null : profile.avatar(), block.getBlockedAt());
                })
                .toList();
    }

    @Transactional
    public void block(UUID blockedId) {
        UUID me = currentUserPort.currentUserId();
        if (me.equals(blockedId)) {
            throw new SelfBlockException();
        }
        if (!userDirectory.isActive(blockedId)) {
            throw new UnknownPlayerException(blockedId);
        }
        if (!blockRepository.existsByBlockerIdAndBlockedId(me, blockedId)
                && blockRepository.countByBlockerId(me) >= MAX_BLOCKS) {
            throw new BlockLimitException(MAX_BLOCKS);
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        blockRepository.insertIfAbsent(UUID.randomUUID(), me, blockedId, now);
        eventPublisher.publishEvent(new PlayerBlockedEvent(me, blockedId, now));
    }

    @Transactional
    public void unblock(UUID blockedId) {
        blockRepository.deletePair(currentUserPort.currentUserId(), blockedId);
    }

    @Transactional
    public int forget(UUID userId) {
        return blockRepository.deleteInvolving(userId);
    }
}
