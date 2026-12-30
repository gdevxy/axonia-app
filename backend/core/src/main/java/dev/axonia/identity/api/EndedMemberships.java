package dev.axonia.identity.api;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import dev.axonia.identity.api.spi.EndedMembershipPolicy;
import lombok.RequiredArgsConstructor;

/** Every contributor's answer to whose membership has ended, taken together. */
@Component
@RequiredArgsConstructor
public class EndedMemberships {

    private final List<EndedMembershipPolicy> policies;

    public boolean hasEnded(String organizationId, String subject) {

        return policies.stream().anyMatch(policy -> policy.hasEnded(organizationId, subject));
    }

    public Set<String> endedIn(String organizationId) {

        return policies.stream().flatMap(policy -> policy.endedIn(organizationId).stream())
                .collect(Collectors.toUnmodifiableSet());
    }
}
