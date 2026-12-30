package dev.axonia.departure.adapter.out.identity;

import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.identity.api.spi.EndedMembershipPolicy;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class DepartedMembers implements EndedMembershipPolicy {

    private final DepartureStore departures;

    @Override
    @Transactional(readOnly = true)
    public boolean hasEnded(String organizationId, String subject) {

        return departures.reasonOf(organizationId, subject).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<String> endedIn(String organizationId) {

        return departures.subjectsOutOf(organizationId);
    }
}
