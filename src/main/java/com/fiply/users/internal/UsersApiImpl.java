package com.fiply.users.internal;

import com.fiply.users.UserRef;
import com.fiply.users.UsersApi;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class UsersApiImpl implements UsersApi {

    private final UserRepository userRepository;

    @Override
    public List<UserRef> findByIds(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        return userRepository.findByIdIn(userIds).stream()
                .map(UsersApiImpl::toRef)
                .toList();
    }

    @Override
    public boolean isActive(UUID userId) {
        return userRepository.findById(userId).filter(user -> !user.isDeleted()).isPresent();
    }

    @Override
    public boolean hasChosenNickname(UUID userId) {
        return userRepository.findById(userId)
                .filter(user -> !user.isDeleted() && !user.isLoginGenerated())
                .isPresent();
    }

    @Override
    public Optional<UUID> findPlayerByLogin(String login) {
        return userRepository.findByLoginIgnoreCase(login.strip())
                .filter(user -> !user.isDeleted() && !user.isLoginGenerated() && !user.isDemo())
                .map(User::getId);
    }

    @Override
    public Set<UUID> demoPlayerIds() {
        return Set.copyOf(userRepository.findDemoIds());
    }

    @Override
    public Set<UUID> findPlayersCreatedBefore(OffsetDateTime createdBefore, Collection<UUID> among) {
        if (among.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(userRepository.findPlayerIdsCreatedBefore(createdBefore, among));
    }

    @Override
    public Set<UUID> findAccountsCreatedBetween(OffsetDateTime from, OffsetDateTime until) {
        return Set.copyOf(userRepository.findAccountIdsCreatedBetween(from, until));
    }

    private static UserRef toRef(User user) {
        return new UserRef(user.getId(), user.getLogin(), user.getAvatar());
    }
}
