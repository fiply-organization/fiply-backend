package com.typer.users.internal;

import com.typer.users.UserRef;
import com.typer.users.UsersApi;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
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

    private static UserRef toRef(User user) {
        return new UserRef(user.getId(), user.getLogin(), user.getAvatarUrl());
    }
}
