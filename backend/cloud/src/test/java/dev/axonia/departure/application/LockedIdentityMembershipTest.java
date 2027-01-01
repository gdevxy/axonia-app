package dev.axonia.departure.application;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.api.IdentityOrganizations;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.departure.domain.DepartureReason;
import dev.axonia.organization.api.Organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class LockedIdentityMembershipTest {

    private static final Organization NORTHWIND = Organization.builder().id("northwind").name("Northwind").build();

    @Mock
    private IdentityStep step;

    @Mock
    private DepartureStore departures;

    @Mock
    private ReturnStore returns;

    @Mock
    private IdentityOrganizations identityOrganizations;

    @InjectMocks
    private LockedIdentityMembership sut;

    @Test
    void somebodyWhoJoinedIsAdded() {

        // given
        when(step.begin("northwind", "alice")).thenReturn(Optional.of(NORTHWIND));
        when(departures.reasonOf("northwind", "alice")).thenReturn(Optional.empty());
        when(identityOrganizations.ensureHubOrganization("northwind", "Northwind")).thenReturn("kc-1");

        // when
        var actual = sut.confirm("northwind", "alice");

        // then
        assertThat(actual).isTrue();
        verify(identityOrganizations).addMember("kc-1", "alice");
        verify(returns).settled("northwind", "alice");
    }

    @Test
    void somebodyOutAgainMeanwhileIsNotAdded() {

        // given
        when(step.begin("northwind", "alice")).thenReturn(Optional.of(NORTHWIND));
        when(departures.reasonOf("northwind", "alice")).thenReturn(Optional.of(DepartureReason.REMOVED));

        // when
        var actual = sut.confirm("northwind", "alice");

        // then
        assertThat(actual).isTrue();
        verifyNoInteractions(identityOrganizations);
    }

    @Test
    void anOrganizationThatIsGoneStaysGone() {

        // given
        when(step.begin("northwind", "alice")).thenReturn(Optional.empty());

        // when
        var actual = sut.confirm("northwind", "alice");

        // then
        assertThat(actual).isFalse();
        verifyNoInteractions(identityOrganizations);
    }
}
