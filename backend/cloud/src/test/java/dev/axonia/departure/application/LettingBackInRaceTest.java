package dev.axonia.departure.application;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.context.ApplicationEventPublisher;

import dev.axonia.access.api.AccessSeeding;
import dev.axonia.access.api.OrganizationOwners;
import dev.axonia.community.api.Memberships;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.departure.domain.DepartureReason;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** What happens between the steps of letting somebody back in, which no single transaction holds together. */
@MockitoSettings
class LettingBackInRaceTest {

    @Mock
    private DepartureStore departures;

    @Mock
    private ReturnStore returns;

    @Mock
    private CurrentDepartures current;

    @Mock
    private OrganizationRegistry organizations;

    @Mock
    private OrganizationOwners owners;

    @Mock
    private AccessSeeding access;

    @Mock
    private Memberships memberships;

    @Mock
    private MemberActivation activation;

    @Mock
    private LimitedIdentityMembership identityMembership;

    @Mock
    private MemberReturn memberReturn;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private DepartureService sut;

    @Test
    void anOrganizationDeletedMeanwhileIsNotFound() {

        // given
        when(current.reasonOf("rust-hub", "alice")).thenReturn(Optional.of(DepartureReason.REMOVED));
        doThrow(new NotFoundException("Organization not found: rust-hub")).when(identityMembership)
                .addAheadOfReturn("rust-hub", "alice");

        // when / then
        assertThatThrownBy(() -> sut.letBackIn("rust-hub", "alice")).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(memberReturn);
    }

    /** The person is back by then, so a confirmation the identity provider refuses is no failure of the request. */
    @Test
    void aFailedConfirmationDoesNotFailTheReturn() {

        // given
        when(current.reasonOf("rust-hub", "alice")).thenReturn(Optional.of(DepartureReason.REMOVED));
        when(identityMembership.confirm("rust-hub", "alice")).thenThrow(new IllegalStateException("kc down"));

        // when / then
        assertThatCode(() -> sut.letBackIn("rust-hub", "alice")).doesNotThrowAnyException();
        verify(memberReturn).letBackIn("rust-hub", "alice");
    }
}
