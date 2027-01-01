package dev.axonia.hub.application;

import java.util.Collection;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.CompanyNoticeStore;
import dev.axonia.organization.api.Organizations;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;

/**
 * The one notice everybody who stayed in a converted community gets: until they have seen it, and for nobody but
 * themselves. Where nothing was converted there is none.
 */
@Service
@RequiredArgsConstructor
public class CompanyNotices {

    private final CompanyNoticeStore store;
    private final Organizations organizations;

    @Transactional(readOnly = true)
    public Optional<CompanyNotice> mine() {

        var company = organizations.current();
        return store.communityNameFor(company.id(), CurrentToken.subject())
                .map(communityName -> new CompanyNotice(communityName, company.name()));
    }

    @Transactional
    public void seen() {

        store.remove(organizations.current().id(), CurrentToken.subject());
    }

    @Transactional
    public void announce(String organizationId, Collection<String> subjects, String communityName) {

        store.add(organizationId, subjects, communityName);
    }

    @Transactional
    public void withdraw(String organizationId, String subject) {

        store.remove(organizationId, subject);
    }
}
