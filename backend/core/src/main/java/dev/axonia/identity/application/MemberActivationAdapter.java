package dev.axonia.identity.application;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.api.MemberActivation;
import dev.axonia.identity.api.MemberDeactivated;
import dev.axonia.identity.application.port.out.DirectoryGroupMemberStore;
import dev.axonia.identity.application.port.out.UserStore;
import dev.axonia.identity.application.scim.ScimTokens;
import dev.axonia.identity.domain.UserAccount;
import dev.axonia.identity.domain.UserUpsert;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class MemberActivationAdapter implements MemberActivation {

    private static final String UNNAMED = "Unnamed member";

    private final UserStore userStore;
    private final DirectoryGroupMemberStore directoryGroupMemberStore;
    private final ApplicationEventPublisher eventPublisher;
    private final MemberNames memberNames;
    private final ScimTokens scimTokens;
    private final Clock clock;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void ensureProfile(String organizationId, String userId, String name) {
        var received = name == null || name.isBlank() ? UNNAMED : name;
        var read = memberNames.read(organizationId, received);
        userStore.insertInactive(UserUpsert.builder().organizationId(organizationId).userId(userId)
                .receivedName(received).displayName(read.displayName()).givenName(read.givenName())
                .scimId(UUID.randomUUID().toString()).build(), clock.instant());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void deactivate(String organizationId, String userId) {
        if (userStore.changeActive(organizationId, userId, false, clock.instant())) {
            eventPublisher.publishEvent(new MemberDeactivated(organizationId, userId));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void reactivate(String organizationId, String userId) {
        userStore.changeActive(organizationId, userId, true, clock.instant());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isDirectoryManaged(String organizationId, String userId) {
        return userStore.findByOrganizationIdAndUserId(organizationId, userId).filter(this::isDirectoryManaged)
                .isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isDirectoryConnected(String organizationId) {
        return scimTokens.anyLive(organizationId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> switchedOnAmong(String organizationId, Collection<String> userIds) {
        if (userIds.isEmpty()) {
            return Set.of();
        }
        return userStore.findByOrganizationIdAndUserIdIn(organizationId, List.copyOf(userIds)).stream()
                .filter(account -> !Boolean.FALSE.equals(account.active())).map(UserAccount::userId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isDeactivatedByDirectory(String organizationId, String userId) {
        return userStore.findByOrganizationIdAndUserId(organizationId, userId)
                .filter(account -> Boolean.FALSE.equals(account.active())).filter(this::isDirectoryManaged).isPresent();
    }

    private boolean isDirectoryManaged(UserAccount account) {
        return account.externalId() != null
                || directoryGroupMemberStore.isInAnyGroup(account.organizationId(), account.scimId());
    }
}
