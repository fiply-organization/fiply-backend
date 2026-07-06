package com.typer.users.internal;

import com.typer.users.UserView;
import com.typer.users.UsersApi;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class UsersApiImpl implements UsersApi {

    private final UserRepository userRepository;

    @Override
    @Transactional
    public UserView getOrProvision(String externalId, String login, String email) {
        return userRepository.findByExternalId(externalId)
                .map(UsersApiImpl::toView)
                .orElseGet(() -> provision(externalId, login, email));
    }

    private UserView provision(String externalId, String login, String email) {
        try {
            return toView(userRepository.save(User.provision(externalId, login, email)));
        } catch (DataIntegrityViolationException e) {
            return userRepository.findByExternalId(externalId)
                    .map(UsersApiImpl::toView)
                    .orElseThrow(() -> e);
        }
    }

    private static UserView toView(User user) {
        return new UserView(user.getId(), user.getExternalId(), user.getLogin());
    }
}
