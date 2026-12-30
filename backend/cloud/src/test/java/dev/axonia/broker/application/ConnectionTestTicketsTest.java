package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.broker.adapter.out.persistence.ConnectionTestTicketRepository;
import dev.axonia.broker.adapter.out.persistence.JdbcConnectionTestTicketStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionDomainStore;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionDomainRepository;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.api.ConnectionTestOutcome;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.secret.TokenHasher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/**
 * Runs against the real table, because the guarantee the ticket carries is a storage one: the plaintext is never
 * written, and a row can be spent exactly once.
 *
 * <p>
 * What this cannot prove is the row-level security policy. {@code jdbc:tc} connects as the table owner, which bypasses
 * RLS by ownership, so the unscoped redeem lookup below would pass here even if the {@code auth_lookup} policy did not
 * exist at all. The policy pair is proved instead by {@code RlsIsolationTest}, which connects as {@code axonia_app} by
 * plain JDBC: {@code connectionTestTicketAuthLookupIsReadableWithoutScopeButNeverWritable} and
 * {@code connectionTestTicketWriteIsOrganizationIsolated}.
 */
class ConnectionTestTicketsTest extends BrokerJdbcTestSupport {

    @Autowired
    private JdbcSsoConnectionStore ssoConnectionStore;

    @Autowired
    private JdbcSsoConnectionDomainStore ssoConnectionDomainStore;

    @Autowired
    private JdbcConnectionTestTicketStore connectionTestTicketStore;

    private static final Instant NOW = Instant.parse("2026-09-05T10:00:00Z");
    private static final String ORG = "ticket-acme";
    private static final String BASE_ALIAS = "ticket-acme-entra";
    private static final String DERIVED_ALIAS = "ticket-acme-entra--eu-acme-example";

    @Autowired
    private ConnectionTestTicketRepository repository;

    @Autowired
    private SsoConnectionRepository connections;

    @Autowired
    private SsoConnectionDomainRepository routes;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private ConnectionTestTickets tickets;
    private Long connectionId;

    @BeforeEach
    void setUp() {

        tickets = ticketsAt(NOW);
        connectionId = connections.save(SsoConnectionEntity.builder().organizationId(ORG)
                .protocol(SsoProtocol.OIDC.name()).displayName("Acme Entra").status(SsoConnectionStatus.DRAFT.name())
                .emailDomains("acme.example").keycloakIdpAlias("ticket-acme-entra").build()).getId();
    }

    private ConnectionTestTickets ticketsAt(Instant instant) {

        return new ConnectionTestTickets(connectionTestTicketStore, ssoConnectionStore, ssoConnectionDomainStore,
                Clock.fixed(instant, ZoneOffset.UTC));
    }

    @Test
    void redeemsOnceAndOnlyOnce() {

        var plaintext = tickets.mint(ORG, connectionId, null).plaintext();

        assertThat(tickets.redeem(plaintext)).hasValueSatisfying(redeemed -> {
            assertThat(redeemed.organizationId()).isEqualTo(ORG);
            assertThat(redeemed.connectionId()).isEqualTo(connectionId);
        });
        assertThat(tickets.redeem(plaintext)).isEmpty();
    }

    @Test
    void refusesAnExpiredTicket() {

        var plaintext = tickets.mint(ORG, connectionId, null).plaintext();

        var afterTheWindow = ticketsAt(NOW.plus(ConnectionTestTickets.WINDOW).plus(Duration.ofSeconds(1)));

        assertThat(afterTheWindow.redeem(plaintext)).isEmpty();
    }

