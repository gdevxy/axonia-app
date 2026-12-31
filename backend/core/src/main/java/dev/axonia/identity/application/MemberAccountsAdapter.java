package dev.axonia.identity.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.identity.api.MemberPresence;
import dev.axonia.identity.api.MemberPresence.Presence;
import dev.axonia.identity.api.pat.MemberAccounts;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class MemberAccountsAdapter implements MemberAccounts {

    private final MemberPresence presence;

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(String organizationId, String userId) {
        return presence.of(organizationId, userId) == Presence.IN;
    }
}
