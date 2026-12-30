package dev.axonia.departure.adapter.out.identity;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.identity.api.spi.PastMemberships;
import dev.axonia.shared.api.tenancy.SubjectScope;
import lombok.RequiredArgsConstructor;

/** Reads across Organizations, which only the person's own scope allows. */
@Component
@RequiredArgsConstructor
class DepartedOrganizations implements PastMemberships {

    private final DepartureStore departures;

    @Override
    public List<String> of(String subject) {

        return SubjectScope.runAs(subject, () -> departures.organizationsDepartedBy(subject));
    }
}
