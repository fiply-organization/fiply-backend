package com.fiply.notifications.internal;

import com.fiply.notifications.internal.domain.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Set;

@Component
@RequiredArgsConstructor
class DeviceTokenRetirement {

    private final DeviceTokenRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int retire(Collection<String> tokens) {
        if (tokens.isEmpty()) {
            return 0;
        }
        return repository.deleteByTokenIn(Set.copyOf(tokens));
    }
}
