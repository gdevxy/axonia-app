package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.access.api.AuthorizationGate;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin;
import dev.axonia.broker.application.port.out.IdentityBrokerAdmin.BrokerRerouteSpec;
import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.ConnectionSuccession;
import dev.axonia.broker.domain.ProvedDomain;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import dev.axonia.organization.api.OrganizationRegistry;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * The backend half of the succession's security argument.
 *
 * <p>
 * {@code SuccessionLinkAuthenticator} matches an arriving member by email address, and what keeps that from being
 * {@code idp-auto-link} is the clause requiring the candidate to already hold a federated identity on an alias of the
 * <em>predecessor</em> connection. The authenticator cannot check that the predecessor belongs to the same
 * Organization, because {@code RealmConnections.byAlias} is realm-wide and organization-blind, so the two validations
 * that make the clause true are here: a predecessor resolved only through an organization-scoped read, and a connection
 * that may not succeed itself. Weaken either and the feature becomes an account-takeover primitive.
 *
 * <p>
 * The two repositories are mocked, but stubbed as small stores rather than as single answers. Every drive below either
 * declares and then closes, or writes a row and then reads it back through the very same code the write went through,
 * and a mock answering one fixed value would make each of those pass on the previous state rather than on the state the
 * write produced. {@link ConnectionRouting} is real over the store for the reason the neighbouring
 * {@code SsoConnectionServiceTest} keeps it real: what reaches the broker is the behaviour being pinned, not a stub's
 * restatement of it.
 */
@MockitoSettings
class SuccessionServiceTest {

