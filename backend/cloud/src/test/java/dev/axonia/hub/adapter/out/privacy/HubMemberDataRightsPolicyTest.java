package dev.axonia.hub.adapter.out.privacy;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.web.client.RestClientException;

import dev.axonia.broker.api.AccountOwnership;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.organization.api.Organization;
import dev.axonia.organization.api.OrganizationKind;
import dev.axonia.organization.api.Organizations;
import dev.axonia.privacy.api.spi.PersonRights;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class HubMemberDataRightsPolicyTest {

    private static final String ALICE = "alice";

    @Mock
    private Organizations organizations;

    @Mock
    private AccountOwnership ownership;

    @Mock
    private AccountOwnership.Account account;

    @Mock
    private MemberActivation members;

    @InjectMocks
    private HubMemberDataRightsPolicy sut;

    @Test
    void aHubsMembersExerciseTheirOwnDataRightsWhoeverTheirAccountBelongsTo() {

        givenKind("rust-hub", OrganizationKind.HUB);

        assertThat(alice().exercisedIn("rust-hub")).isTrue();
        assertThat(alice().erasedAfterLeaving("rust-hub")).isTrue();
        assertThat(alice().membershipEndedIn("rust-hub")).isFalse();
        assertThat(sut.exportedByTheOrganization("rust-hub")).contains(false);
        verifyNoInteractions(account, members);
    }

    @Test
    void aCompanysMemberWhoOwnsTheirAccountExercisesTheirOwn() {

        givenKind("northwind", OrganizationKind.ENTERPRISE);
        when(account.vouchedBy("northwind")).thenReturn(false);
        when(account.ownedByPerson()).thenReturn(true);

        assertThat(alice().ownsAccount()).isTrue();
        assertThat(alice().exercisedIn("northwind")).isTrue();
        assertThat(sut.exportedByTheOrganization("northwind")).contains(true);
    }

    @Test
    void aCompanyThatVouchesExercisesThemAndKeepsItsRows() {

        givenKind("northwind", OrganizationKind.ENTERPRISE);
        when(account.vouchedBy("northwind")).thenReturn(true);

        assertThat(alice().exercisedIn("northwind")).isFalse();
        assertThat(alice().erasedAfterLeaving("northwind")).isFalse();
    }

    @Test
    void anAccountThatIsNotThePersonsExercisesNothingInACompanyUntilItIsLeft() {

        givenKind("northwind", OrganizationKind.ENTERPRISE);
        when(account.vouchedBy("northwind")).thenReturn(false);
        when(account.ownedByPerson()).thenReturn(false);

        assertThat(alice().ownsAccount()).isFalse();
        assertThat(alice().exercisedIn("northwind")).isFalse();
        assertThat(alice().erasedAfterLeaving("northwind")).isTrue();
    }

    @Test
    void aCompanysDirectoryEndsAMembership() {

        givenKind("northwind", OrganizationKind.ENTERPRISE);
        when(members.isDeactivatedByDirectory("northwind", ALICE)).thenReturn(true, false);

        assertThat(alice().membershipEndedIn("northwind")).isTrue();
        assertThat(alice().membershipEndedIn("northwind")).isFalse();
    }

    @Test
    void anOrganizationTheRegistryDoesNotHoldGivesNoRights() {

        when(organizations.byId("gone")).thenReturn(Optional.empty());

        assertThat(alice().exercisedIn("gone")).isFalse();
        assertThat(alice().membershipEndedIn("gone")).isFalse();
        assertThat(alice().erasedAfterLeaving("gone")).isFalse();
        assertThat(sut.exportedByTheOrganization("gone")).isEmpty();
        verifyNoInteractions(account, members);
    }

    @Test
    void anOwnershipThatCannotBeReadIsNeverGuessed() {

        givenKind("northwind", OrganizationKind.ENTERPRISE);
        when(account.vouchedBy("northwind")).thenThrow(new RestClientException("down"));

        assertThatThrownBy(() -> alice().exercisedIn("northwind")).isInstanceOf(RestClientException.class);
    }

    private PersonRights alice() {

        lenient().when(ownership.of(ALICE)).thenReturn(account);
        return sut.rightsOf(ALICE).orElseThrow();
    }

    private void givenKind(String organizationId, OrganizationKind kind) {

        when(organizations.byId(organizationId))
                .thenReturn(Optional.of(Organization.builder().id(organizationId).name("Any").kind(kind).build()));
    }
}
