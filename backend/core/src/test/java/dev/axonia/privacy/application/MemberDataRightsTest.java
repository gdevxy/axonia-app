package dev.axonia.privacy.application;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.axonia.privacy.api.spi.MemberDataRightsPolicy;
import dev.axonia.privacy.api.spi.PersonRights;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MemberDataRightsTest {

    private final MemberDataRightsPolicy policy = mock(MemberDataRightsPolicy.class);

    @Test
    void withNoPolicyEverythingIsTheOrganizations() {

        var sut = new MemberDataRights(List.of());

        assertThat(sut.of("alice")).satisfies(rights -> {
            assertThat(rights.ownsAccount()).isFalse();
            assertThat(rights.exercisedIn("acme")).isFalse();
            assertThat(rights.membershipEndedIn("acme")).isFalse();
            assertThat(rights.erasedAfterLeaving("acme")).isFalse();
        });
        assertThat(sut.exportedByTheOrganization("acme")).isTrue();
    }

    @Test
    void aPolicyWithNothingToSayLeavesTheEnterpriseAnswer() {

        when(policy.rightsOf("alice")).thenReturn(Optional.empty());
        when(policy.exportedByTheOrganization("acme")).thenReturn(Optional.empty());
        var sut = new MemberDataRights(List.of(policy));

        assertThat(sut.of("alice")).isSameAs(PersonRights.NONE);
        assertThat(sut.exportedByTheOrganization("acme")).isTrue();
    }

    @Test
    void aPolicyThatAnswersDecides() {

        var rights = StubbedPersonRights.exercisedOnlyIn("self-serve");
        when(policy.rightsOf("alice")).thenReturn(Optional.of(rights));
        when(policy.exportedByTheOrganization("self-serve")).thenReturn(Optional.of(false));
        var sut = new MemberDataRights(List.of(policy));

        assertThat(sut.of("alice")).isSameAs(rights);
        assertThat(sut.exportedByTheOrganization("self-serve")).isFalse();
    }
}