    private static final String ORG = "default";
    private static final String OTHER_ORG = "other-org";
    private static final Instant NOW = Instant.parse("2026-09-10T09:00:00Z");
    private static final Instant FUTURE = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant PAST = Instant.parse("2026-08-01T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private SsoConnectionStore repository;

    @Mock
    private SsoConnectionDomainStore domainRepository;

    @Mock
    private SuccessionLinkStore linkRepository;

    @Mock
    private IdentityBrokerAdmin brokerAdmin;

    @Mock
    private MemberIdentityLinks memberIdentityLinks;

    @Mock
    private UserDirectory directory;

    @Mock
    private AuthorizationGate gate;

    @Mock
    private ClaimsReader claimsReader;

    @Mock
    private EmailDomainClaims emailDomainClaims;

    private final Map<Long, SsoConnectionRecord> connections = new LinkedHashMap<>();
    private final List<SsoConnectionDomainRecord> routeRows = new ArrayList<>();
    private final List<String> verifiedDomains = new ArrayList<>();
    private final List<SuccessionLinkRecord> linkRows = new ArrayList<>();

    private SuccessionService sut;

    @BeforeEach
    void setUp() {

        var routing = new ConnectionRouting(domainRepository, emailDomainClaims, organizationId -> {
        }, mock(EmailDomainRelease.class), mock(OrganizationRegistry.class));
        sut = new SuccessionService(repository, domainRepository, linkRepository,
                new SuccessionLinks(linkRepository, routing, memberIdentityLinks, directory), routing, brokerAdmin,
                gate, claimsReader, CLOCK);

        lenient().when(claimsReader.read())
                .thenReturn(IdentityClaims.builder().organizationId(ORG).userId("u1").build());
        lenient().when(directory.byIds(anyString(), any()))
                .thenAnswer(
                        call -> call
                                .<List<String>>getArgument(1).stream().map(id -> new DirectoryUser(id,
                                        DirectoryUser.DELETED_MEMBER_LABEL, null, null, null, MemberStatus.ERASED))
                                .toList());
        lenient().when(emailDomainClaims.provedDomainsOf(anyString()))
                .thenAnswer(inv -> verifiedDomains.stream().map(ProvedDomain::byRecord).toList());
        lenient().when(repository.findByOrganizationIdAndId(anyString(), anyLong()))
                .thenAnswer(inv -> Optional.ofNullable(connections.get((Long) inv.getArgument(1)))
                        .filter(c -> c.getOrganizationId().equals(inv.getArgument(0))));
        lenient().when(repository.findByOrganizationIdAndSucceedsConnectionId(anyString(), anyLong()))
                .thenAnswer(inv -> connections.values().stream()
                        .filter(c -> c.getOrganizationId().equals(inv.getArgument(0)))
                        .filter(c -> Objects.equals(c.getSucceedsConnectionId(), inv.getArgument(1))).toList());
        lenient().when(repository.save(any())).thenAnswer(inv -> {
            SsoConnectionRecord saved = inv.getArgument(0);
            connections.put(saved.getId(), saved);
            return saved;
        });
        lenient().when(domainRepository.findBySsoConnectionId(anyLong())).thenAnswer(
                inv -> routeRows.stream().filter(row -> row.getSsoConnectionId().equals(inv.getArgument(0))).toList());
        lenient().doAnswer(inv -> {
            List<SsoConnectionDomainRecord> saved = inv.getArgument(0);
            saved.forEach(this::replaceRow);
            return null;
        }).when(domainRepository).saveAll(any());
        lenient().when(linkRepository.countByOrganizationIdAndSsoConnectionId(anyString(), anyLong()))
                .thenAnswer(inv -> (long) linkRowsOf(inv.getArgument(0), inv.getArgument(1)).size());
        lenient().when(linkRepository.search(any(SuccessionLinkSearch.class))).thenAnswer(inv -> {
            SuccessionLinkSearch search = inv.getArgument(0);
            return linkRowsOf(search.organizationId(), search.connectionId());
        });
        lenient().when(linkRepository.countMatching(anyString(), anyLong(), anyString()))
                .thenAnswer(inv -> (long) linkRowsOf(inv.getArgument(0), inv.getArgument(1)).size());
        lenient().when(linkRepository.save(any())).thenAnswer(inv -> {
            SuccessionLinkRecord saved = inv.getArgument(0);
            linkRows.add(saved);
            return saved;
        });
        lenient()
                .when(linkRepository.findByOrganizationIdAndSsoConnectionIdAndUserId(anyString(), anyLong(),
                        anyString()))
                .thenAnswer(inv -> linkRowsOf(inv.getArgument(0), inv.getArgument(1)).stream()
                        .filter(row -> row.getUserId().equals(inv.getArgument(2))).findFirst());
        lenient().doAnswer(inv -> {
            linkRows.remove((SuccessionLinkRecord) inv.getArgument(0));
            return null;
        }).when(linkRepository).delete(any());
    }

    // ── declaring ─────────────────────────────────────────────────────────────

    @Test
    void declaringASuccessionStoresItAndPushesItToKeycloak() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));

        // when
        var declared = sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "old.ch")));

        // then
        assertThat(declared.open()).isTrue();
        assertThat(declared.predecessorConnectionId()).isEqualTo(1L);
        assertThat(declared.predecessorDisplayName()).isEqualTo("acme-okta");
        assertThat(declared.closesAt()).isEqualTo(FUTURE);
        assertThat(declared.closedAt()).isNull();
        assertThat(declared.rewrites()).containsExactly(entry("new.ch", "old.ch"));
        assertThat(connections.get(2L).getSucceedsConnectionId()).isEqualTo(1L);
        assertThat(connections.get(2L).getSuccessionClosesAt()).isEqualTo(FUTURE);
        assertThat(routeRowsOf(2L)).extracting(SsoConnectionDomainRecord::getSucceededDomain).containsExactly("old.ch");
    }

    /**
     * The keys have to reach Keycloak, and they have to reach it through the write that carries no credential. A full
     * upsert composes a provider from the caller's own configuration, and a console holds no client secret, so
     * declaring a succession that way would blank the customer's stored one.
     */
    @Test
    void declaringReprovisionsThroughTheWriteThatCarriesNoCredential() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));

        // when
        sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "old.ch")));

        // then
        assertThat(rerouteSpec().succeedsBaseAlias()).isEqualTo("acme-okta");
        assertThat(rerouteSpec().successionUntil()).isEqualTo(FUTURE);
        assertThat(rerouteSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("new.ch", "acme-entra", "old.ch"));
        assertThat(rerouteSpec().displayName()).isEqualTo("acme-entra");
        verify(brokerAdmin, never()).upsertConnection(any());
    }

    /**
     * The first of the two validations clause 2 rests on. {@code RealmConnections.byAlias} is realm-wide, so the
     * authenticator cannot tell whose connection {@code axonia.succeeds} names: an id taken from a request body without
     * an organization-scoped read would let one customer's administrator point a succession at another customer's
     * connection and reach every account it ever authenticated.
     */
    @Test
    void aPredecessorInAnotherOrganizationIsRefused() {

        // given - the other Organization's row really is in the store; the port offers no unscoped read, so only
        // the organization-scoped one can be asked for it
        var theirs = savedConnectionIn(OTHER_ORG, 1L, "zeta-okta", List.of("zeta.ch"));
        var ours = savedConnection(2L, "acme-entra", List.of("new.ch"));
        var request = new DeclareSuccessionRequest(theirs.getId(), FUTURE, Map.of());

        // then
        assertThatThrownBy(() -> sut.declare(ours.getId(), request)).isInstanceOf(ValidationException.class);
        verify(brokerAdmin, never()).rerouteConnection(any());
    }

    /**
     * The second. {@link DeclaredSuccession#on} already answers with none for this, which keeps a self-succession from
     * ever reaching a provider, but a declaration the customer made and the resolver silently ignores would leave the
     * console showing a window that never existed in Keycloak. A provider told to look for a returning member on its
     * own aliases would match live members of the connection itself on an address alone.
     */
    @Test
    void aConnectionMayNotSucceedItself() {

        // given
        var ours = savedConnection(2L, "acme-entra", List.of("new.ch"));
        var request = new DeclareSuccessionRequest(ours.getId(), FUTURE, Map.of());

        // then
        assertThatThrownBy(() -> sut.declare(ours.getId(), request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("itself");
    }

    /** A succeeds B while B succeeds A is not a security hole, only an incoherent thing to have declared. */
    @Test
    void aTwoConnectionCycleIsRefused() {

        // given
        var first = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var second = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(second.getId(), new DeclareSuccessionRequest(first.getId(), FUTURE, Map.of()));
        var request = new DeclareSuccessionRequest(second.getId(), FUTURE, Map.of());

        // then
        assertThatThrownBy(() -> sut.declare(first.getId(), request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("succeeds");
    }

    @Test
    void aWindowThatHasAlreadyPassedIsRefused() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        var request = new DeclareSuccessionRequest(predecessor.getId(), PAST, Map.of());

        // then
        assertThatThrownBy(() -> sut.declare(successor.getId(), request)).isInstanceOf(ValidationException.class);
    }

    @Test
    void aRewriteNamingADomainThisConnectionDoesNotRouteIsRefused() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        var request = new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("elsewhere.ch", "old.ch"));

        // then
        assertThatThrownBy(() -> sut.declare(successor.getId(), request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("elsewhere.ch");
    }

    @Test
    void aRewriteNamingADomainThePredecessorDoesNotRouteIsRefused() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        var request = new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "somewhere-else.ch"));

        // then
        assertThatThrownBy(() -> sut.declare(successor.getId(), request)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("somewhere-else.ch");
    }

    /**
     * A domain whose addresses did not change carries no rewrite, and that is a declaration rather than an omission.
     */
    @Test
    void aDomainAbsentFromTheRewritesKeepsItsOwnAddresses() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch", "kept.ch"));

        // when
        sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "old.ch")));

        // then
        assertThat(routeRowsOf(2L))
                .extracting(SsoConnectionDomainRecord::getDomain, SsoConnectionDomainRecord::getSucceededDomain)
                .containsExactlyInAnyOrder(tuple("new.ch", "old.ch"), tuple("kept.ch", null));
    }

    @Test
    void declaringRequiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);
        var request = new DeclareSuccessionRequest(1L, FUTURE, Map.of());

        // then
        assertThatThrownBy(() -> sut.declare(2L, request)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void aConnectionThisOrganizationDoesNotHaveIsNotFound() {

        // given
        var request = new DeclareSuccessionRequest(1L, FUTURE, Map.of());

        // then
        assertThatThrownBy(() -> sut.declare(99L, request)).isInstanceOf(NotFoundException.class);
    }

    // ── closing ───────────────────────────────────────────────────────────────

    /**
     * A window that lives only in the database is a relaxation still running inside the flow: the authenticator reads
     * {@code axonia.succeeds.until} off the provider and never asks this database anything. Closing therefore has to
     * re-provision, and a reroute takes the three keys off any provider whose spec declares none.
     */
    @Test
    void closingStampsTheRowAndTakesTheKeysBackOutOfKeycloak() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "old.ch")));

        // when
        sut.close(successor.getId());

        // then
        var row = connections.get(2L);
        assertThat(row.getSuccessionClosedAt()).isEqualTo(NOW);
        assertThat(row.getSucceedsConnectionId()).isNull();
        assertThat(lastRerouteSpec().succeedsBaseAlias()).isNull();
        assertThat(lastRerouteSpec().successionUntil()).isNull();
    }

    /**
     * The end date survives the close, and it is the only thing that can date what the close could not reach: a
     * provider serving a domain whose proof has lapsed keeps all three {@code axonia.succeeds*} keys until the window's
     * original end, and nothing else in the system records when that is. Closing is said by
     * {@code succession_closed_at}, which is what every door reads, so keeping this one makes no window look open.
     */
    @Test
    void closingKeepsTheEndTheWindowWasGiven() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));

        // when
        sut.close(successor.getId());

        // then
        assertThat(connections.get(2L).getSuccessionClosesAt()).isEqualTo(FUTURE);
        assertThat(sut.successionOf(connections.get(2L))).returns(FUTURE, ConnectionSuccession::closesAt).returns(false,
                ConnectionSuccession::open);
    }

    /** The rewrite is half the relaxation, so it leaves with the rest of it rather than outliving the window. */
    @Test
    void closingClearsEveryAddressRewrite() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "old.ch")));

        // when
        sut.close(successor.getId());

        // then
        assertThat(routeRowsOf(2L)).extracting(SsoConnectionDomainRecord::getSucceededDomain).containsOnlyNulls();
        assertThat(lastRerouteSpec().routes())
                .containsExactly(new IdentityBrokerAdmin.BrokerRoute("new.ch", "acme-entra", null));
    }

    @Test
    void closingATwiceClosedSuccessionIsANoOp() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        sut.close(successor.getId());

        // then
        assertThatNoException().isThrownBy(() -> sut.close(successor.getId()));
    }

    /** Closing a connection nobody declared a succession for asks Keycloak nothing at all. */
    @Test
    void closingAConnectionUnderNoSuccessionReachesNoBroker() {

        // given
        var connection = savedConnection(2L, "acme-entra", List.of("new.ch"));

        // when
        sut.close(connection.getId());

        // then
        verify(brokerAdmin, never()).rerouteConnection(any());
    }

    /**
     * The record of who was matched outlives the window that matched them: the console still lists them afterwards.
     *
     * <p>
     * Read back through the repository rather than asserted as an absence of two delete calls. A drive that only named
     * {@code delete} and {@code deleteAll} would go on passing the day somebody adds a
     * {@code deleteByOrganizationIdAndSsoConnectionId} and calls it from here, which is exactly the regression it
     * exists to catch - so the row is stored, read back, and the whole repository is then held to the three calls that
     * are supposed to have happened.
     */
    @Test
    void aSuccessionRecordSurvivesTheWindowClosing() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        linkRepository.save(SuccessionLinkRecord.builder().organizationId(ORG).ssoConnectionId(successor.getId())
                .userId("sub-1").matchedAddress("ada@old.ch").matchedBy(SuccessionMatchedBy.EXACT_ADDRESS.name())
                .linkedAt(NOW).build());

        // when
        sut.close(successor.getId());

        // then
        var search = SuccessionLinkSearch.builder().organizationId(ORG).connectionId(successor.getId()).likeQuery("%%")
                .limit(20).offset(0).build();
        assertThat(linkRepository.search(search)).hasSize(1);
        verify(linkRepository).save(any());
        verify(linkRepository).countByOrganizationIdAndSsoConnectionId(ORG, successor.getId());
        verify(linkRepository).search(search);
        verifyNoMoreInteractions(linkRepository);
    }

    @Test
    void closingRequiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // then
        assertThatThrownBy(() -> sut.close(2L)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void closingAConnectionThisOrganizationDoesNotHaveIsNotFound() {

        assertThatThrownBy(() -> sut.close(99L)).isInstanceOf(NotFoundException.class);
    }

    // ── the view the console reads ────────────────────────────────────────────

    @Test
    void aConnectionUnderNoSuccessionHasNoneToShow() {

        assertThat(sut.successionOf(savedConnection(2L, "acme-entra", List.of("new.ch")))).isNull();
    }

    @Test
    void aClosedWindowIsStillShown_withWhatItMatched() {

        // given
        when(linkRepository.countByOrganizationIdAndSsoConnectionId(ORG, 2L)).thenReturn(412L);
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        sut.close(successor.getId());

        // when
        var view = sut.successionOf(connections.get(2L));

        // then
        assertThat(view.open()).isFalse();
        assertThat(view.closedAt()).isEqualTo(NOW);
        assertThat(view.predecessorConnectionId()).isNull();
        assertThat(view.matchedCount()).isEqualTo(412L);
        assertThat(view.matchesPurged()).isFalse();
    }

    /**
     * A connection whose first migration was purged and which is then given a NEW succession must not keep the old
     * number. Leaving it does two kinds of harm at once: {@code SuccessionRetentionUnit} reads a non-null total as
     * "already purged", so the rows this declaration is about to produce would never be deleted - the exact retention
     * failure the sweep exists to prevent - and the console would print the previous migration's count while telling an
     * administrator the list behind it is gone.
     */
    @Test
    void declaringAFreshSuccessionClearsThePurgedMigrationsTotal() {

        // given a connection whose earlier, closed succession has had its match rows purged
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        connections.put(2L,
                connections.get(2L).toBuilder().successionClosedAt(PAST).successionMatchedTotal(412L).build());
        recordedMatch(2L, "sub-ada", "ada@old.ch", SuccessionMatchedBy.EXACT_ADDRESS);

        // when a new succession is declared on it
        var declared = sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));

        // then the old number is gone, so the sweep can age this migration out in its turn
        assertThat(connections.get(2L).getSuccessionMatchedTotal()).isNull();
        assertThat(declared.matchesPurged()).isFalse();
        assertThat(declared.matchedCount()).isEqualTo(1L);
    }

    /**
     * Once the retention sweep has deleted the rows, the number they amounted to is read off the connection and the
     * console is told the list behind it is gone rather than empty. No {@code closedConnection()} fixture exists in
     * this class, so the window is built the way its neighbours build theirs.
     */
    @Test
    void keepsTheTotalAfterTheRowsArePurged() {

        var connection = savedConnection(2L, "acme-entra", List.of("new.ch")).toBuilder().successionClosedAt(NOW)
                .successionMatchedTotal(412L).build();

        var succession = sut.successionOf(connection);

        assertThat(succession.matchedCount()).isEqualTo(412L);
        assertThat(succession.matchesPurged()).isTrue();
    }

    /** A window whose end has simply passed is shut, and the console must not go on calling it open. */
    @Test
    void aLapsedWindowIsNotOpen() {

        // given
        savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch")).toBuilder().succeedsConnectionId(1L)
                .successionClosesAt(PAST).build();

        // when
        var view = sut.successionOf(successor);

        // then
        assertThat(view.open()).isFalse();
        assertThat(view.closesAt()).isEqualTo(PAST);
        assertThat(view.predecessorConnectionId()).isEqualTo(1L);
    }

    /**
     * A row naming a predecessor with no end date is a relaxation with no end. Nothing here writes one and the
     * provisioning keys refuse to carry one, so what this pins is that the console never calls it open either.
     */
    @Test
    void aHalfDeclaredWindowIsNotOpen() {

        // given
        savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch")).toBuilder().succeedsConnectionId(1L)
                .build();

        // then
        assertThat(sut.successionOf(successor).open()).isFalse();
    }

    /**
     * A body arriving with no {@code rewrites} at all. Bean validation refuses it, but only after Jackson has already
     * built the record, so the compact constructor has to survive a null or the refusal arrives as a 500.
     */
    @Test
    void aDeclarationCarryingNoRewritesAtAllIsAnEmptyMap() {

        assertThat(new DeclareSuccessionRequest(1L, FUTURE, null).rewrites()).isEmpty();
    }

    /**
     * A predecessor the Organization no longer has leaves the console with a window it cannot name, and - since
     * {@code open} is asked of {@link DeclaredSuccession} rather than read off the three columns - one it correctly
     * reports as shut.
     *
     * <p>
     * That is the whole reason the console asks the same resolver the broker writes pass through. Such a window reaches
     * no identity provider at all: {@code DeclaredSuccession.on} answers with none, so no {@code axonia.succeeds*} key
     * is written and nobody is being matched by address. Reporting it open would tell an administrator a relaxation was
     * running that no door had ever been told about.
     */
    @Test
    void aWindowWhosePredecessorIsGoneIsShownAsShutAndUnnamed() {

        // given
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch")).toBuilder().succeedsConnectionId(77L)
                .successionClosesAt(FUTURE).build();

        // when
        var view = sut.successionOf(successor);

        // then
        assertThat(view.open()).isFalse();
        assertThat(view.predecessorDisplayName()).isNull();
    }

    // ── what an open succession forbids doing to its predecessor ──────────────

    /**
     * The move an administrator actually makes, and the one the foreign key does nothing about. Removing a domain
     * retires its alias, {@code KeycloakIdentityBrokerAdapter} deletes the identity provider, and every
     * {@code federated_identity} row on it goes with it - which is precisely the evidence clause 2 matches against, so
     * the rest of the customer's tail would arrive as new people, silently.
     */
    @Test
    void aPredecessorMayNotLoseADomainWhileASuccessionNamesIt() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch", "old.co.uk"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "old.ch")));

        // then
        assertThatThrownBy(() -> sut.refuseIfPredecessorLosesADomain(connections.get(1L), List.of("old.ch")))
                .isInstanceOf(ValidationException.class).hasMessageContaining("succession")
                .hasMessageContaining("old.co.uk");
    }

    @Test
    void aPredecessorMayLoseADomainOnceTheSuccessionIsClosed() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch", "old.co.uk"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(),
                new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of("new.ch", "old.ch")));
        sut.close(successor.getId());

        // then
        assertThatNoException()
                .isThrownBy(() -> sut.refuseIfPredecessorLosesADomain(connections.get(1L), List.of("old.ch")));
    }

    /** Gaining a domain is not losing one. Only the loss is refused, and only while a succession still names it. */
    @Test
    void aPredecessorMayGainADomainWhileASuccessionNamesIt() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));

        // then
        assertThatNoException().isThrownBy(
                () -> sut.refuseIfPredecessorLosesADomain(connections.get(1L), List.of("old.ch", "old.de")));
    }

    @Test
    void aConnectionNoSuccessionNamesLosesItsDomainsFreely() {

        // given
        savedConnection(1L, "acme-okta", List.of("old.ch", "old.co.uk"));

        // then
        assertThatNoException().isThrownBy(() -> sut.refuseIfPredecessorLosesADomain(connections.get(1L), List.of()));
    }

    /**
     * {@code SsoConnectionService.delete} removes every Keycloak identity provider before it deletes the row, so
     * without this the {@code ON DELETE RESTRICT} would fire only after the providers - and every
     * {@code federated_identity} row on them - were already gone. The database rolls back; Keycloak does not.
     */
    @Test
    void aPredecessorMayNotBeDeletedWhileASuccessionNamesIt() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));

        // then
        assertThatThrownBy(() -> sut.refuseIfASuccessionNamesThisPredecessor(connections.get(1L)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("succession")
                .hasMessageContaining("acme-entra");
    }

    @Test
    void aPredecessorMayBeDeletedOnceTheSuccessionIsClosed() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        sut.close(successor.getId());

        // then
        assertThatNoException().isThrownBy(() -> sut.refuseIfASuccessionNamesThisPredecessor(connections.get(1L)));
    }

    /**
     * The same question, answered rather than thrown, for the one caller that has no request left to fail: the
     * best-effort broker cleanup that runs while a save's transaction is already rolling back. Answering with no alias
     * leaves the provider standing, which diverges no further than destroying it would and destroys nothing.
     */
    @Test
    void nothingOfAPredecessorIsSafeToDestroyWhileASuccessionNamesIt() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        assertThat(sut.aliasesSafeToDestroy(predecessor, List.of("acme-okta"))).containsExactly("acme-okta");

        // when
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));

        // then - the predecessor's own alias is off limits, the successor's is not
        assertThat(sut.aliasesSafeToDestroy(connections.get(1L), List.of("acme-okta"))).isEmpty();
        assertThat(sut.aliasesSafeToDestroy(connections.get(2L), List.of("acme-entra"))).containsExactly("acme-entra");
    }

    /**
     * Asked about nothing, it answers without asking the database. The caller asks about no aliases whenever the save
     * it is protecting could not have failed the way the compensation exists for, which is every save of a connection
     * carrying no Entra tenant - so a read here would be paid for on almost every write in the module, and the warning
     * beside it would fire on requests that succeed.
     */
    @Test
    void anEmptyAskCostsNoReadAtAll() {

        // given - a predecessor a succession really does name, so the answer is not trivially "all of them"
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        clearInvocations(repository);

        // then
        assertThat(sut.aliasesSafeToDestroy(connections.get(1L), List.of())).isEmpty();
        verify(repository, never()).findByOrganizationIdAndSucceedsConnectionId(any(), any());
    }

    // ── the record, and the reversal ─────────────────────────────────

    @Test
    void listsWhoTheSuccessionRecognised() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        recordedMatch(successor.getId(), "sub-ada", "ada@old.ch", SuccessionMatchedBy.REWRITTEN_ADDRESS);

        // when
        var links = sut.links(successor.getId(), "", 0, 20);

        // then
        assertThat(links.getContent()).containsExactly(new SuccessionLinkView("sub-ada", null, "ada@old.ch", null,
                SuccessionMatchedBy.REWRITTEN_ADDRESS, NOW));
    }

    /** Closing ends the matching, not the record of what it decided, so the list outlives the window. */
    @Test
    void listsWhatAClosedSuccessionRecognised() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        recordedMatch(successor.getId(), "sub-ada", "ada@old.ch", SuccessionMatchedBy.EXACT_ADDRESS);
        sut.close(successor.getId());

        // then
        assertThat(sut.links(successor.getId(), "", 0, 20).getContent()).hasSize(1);
    }

    @Test
    void listingRequiresIdpConnectionRead() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.READ);

        // then
        assertThatThrownBy(() -> sut.links(2L, "", 0, 20)).isInstanceOf(ForbiddenException.class);
    }

    /** Another Organization's connection is not this caller's to read the matches of, id in hand or not. */
    @Test
    void listingAConnectionThisOrganizationDoesNotHaveIsNotFound() {

        // given
        var theirs = savedConnectionIn(OTHER_ORG, 9L, "their-okta", List.of("their.ch"));

        // then
        assertThatThrownBy(() -> sut.links(theirs.getId(), "", 0, 20)).isInstanceOf(NotFoundException.class);
    }

    /**
     * The reversal: the arriving link goes and the record with it. Nothing touches the account, which is the whole
     * reason a match reverses at all.
     */
    @Test
    void undoingBreaksTheArrivingLinkAndForgetsTheMatch() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        recordedMatch(successor.getId(), "sub-ada", "ada@old.ch", SuccessionMatchedBy.REWRITTEN_ADDRESS);

        // when
        sut.undo(successor.getId(), "sub-ada");

        // then
        assertThat(sut.links(successor.getId(), "", 0, 20).getContent()).isEmpty();
        verify(memberIdentityLinks).unlink("sub-ada", "acme-entra");
    }

    /**
     * The account stays reachable through the predecessor, which is still live while the window is open. Undoing that
     * link as well would sign the member out of the connection they were legitimately on.
     */
    @Test
    void undoingLeavesThePredecessorLinkStanding() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        recordedMatch(successor.getId(), "sub-ada", "ada@old.ch", SuccessionMatchedBy.REWRITTEN_ADDRESS);

        // when
        sut.undo(successor.getId(), "sub-ada");

        // then
        verify(memberIdentityLinks, never()).unlink("sub-ada", "acme-okta");
    }

    /**
     * A connection holds one identity provider per routable domain and the row does not record which one the member
     * arrived through, so every alias of the connection is unlinked. An alias they are not on is a no-op at the broker.
     */
    @Test
    void undoingUnlinksEveryAliasOfTheConnection() {

        // given
        var predecessor = savedConnection(1L, "acme-okta", List.of("old.ch"));
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));
        routeRows.add(SsoConnectionDomainRecord.builder().ssoConnectionId(2L).organizationId(ORG).domain("second.ch")
                .keycloakIdpAlias("acme-entra-second").build());
        sut.declare(successor.getId(), new DeclareSuccessionRequest(predecessor.getId(), FUTURE, Map.of()));
        recordedMatch(successor.getId(), "sub-ada", "ada@old.ch", SuccessionMatchedBy.REWRITTEN_ADDRESS);

        // when
        sut.undo(successor.getId(), "sub-ada");

        // then
        verify(memberIdentityLinks).unlink("sub-ada", "acme-entra");
        verify(memberIdentityLinks).unlink("sub-ada", "acme-entra-second");
    }

    @Test
    void undoingAMatchThatWasNeverRecordedIsNotFound() {

        // given
        var successor = savedConnection(2L, "acme-entra", List.of("new.ch"));

        // then
        assertThatThrownBy(() -> sut.undo(successor.getId(), "sub-ada")).isInstanceOf(NotFoundException.class);
        verify(memberIdentityLinks, never()).unlink(any(), any());
    }

    @Test
    void undoingRequiresIdpConnectionWrite() {

        // given
        doThrow(new ForbiddenException("forbidden")).when(gate).requirePermission(SsoAccess.WRITE);

        // then
        assertThatThrownBy(() -> sut.undo(2L, "sub-ada")).isInstanceOf(ForbiddenException.class);
    }

    /** Nor to reverse a match on: undo unlinks a real person from a real identity provider. */
    @Test
    void undoingOnAConnectionThisOrganizationDoesNotHaveIsNotFound() {

        // given
        var theirs = savedConnectionIn(OTHER_ORG, 9L, "their-okta", List.of("their.ch"));

        // then
        assertThatThrownBy(() -> sut.undo(theirs.getId(), "sub-ada")).isInstanceOf(NotFoundException.class);
        verify(memberIdentityLinks, never()).unlink(any(), any());
    }

    // ── fixtures ──────────────────────────────────────────────────────────────

    private void recordedMatch(Long connectionId, String userId, String address, SuccessionMatchedBy matchedBy) {

        linkRepository.save(SuccessionLinkRecord.builder().organizationId(ORG).ssoConnectionId(connectionId)
                .userId(userId).matchedAddress(address).matchedBy(matchedBy.name()).linkedAt(NOW).build());
    }

    private SsoConnectionRecord savedConnection(long id, String alias, List<String> domains) {

        return savedConnectionIn(ORG, id, alias, domains);
    }

    private SsoConnectionRecord savedConnectionIn(String organizationId, long id, String alias, List<String> domains) {

        var entity = SsoConnectionRecordMother.any().id(id).organizationId(organizationId).displayName(alias)
                .keycloakIdpAlias(alias).emailDomains(domains).build();
        connections.put(id, entity);
        domains.forEach(domain -> routeRows.add(SsoConnectionDomainRecord.builder().ssoConnectionId(id)
                .organizationId(organizationId).domain(domain).keycloakIdpAlias(alias).build()));
        verifiedDomains.addAll(domains);
        return entity;
    }

    private void replaceRow(SsoConnectionDomainRecord row) {

        routeRows.removeIf(existing -> existing.getSsoConnectionId().equals(row.getSsoConnectionId())
                && existing.getDomain().equals(row.getDomain()));
        routeRows.add(row);
    }

    private List<SuccessionLinkRecord> linkRowsOf(String organizationId, Long connectionId) {

        return linkRows.stream().filter(row -> row.getOrganizationId().equals(organizationId))
                .filter(row -> row.getSsoConnectionId().equals(connectionId)).toList();
    }

    private List<SsoConnectionDomainRecord> routeRowsOf(long connectionId) {

        return routeRows.stream().filter(row -> row.getSsoConnectionId() == connectionId).toList();
    }

    private BrokerRerouteSpec rerouteSpec() {

        var spec = ArgumentCaptor.forClass(BrokerRerouteSpec.class);
        verify(brokerAdmin).rerouteConnection(spec.capture());
        return spec.getValue();
    }

    private BrokerRerouteSpec lastRerouteSpec() {

        var spec = ArgumentCaptor.forClass(BrokerRerouteSpec.class);
        verify(brokerAdmin, atLeastOnce()).rerouteConnection(spec.capture());
        return spec.getValue();
    }
}
