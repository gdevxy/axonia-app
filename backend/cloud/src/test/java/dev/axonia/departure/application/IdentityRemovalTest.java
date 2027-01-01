package dev.axonia.departure.application;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** What becomes of a removal the identity provider did not take. */
class IdentityRemovalTest extends DepartureTestSupport {

    @Autowired
    private MemberRemovals removals;

    @Autowired
    private IdentityRemoval identityRemoval;

    @Autowired
    private IdentityCatchUpSweep sut;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private ApplicationEventPublisher events;

    @Test
    void aRemovalTheIdentityProviderMissedIsRepeatedUntilItIsTaken() throws SQLException {

        // given
        var company = companyWithoutAliceWhileTheIdentityProviderIsDown();
        assertThat(pending(company)).isOne();

        // when
        sut.tick();
        assertThat(pending(company)).isOne();
        doNothing().when(identityOrganizations).removeMember(company, ALICE);
        sut.tick();

        // then
        assertThat(pending(company)).isZero();
    }

    @Test
    void aRemovalTheIdentityProviderTookIsNotRepeated() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);
        removals.remove(ALICE, false);
        assertThat(pending(company)).isZero();
        clearInvocations(identityOrganizations);

        // when
        sut.tick();

        // then
        verify(identityOrganizations, never()).removeMember(company, ALICE);
    }

    /** The sweep listed them, and an Owner let them back in before it came to them. */
    @Test
    void somebodyLetBackInMeanwhileIsNotRemovedAfterwards() throws SQLException {

        // given
        var company = companyWithoutAliceWhileTheIdentityProviderIsDown();
        removals.letBackIn(ALICE);
        clearInvocations(identityOrganizations);

        // when
        OrganizationScope.runAs(company, () -> identityRemoval.catchUp(company, ALICE));

        // then
        verify(identityOrganizations, never()).removeMember(company, ALICE);
    }

    /** They were let back in between the commit that ended their membership and what follows it. */
    @Test
    void somebodyBackByTheTimeTheIdentityProviderIsToldStaysThere() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);

        // when
        OrganizationScope.runAs(company, () -> new TransactionTemplate(transactions)
                .executeWithoutResult(_ -> events.publishEvent(new IdentityMembershipOutdated(company, ALICE))));

        // then
        verify(identityOrganizations, never()).removeMember(company, ALICE);
    }

    /** Nothing is kept of somebody who is gone altogether. What a directory said of them stays the directory's. */
    @ParameterizedTest
    @CsvSource({"LEFT, 0", "REMOVED, 0", "DIRECTORY, 1"})
    void aDepartureGoesWithTheAccount(String reason, long kept) throws SQLException {

        // given
        var company = company();
        asOwner("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) "
                + "VALUES ('%s', '%s', '%s', now())".formatted(company, ALICE, reason));
        when(identityOrganizations.isAccountGone(ALICE)).thenReturn(true);

        // when
        sut.tick();

        // then
        assertThat(rows("organization_departure", "subject", company, ALICE)).isEqualTo(kept);
        assertThat(pending(company)).isZero();
    }

    @Test
    void aDepartureStaysWhileTheIdentityProviderCannotSayWhetherTheAccountIsThere() throws SQLException {

        // given
        var company = company();
        asOwner("INSERT INTO organization_departure (organization_id, subject, reason, departed_at) "
                + "VALUES ('%s', '%s', 'REMOVED', now())".formatted(company, ALICE));
        when(identityOrganizations.isAccountGone(ALICE)).thenThrow(new IllegalStateException("kc down"));

        // when
        sut.tick();

        // then
        assertThat(departures(company, ALICE, "REMOVED")).isOne();
        assertThat(pending(company)).isOne();
    }

    private String companyWithoutAliceWhileTheIdentityProviderIsDown() throws SQLException {

        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);
        doThrow(new IllegalStateException("kc down")).when(identityOrganizations).removeMember(company, ALICE);
        removals.remove(ALICE, false);
        return company;
    }

    private static long pending(String company) throws SQLException {

        return countAsOwner(
                "SELECT count(*) FROM organization_departure WHERE organization_id = '%s' AND identity_pending"
                        .formatted(company));
    }
}
