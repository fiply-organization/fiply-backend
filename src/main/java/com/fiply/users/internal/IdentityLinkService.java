package com.fiply.users.internal;

import com.fiply.shared.PlayerActivity;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentity;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.exception.AccountDeletedException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.users.internal.identity.social.SocialVerifiers;
import com.fiply.users.internal.identity.token.TokenService;
import com.fiply.users.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class IdentityLinkService {

    private final SocialVerifiers socialVerifiers;
    private final CurrentUserPort currentUserPort;
    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final List<PlayerActivity> activities;
    private final AccountDeletion accountDeletion;
    private final AccountUpdateService accountUpdateService;
    private final TokenService tokenService;
    private final TransactionOperations transactions;

    public IdentityLinkResult link(Provider provider, String idToken, AccountToKeep keep) {
        if (provider == Provider.EMAIL) {
            throw new InvalidAccountUpdateException("Only Apple and Google sign-ins can be linked here");
        }
        return link(verified(provider, idToken), keep);
    }

    IdentityLinkResult link(VerifiedIdentity identity, AccountToKeep keep) {
        UUID currentId = currentUserPort.currentUserId();
        User kept = transactions.execute(status -> attach(currentId, identity, keep));
        AccountView view = accountUpdateService.view(kept);
        if (kept.getId().equals(currentId)) {
            return new IdentityLinkResult(view, null);
        }
        return new IdentityLinkResult(view, tokenService.issueFor(kept));
    }

    private VerifiedIdentity verified(Provider provider, String idToken) {
        try {
            return socialVerifiers.verify(provider, idToken);
        } catch (InvalidCredentialsException e) {
            throw new InvalidAccountUpdateException("The Apple or Google sign-in could not be verified");
        }
    }

    private User attach(UUID currentId, VerifiedIdentity identity, AccountToKeep keep) {
        User current = linkable(load(currentId));
        Optional<UserIdentity> existing =
                identityRepository.findByProviderAndSubject(identity.provider(), identity.subject());
        if (existing.isEmpty()) {
            identityRepository.save(UserIdentity.link(currentId, identity.provider(), identity.subject(),
                    identity.email()));
            return current;
        }
        UUID otherId = existing.get().getUserId();
        if (otherId.equals(currentId)) {
            return current;
        }
        User other = linkable(load(otherId));
        boolean keepCurrent = keepsCurrent(currentId, otherId, keep);
        User kept = keepCurrent ? current : other;
        User dropped = keepCurrent ? other : current;
        moveProviderIdentities(dropped.getId(), kept.getId());
        accountDeletion.delete(dropped);
        log.info("Account {} merged into {} by linking a sign-in, the other one was deleted",
                dropped.getId(), kept.getId());
        return kept;
    }

    private boolean keepsCurrent(UUID currentId, UUID otherId, AccountToKeep keep) {
        if (keep != null) {
            return keep == AccountToKeep.CURRENT;
        }
        if (!inUse(otherId)) {
            return true;
        }
        if (!inUse(currentId)) {
            return false;
        }
        throw new IdentityLinkRefusedException(IdentityLinkRefusedException.Reason.BOTH_ACCOUNTS_IN_USE,
                "Both accounts have predictions or groups, choose which one to keep");
    }

    private boolean inUse(UUID userId) {
        return activities.stream().anyMatch(activity -> activity.hasActivity(userId));
    }

    private void moveProviderIdentities(UUID from, UUID to) {
        List<UserIdentity> moving = identityRepository.findByUserId(from).stream()
                .filter(identity -> identity.getProvider() != Provider.EMAIL)
                .toList();
        if (moving.isEmpty()) {
            return;
        }
        identityRepository.deleteAll(moving);
        identityRepository.flush();
        moving.forEach(identity -> identityRepository.save(
                UserIdentity.link(to, identity.getProvider(), identity.getSubject(), identity.getEmail())));
    }

    private static User linkable(User user) {
        if (user.isSuspended()) {
            throw new AccountSuspendedException(user.getId());
        }
        if (user.isDeleted()) {
            throw new AccountDeletedException();
        }
        return user;
    }

    private User load(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalStateException("Authenticated token points at a missing user"));
    }
}
