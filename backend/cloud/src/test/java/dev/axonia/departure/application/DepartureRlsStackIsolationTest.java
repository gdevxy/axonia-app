package dev.axonia.departure.application;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.IsolationProbe;
import dev.axonia.departure.application.port.out.DepartureStore;
import dev.axonia.departure.application.port.out.ReturnStore;
import dev.axonia.departure.domain.DepartureReason;
import dev.axonia.identity.api.spi.PastMemberships;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Who sees and writes a departure, connected as {@code axonia_app}. */
class DepartureRlsStackIsolationTest extends DepartureTestSupport {

    @Autowired
    private DepartureStore departures;

    @Autowired
    private ReturnStore returns;

    @Autowired
    private PastMemberships pastMemberships;

    @Autowired
    private MemberRemovals removals;

    @Test
    @IsolationProbe("organization_departure")
    void aDepartureIsInvisibleToAnotherOrganization() throws SQLException {

        // given
        var company = company();
        var other = company();
        OrganizationScope.runAs(company, () -> departures.record(company, ALICE, DepartureReason.REMOVED));

        // when / then
        assertThat(OrganizationScope.runAs(company, () -> departures.reasonOf(company, ALICE)))
                .contains(DepartureReason.REMOVED);
        assertThat(OrganizationScope.runAs(other, () -> departures.reasonOf(company, ALICE))).isEmpty();
        assertThat(OrganizationScope.runAs(other, () -> departures.clear(company, ALICE))).isFalse();
        assertThatThrownBy(
                () -> OrganizationScope.runAs(other, () -> departures.record(company, BOB, DepartureReason.REMOVED)))
                .hasStackTraceContaining("row-level security");
    }

    @Test
    void aPersonReadsTheirOwnAcrossOrganizations() throws SQLException {

        // given
        var subject = "departure-everywhere";
        var first = company();
        var second = company();
        OrganizationScope.runAs(first, () -> departures.record(first, subject, DepartureReason.REMOVED));
        OrganizationScope.runAs(second, () -> departures.record(second, subject, DepartureReason.LEFT));

        // when
        List<String> actual = pastMemberships.of(subject);

        // then
        assertThat(actual).containsExactlyInAnyOrder(first, second);
        assertThat(pastMemberships.of("departure-nowhere")).isEmpty();
    }

    @Test
    void removingWritesUnderRowSecurity() throws SQLException {

        // given
        var company = company();
        member(company, ALICE);
        signInTo(company, OLIVIA);

        // when
        removals.remove(ALICE, false);

        // then
        assertThat(jdbc.queryForObject("SELECT current_user", Map.of(), String.class)).isEqualTo("axonia_app");
        assertThat(departures(company, ALICE, "REMOVED")).isOne();
    }

    @Test
    @IsolationProbe("organization_return")
    void aReturnIsInvisibleToAnotherOrganization() throws SQLException {

        // given
        var company = company();
        var other = company();
        OrganizationScope.runAs(company, () -> returns.record(company, ALICE));

        // when
        OrganizationScope.runAs(other, () -> returns.settled(company, ALICE));

        // then
        assertThat(OrganizationScope.runAs(company, () -> returns.pendingIn(company))).containsExactly(ALICE);
        assertThat(OrganizationScope.runAs(other, () -> returns.pendingIn(company))).isEmpty();
        assertThatThrownBy(() -> OrganizationScope.runAs(other, () -> returns.record(company, BOB)))
                .hasStackTraceContaining("row-level security");
    }
}
