package dev.axonia.broker.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import dev.axonia.broker.application.port.out.ConnectionTestTicketStore;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.ConnectionTestTicketRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.secret.TokenHasher;
import dev.axonia.shared.api.tenancy.OrganizationScope;
import lombok.RequiredArgsConstructor;

/**
 * The credential that authorises recording a sign-in test's verdict.
 *
 * <p>
 * It exists because of an ordering problem rather than a permissions one. Keycloak refuses to start a second browser
 * session in a realm where one is already held, so a sign-in test cannot run in a browser that is already signed in to
 * axonia. It has to run somewhere the administrator is not: a private window, or a colleague's browser in the
 * customer's directory. There is no axonia session in that browser at all, so there is no {@code sso:write} to gate the
 * write with, and there never was going to be. Authorisation is captured before the walk begins instead, while the
 * administrator is still authenticated.
 *
 * <p>
 * Opaque, stored hashed, expiring, redeemable once. What it is not is a session - it authorises exactly one write about
 * exactly one route of one connection, and carries no identity. That is what makes it safe to put in a link and hand to
 * somebody in the customer's directory who holds no axonia standing at all.
 *
 * <p>
 * Neither method is {@code @Transactional}. The write policy on the row is Organization-scoped, and
 * {@code app.current_org} is chosen when a transaction acquires its connection, so {@link OrganizationScope#runAs} MUST
 * wrap the transactional entry point rather than sit inside one: an annotation here would open the transaction around
 * {@code runAs} and Postgres would reject the row. Each write is a single statement and needs no transaction of its
 * own. The lookup carries no scope at all, because resolving a ticket happens before any Organization is in scope -
 * which is what the table's {@code auth_lookup} policy is for - and the read and the write that spends it are safe
 * apart because the entity is versioned: two callers racing one ticket both update {@code WHERE version = ?}, so the
 * loser fails rather than a second verdict being authorised.
 */
@Component
@RequiredArgsConstructor
public class ConnectionTestTickets {

    /** Long enough to walk to another browser and sign in; short enough that a leaked link is spent. */
    public static final Duration WINDOW = Duration.ofMinutes(15);

    static final String PREFIX = "axt_";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int SECRET_BYTES = 32;

    private final ConnectionTestTicketStore repository;
    private final SsoConnectionStore connections;
    private final SsoConnectionDomainStore routes;
    private final Clock clock;

    /**
     * Mints a ticket for one route of one connection and returns the plaintext, which is never stored and never shown
     * twice.
     *
     * <p>
     * The connection is resolved by {@code (organizationId, id)} first, rather than the two parameters being trusted to
     * agree. A foreign key is checked with row-level security bypassed, so an insert naming another Organization's
     * connection id would succeed against the constraint and be caught only by the write policy - and the difference
     * between "the constraint refused it" and "the policy refused it" is an existence oracle over every connection id
     * in the platform. Answering {@link NotFoundException} identically for an id that does not exist and one that
     * belongs to somebody else closes that, and puts the guarantee in the credential rather than in a caller.
     *
     * <p>
     * {@code alias} names which of the connection's routes the test is for; see {@link #aliasUnderTest}. Absent or null
     * means the connection's base alias.
     *
     * <p>
     * The expiry travels back with the plaintext rather than being recomputed by the caller, so the instant the console
     * counts down to is the one the row was written with. Two reads of the same clock would be two instants, and the
     * later of them would show a link as live after it had stopped working.
     */
    public MintedTicket mint(String organizationId, Long connectionId, String alias) {

        var connection = connections.findByOrganizationIdAndId(organizationId, connectionId)
                .orElseThrow(() -> new NotFoundException("SSO connection not found: " + connectionId));
        var routeAlias = aliasUnderTest(connection, alias);

        var plaintext = randomSecret();
        var ticket = ConnectionTestTicketRecord.builder().organizationId(organizationId)
                .ssoConnectionId(connection.getId()).keycloakIdpAlias(routeAlias)
                .tokenHash(TokenHasher.sha256Hex(plaintext)).expiresAt(clock.instant().plus(WINDOW)).build();
        OrganizationScope.runAs(organizationId, () -> repository.save(ticket));

        return new MintedTicket(plaintext, ticket.getExpiresAt());
    }

    /**
     * The alias this ticket authorises a verdict about. The caller may name it but may not invent it: every routable
     * domain has an identity provider of its own, so a ticket for an alias this connection does not route would
     * authorise a verdict about nothing - or, worse, about a sibling connection's route, since a route row is looked up
     * by Organization and alias alone. Refused as a {@link ValidationException} rather than silently downgraded to the
     * base alias, because a row's "Test sign-in" that quietly tested another route would be the lie this whole item
     * exists to remove.
     */
    private String aliasUnderTest(SsoConnectionRecord connection, String alias) {

        if (alias == null || alias.isBlank() || alias.equals(connection.getKeycloakIdpAlias())) {
            return connection.getKeycloakIdpAlias();
        }
        var routed = routes.findByOrganizationIdAndKeycloakIdpAlias(connection.getOrganizationId(), alias)
                .filter(route -> route.getSsoConnectionId().equals(connection.getId())).isPresent();
        if (!routed) {
            throw new ValidationException("SSO_TEST_ROUTE_UNKNOWN",
                    "The connection routes nothing through the alias " + alias + ".");
        }
        return alias;
    }

    /**
     * Spends a ticket. A ticket already redeemed, expired, absent or unknown answers empty rather than throwing: all of
     * them mean the same thing to the caller, which is that this verdict may not be recorded, and distinguishing them
     * for an unauthenticated caller would say whether a ticket ever existed.
     *
     * <p>
     * The loser of a concurrent redemption is one more of them. Its {@code @Version} update matches no row and Spring
     * Data raises {@link OptimisticLockingFailureException} out of {@link #spend}, which is the single-use guarantee
     * working rather than a fault - but letting it escape would answer that one caller with a 500 where every other
     * refusal is an empty Optional, and a 500 here means "a ticket existed and somebody spent it a moment ago". So it
     * is caught and answered the same way, which is also simply true: this caller may not record a verdict.
     */
    public Optional<RedeemedTicket> redeem(String plaintext) {

        if (plaintext == null || plaintext.isBlank()) {
            return Optional.empty();
        }
        try {
            return repository.findByTokenHash(TokenHasher.sha256Hex(plaintext)).filter(this::isRedeemable)
                    .map(this::spend);
        } catch (OptimisticLockingFailureException lostTheRace) {
            return Optional.empty();
        }
    }

    private boolean isRedeemable(ConnectionTestTicketRecord ticket) {

        return ticket.getRedeemedAt() == null && ticket.getExpiresAt().isAfter(clock.instant());
    }

    private RedeemedTicket spend(ConnectionTestTicketRecord ticket) {

        var spent = ticket.toBuilder().redeemedAt(clock.instant()).build();
        OrganizationScope.runAs(ticket.getOrganizationId(), () -> repository.save(spent));

        return new RedeemedTicket(ticket.getOrganizationId(), ticket.getSsoConnectionId(),
                ticket.getKeycloakIdpAlias());
    }

    private static String randomSecret() {

        var bytes = new byte[SECRET_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** A freshly minted ticket: the plaintext, which is shown once and never stored, and when it stops working. */
    public record MintedTicket(String plaintext, Instant expiresAt) {
    }

    /**
     * What a spent ticket authorises: one verdict, about one route of one connection, in one Organization.
     * {@code alias} is where the verdict lands and the alias the returning token has to name.
     */
    public record RedeemedTicket(String organizationId, Long connectionId, String alias) {
    }
}
