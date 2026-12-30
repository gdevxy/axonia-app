package dev.axonia.identity.api;

import java.util.List;
import java.util.Set;

import dev.axonia.identity.api.spi.EndedMembershipPolicy;
import lombok.experimental.UtilityClass;

/** The real rule over a set of people a test may still change. */
@UtilityClass
public class FixedEndedMemberships {

    public static EndedMemberships none() {

        return new EndedMemberships(List.of());
    }

    public static EndedMemberships of(Set<String> subjects) {

        return new EndedMemberships(List.of(new EndedMembershipPolicy() {

            @Override
            public boolean hasEnded(String organizationId, String subject) {

                return subjects.contains(subject);
            }

            @Override
            public Set<String> endedIn(String organizationId) {

                return Set.copyOf(subjects);
            }
        }));
    }
}
