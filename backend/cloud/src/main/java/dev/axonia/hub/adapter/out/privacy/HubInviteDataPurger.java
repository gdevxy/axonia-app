package dev.axonia.hub.adapter.out.privacy;

import org.springframework.stereotype.Component;

import dev.axonia.hub.adapter.out.persistence.CommunityInviteRepository;
import dev.axonia.shared.api.personaldata.OrganizationDataPurger;
import lombok.RequiredArgsConstructor;

/** Hub deletion's invite slice: old links dead-end, and a reclaimed address starts with zero invites. */
@Component
@RequiredArgsConstructor
public class HubInviteDataPurger implements OrganizationDataPurger {

    private final CommunityInviteRepository repository;

    @Override
    public void purge(String organizationId) {

        repository.deleteByOrganizationId(organizationId);
    }
}
