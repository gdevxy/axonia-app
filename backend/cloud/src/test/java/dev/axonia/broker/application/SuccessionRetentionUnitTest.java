package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSuccessionLinkStore;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity.SsoConnectionEntityBuilder;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.adapter.out.persistence.SuccessionLinkEntity;
import dev.axonia.broker.adapter.out.persistence.SuccessionLinkRepository;
import dev.axonia.broker.domain.SuccessionMatchedBy;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The retention rule, against the real tables.
 *
 * <p>
 * The unit is built by hand around two autowired repositories rather than imported as a bean: a {@code @DataJdbcTest}
 * does not pick up a {@code @Component}, and importing it would mint a fresh Spring context against the shared
 * Testcontainers Postgres, which is how this suite falls over. Building it directly also hands the test the fixed
 * {@link Clock} and the retention period the rule turns on, which is the whole subject here.
 *
 * <p>
 * What this proves is the rule, not the Organization scoping: a {@code @DataJdbcTest} connects as the table owner and
 * therefore bypasses row-level security by ownership. The scoping is {@code SuccessionRetentionSweep}'s
 * {@code OrganizationScope.runAs}, which is ADR-0027's pattern rather than anything this test could observe.
 *
 * <p>
 * Every closed window here is given an end still in the future, which is what ending one early means. That is what
 * makes the anchor observable: an implementation reading {@code succession_closes_at} for a window somebody ended would
 * find a date nothing has aged past and purge nothing.
 */
class SuccessionRetentionUnitTest extends BrokerJdbcTestSupport {

    @Autowired
    private JdbcSsoConnectionStore ssoConnectionStore;

    @Autowired
    private JdbcSuccessionLinkStore successionLinkStore;

    private static final String ORGANIZATION = "default";
    /**
     * Deliberately years away from any date this suite will be run on. A fixture anchored near the authoring date would
     * let an implementation reading the wall clock - or SQL {@code now()} - satisfy every assertion below identically,
     * so the injected {@link Clock} would not be what makes this class green.
     */
    private static final Instant NOW = Instant.parse("2031-06-05T09:00:00Z");
    private static final Instant NOT_YET_LAPSED = NOW.plus(Duration.ofDays(60));

    @Autowired
    private SsoConnectionRepository connections;

    @Autowired
    private SuccessionLinkRepository links;

    private SuccessionRetentionUnit unit;

    @BeforeEach
    void buildTheUnit() {

        unit = new SuccessionRetentionUnit(ssoConnectionStore, successionLinkStore, Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofDays(90));
    }

    @Test
    void keepsTheRecordWhileMatchingIsStillRecent() {

        var connection = seedClosedConnection(NOW.minus(Duration.ofDays(30)));
        seedLink(connection, "sub-1");

        assertThat(unit.sweep(ORGANIZATION)).isZero();
        assertThat(links.countByOrganizationIdAndSsoConnectionId(ORGANIZATION, connection)).isEqualTo(1);
    }

    @Test
    void keepsTheTotalAndDropsTheRowsOnceItIsOld() {

        var connection = seedClosedConnection(NOW.minus(Duration.ofDays(120)));
        seedLink(connection, "sub-1");
        seedLink(connection, "sub-2");

        assertThat(unit.sweep(ORGANIZATION)).isEqualTo(1);

        assertThat(links.countByOrganizationIdAndSsoConnectionId(ORGANIZATION, connection)).isZero();
        assertThat(connections.findById(connection).orElseThrow().getSuccessionMatchedTotal()).isEqualTo(2L);
    }

    // A lapsed window has no closed_at and must still age out, from the end it was given.
    @Test
    void agesALapsedWindowFromItsOwnEnd() {

        var connection = seedLapsedConnection(NOW.minus(Duration.ofDays(120)));
        seedLink(connection, "sub-1");

        assertThat(unit.sweep(ORGANIZATION)).isEqualTo(1);
        assertThat(links.countByOrganizationIdAndSsoConnectionId(ORGANIZATION, connection)).isZero();
    }

    // Re-running must not overwrite a total with the zero its own first run produced.
    @Test
    void purgingTwiceWritesTheTotalOnce() {

        var connection = seedClosedConnection(NOW.minus(Duration.ofDays(120)));
        seedLink(connection, "sub-1");
        unit.sweep(ORGANIZATION);

        assertThat(unit.sweep(ORGANIZATION)).isZero();
        assertThat(connections.findById(connection).orElseThrow().getSuccessionMatchedTotal()).isEqualTo(1L);
    }

    /** Almost every connection is this one: nobody declared a succession for it, so it has no end to age from. */
    @Test
    void leavesAConnectionNobodyDeclaredASuccessionForAlone() {

        var connection = seedConnection(UnaryOperator.identity());

        assertThat(unit.sweep(ORGANIZATION)).isZero();
        assertThat(connections.findById(connection).orElseThrow().getSuccessionMatchedTotal()).isNull();
    }

    /**
     * The other half of {@code SuccessionService.declare} clearing the total: a connection given a NEW succession after
     * its first was purged has to age out again. Without the clearing, {@link SuccessionRetentionUnit#isDue} answers
     * false forever and the second migration's rows are kept indefinitely.
     */
    @Test
    void purgesASecondMigrationOnceItsOwnWindowIsOld() {

        var connection = seedClosedConnection(NOW.minus(Duration.ofDays(120)));
        seedLink(connection, "sub-1");
        unit.sweep(ORGANIZATION);

        // what declare() leaves behind: the total cleared, and a fresh window that has since ended
        connections.save(connections.findById(connection).orElseThrow().toBuilder().successionMatchedTotal(null)
                .successionClosedAt(NOW.minus(Duration.ofDays(100))).build());
        seedLink(connection, "sub-2");
        seedLink(connection, "sub-3");

        assertThat(unit.sweep(ORGANIZATION)).isEqualTo(1);

        assertThat(links.countByOrganizationIdAndSsoConnectionId(ORGANIZATION, connection)).isZero();
        assertThat(connections.findById(connection).orElseThrow().getSuccessionMatchedTotal()).isEqualTo(2L);
    }

    private Long seedClosedConnection(Instant closedAt) {

        return seedConnection(builder -> builder.successionClosesAt(NOT_YET_LAPSED).successionClosedAt(closedAt));
    }

    private Long seedLapsedConnection(Instant closesAt) {

        return seedConnection(builder -> builder.successionClosesAt(closesAt));
    }

    private Long seedConnection(UnaryOperator<SsoConnectionEntityBuilder> succession) {

        var builder = SsoConnectionEntity.builder().organizationId(ORGANIZATION).protocol("OIDC")
                .displayName("Acme Entra").status("ENABLED").emailDomains("acme.example")
                .keycloakIdpAlias("acme-entra");
        return connections.save(succession.apply(builder).build()).getId();
    }

    private void seedLink(Long connectionId, String userId) {

        links.save(SuccessionLinkEntity.builder().organizationId(ORGANIZATION).ssoConnectionId(connectionId)
                .userId(userId).matchedAddress(userId + "@acme-legacy.example")
                .matchedBy(SuccessionMatchedBy.EXACT_ADDRESS.name()).linkedAt(NOW.minus(Duration.ofDays(150))).build());
    }
}
