package com.fiply.users.internal;

import com.fiply.users.internal.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlayerCardService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PlayerCard cardOf(UUID userId) {
        return userRepository.findById(userId)
                .filter(user -> !user.isDeleted())
                .map(user -> new PlayerCard(user.getId(), user.getLogin(), user.getAvatar()))
                .orElseThrow(() -> new PlayerNotFoundException(userId));
    }
}