    /**
     * The loser of a concurrent redemption must be refused the same way every other caller is, because a 500 where the
     * others get an empty Optional says a ticket existed and was spent a moment ago.
     *
     * <p>
     * The interleaving is driven rather than raced: two OS threads cannot reach the same rows here, since
     * {@code @DataJdbcTest} runs the whole method in one rolled-back transaction. So the winner's write is injected
     * into the exact gap that produces the failure - between this caller's read and its own write - by a repository
     * that spends the ticket as it answers the lookup. Everything after that gap is the production path untouched: the
     * entity this caller holds is genuinely stale, the {@code UPDATE ... WHERE version = ?} genuinely matches no row,
     * and the {@link org.springframework.dao.OptimisticLockingFailureException} is genuinely raised by Spring Data
     * against the real table rather than stubbed.
     */
    @Test
    void refusesTheLoserOfARaceWithoutSayingItLost() {

        var plaintext = tickets.mint(ORG, connectionId, null).plaintext();

        var racing = mock(ConnectionTestTicketRepository.class, delegatesTo(repository));
        doAnswer(invocation -> {
            var found = repository.findByTokenHash(invocation.getArgument(0));
            found.ifPresent(winner -> repository.save(winner.toBuilder().redeemedAt(NOW).build()));
            return found;
        }).when(racing).findByTokenHash(anyString());

        var loser = new ConnectionTestTickets(new JdbcConnectionTestTicketStore(racing), ssoConnectionStore,
                ssoConnectionDomainStore, Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(loser.redeem(plaintext)).isEmpty();
        assertThat(repository.findByTokenHash(TokenHasher.sha256Hex(plaintext)).orElseThrow().getRedeemedAt())
                .isEqualTo(NOW);
    }

    /**
     * {@code connectionId} is resolved against {@code organizationId} rather than trusted to agree with it. A foreign
     * key is checked with row-level security bypassed, so an unresolved insert would land on another Organization's
     * connection and be refused only by the write policy - a difference an administrator could read as an existence
     * oracle over every connection id in the platform.
     */
    @Test
    void refusesToMintAgainstAnotherOrganizationsConnection() {

        var elsewhere = connections.save(SsoConnectionEntity.builder().organizationId("ticket-globex")
                .protocol(SsoProtocol.OIDC.name()).displayName("Globex Entra").status(SsoConnectionStatus.DRAFT.name())
                .emailDomains("globex.example").keycloakIdpAlias("ticket-globex-entra").build()).getId();

        assertThatThrownBy(() -> tickets.mint(ORG, elsewhere, null)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> tickets.mint(ORG, -1L, null)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void refusesAnUnknownTicket() {

        assertThat(tickets.redeem(ConnectionTestTickets.PREFIX + "nothing")).isEmpty();
    }

    @Test
    void refusesAnAbsentTicket() {

        assertThat(tickets.redeem(null)).isEmpty();
        assertThat(tickets.redeem("  ")).isEmpty();
    }

    @Test
    void storesOnlyTheHash() {

        var minted = tickets.mint(ORG, connectionId, null);
        var plaintext = minted.plaintext();

        var stored = repository.findByTokenHash(TokenHasher.sha256Hex(plaintext)).orElseThrow();

        assertThat(plaintext).startsWith(ConnectionTestTickets.PREFIX);
        assertThat(stored.getTokenHash()).isNotEqualTo(plaintext).isEqualTo(TokenHasher.sha256Hex(plaintext));
        assertThat(stored.getSsoConnectionId()).isEqualTo(connectionId);
        assertThat(stored.getKeycloakIdpAlias()).isEqualTo(BASE_ALIAS);
        assertThat(stored.getExpiresAt()).isEqualTo(NOW.plus(ConnectionTestTickets.WINDOW));
        assertThat(stored.getRedeemedAt()).isNull();
    }

    /** Absent means the connection's base alias; so does blank. */
    @Test
    void mintsForTheBaseAliasWhenNoneIsNamed() {

        assertThat(tickets.redeem(tickets.mint(ORG, connectionId, null).plaintext()))
                .hasValueSatisfying(redeemed -> assertThat(redeemed.alias()).isEqualTo(BASE_ALIAS));
        assertThat(tickets.redeem(tickets.mint(ORG, connectionId, "  ").plaintext()))
                .hasValueSatisfying(redeemed -> assertThat(redeemed.alias()).isEqualTo(BASE_ALIAS));
        assertThat(tickets.redeem(tickets.mint(ORG, connectionId, BASE_ALIAS).plaintext()))
                .hasValueSatisfying(redeemed -> assertThat(redeemed.alias()).isEqualTo(BASE_ALIAS));
    }

    /** A row's "Test sign-in" mints for that route's own alias, and the spent ticket says which one. */
    @Test
    void mintsForADerivedAliasTheConnectionRoutes() {

        routes.save(route(connectionId, "eu.acme.example", DERIVED_ALIAS));

        var minted = tickets.mint(ORG, connectionId, DERIVED_ALIAS);

        var stored = repository.findByTokenHash(TokenHasher.sha256Hex(minted.plaintext())).orElseThrow();
        assertThat(stored.getKeycloakIdpAlias()).isEqualTo(DERIVED_ALIAS);
        assertThat(tickets.redeem(minted.plaintext())).hasValueSatisfying(redeemed -> {
            assertThat(redeemed.connectionId()).isEqualTo(connectionId);
            assertThat(redeemed.alias()).isEqualTo(DERIVED_ALIAS);
        });
    }

    /**
     * The alias is the caller's to name but not to invent: a name this connection routes nothing through - a stranger,
     * a sibling connection's base alias, or a sibling's route - is refused, and no row is written for it. Otherwise a
     * ticket could authorise a verdict about a route the connection does not hold, or about another connection's.
     */
    @Test
    void refusesAnAliasTheConnectionDoesNotRoute() {

        var sibling = connections.save(SsoConnectionEntity.builder().organizationId(ORG)
                .protocol(SsoProtocol.OIDC.name()).displayName("Acme Okta").status(SsoConnectionStatus.ENABLED.name())
                .emailDomains("okta.acme.example").keycloakIdpAlias("ticket-acme-okta").build()).getId();
        routes.save(route(sibling, "okta.acme.example", "ticket-acme-okta--okta-acme-example"));

        assertThatThrownBy(() -> tickets.mint(ORG, connectionId, "ticket-acme-nobody"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> tickets.mint(ORG, connectionId, "ticket-acme-okta"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> tickets.mint(ORG, connectionId, "ticket-acme-okta--okta-acme-example"))
                .isInstanceOf(ValidationException.class);

        var written = jdbc.queryForObject(
                "SELECT count(*) FROM sso_connection_test_ticket WHERE organization_id = :org", Map.of("org", ORG),
                Integer.class);
        assertThat(written).isZero();
    }

    private static SsoConnectionDomainEntity route(Long connectionId, String domain, String alias) {

        return SsoConnectionDomainEntity.builder().ssoConnectionId(connectionId).organizationId(ORG).domain(domain)
                .keycloakIdpAlias(alias).build();
    }

    /**
     * The expiry handed back is the one written on the row, not a second reading of the clock: the console counts down
     * to it, and a later instant would show a link as live after it had already stopped working.
     */
    @Test
    void handsBackTheExpiryItStored() {

        var minted = tickets.mint(ORG, connectionId, null);

        var stored = repository.findByTokenHash(TokenHasher.sha256Hex(minted.plaintext())).orElseThrow();

        assertThat(minted.expiresAt()).isEqualTo(stored.getExpiresAt());
    }

    /**
     * The verdict is stored as the enum's own name in a {@code varchar(16)} column, so a value that does not fit would
     * be truncated or refused at the moment a test result is recorded rather than when it is added here.
     */
    @Test
    void everyOutcomeFitsTheColumnThatStoresIt() {

        var width = jdbc.queryForObject(
                "SELECT character_maximum_length FROM information_schema.columns WHERE table_schema = 'public' "
                        + "AND table_name = 'sso_connection' AND column_name = 'last_test_outcome'",
                Map.of(), Integer.class);

        assertThat(ConnectionTestOutcome.values())
                .allSatisfy(outcome -> assertThat(outcome.name()).hasSizeLessThanOrEqualTo(width));
    }
}
