package dev.axonia.broker.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.SteppableClock;
import dev.axonia.broker.application.port.out.MemberIdentityLinks;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.application.port.out.SuccessionLinkStore;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.broker.domain.SuccessionLinkRecord;
import dev.axonia.broker.domain.SuccessionMatchedBy;
import dev.axonia.identity.api.UserDirectory;
import dev.axonia.identity.api.UserDirectory.DirectoryUser;
import dev.axonia.identity.api.UserDirectory.MemberStatus;
import dev.axonia.organization.api.OrganizationRegistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * What a succession actually matched, written down at the one moment axonia can see it.
 *
 * <p>
 * The drives below are about an <em>observation</em>, not an inference: the record is written when the member holds a
 * federated identity on an alias of the arriving connection <em>and</em> one on an alias of the predecessor, which is
 * the state {@code SuccessionLinkAuthenticator} leaves behind and nothing else does. A member who merely arrived
 * through a connection with an open succession is not somebody it matched.
 */
@MockitoSettings
class SuccessionRecorderTest {

    private static final String ORG = "acme";
    private static final Instant NOW = Instant.parse("2026-09-11T09:00:00Z");
    private static final Instant FUTURE = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant PAST = Instant.parse("2026-08-01T00:00:00Z");

    private static final String SUBJECT = "sub-ada";

    @Mock
    private SsoConnectionStore connections;

    @Mock
    private SsoConnectionDomainStore domains;

    @Mock
    private SuccessionLinkStore links;

    @Mock
    private UserDirectory directory;

    @Mock
    private EmailDomainClaims emailDomainClaims;

    @Mock
    private EntraTenantProof aliasOwner;

    @Mock
    private MemberIdentityLinks broker;

    private final Map<Long, SsoConnectionRecord> stored = new LinkedHashMap<>();
    private final List<SsoConnectionDomainRecord> routeRows = new ArrayList<>();
    private final List<SuccessionLinkRecord> linkRows = new ArrayList<>();

    private final SteppableClock clock = new SteppableClock(NOW);

    private SuccessionRecorder sut;

    @BeforeEach
    void setUp() {

        sut = new SuccessionRecorder(connections, new ConnectionRouting(domains, emailDomainClaims, organizationId -> {
        }, mock(EmailDomainRelease.class), mock(OrganizationRegistry.class)), links, directory, aliasOwner, broker,
                clock, new UnmatchedArrivals(clock));

        lenient().when(connections.findByOrganizationIdAndId(anyString(), anyLong()))
                .thenAnswer(call -> Optional.ofNullable(stored.get((Long) call.getArgument(1)))
                        .filter(connection -> connection.getOrganizationId().equals(call.getArgument(0))));
        lenient().when(aliasOwner.connectionFor(anyString(), anyString())).thenAnswer(call -> stored.values().stream()
                .filter(connection -> connection.getOrganizationId().equals(call.getArgument(0)))
                .filter(connection -> connection.getKeycloakIdpAlias().equals(call.getArgument(1))).findFirst());
        lenient().when(domains.findBySsoConnectionId(anyLong())).thenAnswer(call -> routeRows.stream()
                .filter(row -> row.getSsoConnectionId().equals(call.getArgument(0))).toList());
        lenient().when(links.findByOrganizationIdAndSsoConnectionIdAndUserId(anyString(), anyLong(), anyString()))
                .thenAnswer(call -> linkRows.stream().filter(row -> row.getOrganizationId().equals(call.getArgument(0)))
                        .filter(row -> row.getSsoConnectionId().equals(call.getArgument(1)))
                        .filter(row -> row.getUserId().equals(call.getArgument(2))).findFirst());
        lenient().when(links.save(any())).thenAnswer(call -> {
            SuccessionLinkRecord saved = call.getArgument(0);
            linkRows.add(saved);
            return saved;
        });
        lenient().when(directory.byIds(anyString(), anyList()))
                .thenAnswer(
                        call -> call
                                .<List<String>>getArgument(1).stream().map(id -> new DirectoryUser(id,
                                        DirectoryUser.DELETED_MEMBER_LABEL, null, null, null, MemberStatus.ERASED))
                                .toList());
    }

    /**
     * The reason the recorder runs before {@code UserService.provision} and not after it: the upsert rewrites
     * {@code identity_user.email} to the address the member just arrived with, so the address they were matched on
     * exists for exactly one more statement.
     */
    @Test
    void recordsTheAddressTheMemberHeldRatherThanTheOneTheyArrivedWith() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-entra", "acme-okta");
        givenTheStoredAddressIs("ada@old.ch");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(savedLink().getMatchedAddress()).isEqualTo("ada@old.ch");
        assertThat(savedLink().getMatchedBy()).isEqualTo(SuccessionMatchedBy.REWRITTEN_ADDRESS.name());
        assertThat(savedLink().getUserId()).isEqualTo(SUBJECT);
        assertThat(savedLink().getSsoConnectionId()).isEqualTo(2L);
        assertThat(savedLink().getOrganizationId()).isEqualTo(ORG);
        assertThat(savedLink().getLinkedAt()).isEqualTo(NOW);
    }

    /** A customer who replaced the provider without moving anybody's address matched them on the address itself. */
    @Test
    void recordsAnExactMatchWhenTheAddressNeverMoved() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-entra", "acme-okta");
        givenTheStoredAddressIs("Ada@Acme.ch");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@acme.ch");

        // then
        assertThat(savedLink().getMatchedBy()).isEqualTo(SuccessionMatchedBy.EXACT_ADDRESS.name());
    }

    /**
     * A member with no profile row yet has no address to have been matched from, and a rewrite cannot be claimed
     * against an address nobody can read. The arriving address is recorded instead, which is what it was.
     */
    @Test
    void recordsTheArrivingAddressWhenNothingIsStoredToCompareItAgainst() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-entra", "acme-okta");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(savedLink().getMatchedAddress()).isEqualTo("ada@new.ch");
        assertThat(savedLink().getMatchedBy()).isEqualTo(SuccessionMatchedBy.EXACT_ADDRESS.name());
    }

    /**
     * The clause the whole feature's safety rests on, observed rather than assumed. A member holding no federated
     * identity on any alias of the predecessor was not matched by the succession, whatever else is true of them.
     */
    @Test
    void recordsNothingForAMemberHoldingNoLinkOnThePredecessor() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-entra");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(linkRows).isEmpty();
    }

    /** The other half of the observation: somebody who has never arrived here was not matched onto this connection. */
    @Test
    void recordsNothingForAMemberHoldingNoLinkOnTheArrivingConnection() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-okta");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(linkRows).isEmpty();
    }

    /**
     * A connection provisions one identity provider per routable domain, so the predecessor's evidence can hang off any
     * of its aliases rather than only the base one. Asking about the base alias alone would read a member who arrived
     * through the predecessor's second domain as somebody new.
     */
    @Test
    void recognisesAPredecessorLinkOnADerivedAlias() {

        // given
        givenAnOpenSuccession();
        routeRows.add(routeRow(1L, "second.ch", "acme-okta-second"));
        givenTheMemberHolds("acme-entra", "acme-okta-second");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(linkRows).hasSize(1);
    }

    /**
     * A member the succession never matched never gains the row that stops the ask, so without a memo of the negative
     * the uncached Keycloak admin read below would repeat for every parallel call of every page load, for the whole
     * length of the declared window. That is every genuine new joiner on the arriving connection.
     */
    @Test
    void asksKeycloakOnceAWindowAboutAMemberItFoundUnmatched() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-entra");
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // when a second request of the same page load arrives
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        verify(broker, times(1)).federatedIdentitiesOf(SUBJECT);
    }

    /**
     * The memo forgets an unmatched member once its window has passed on the application's clock, so a member whose
     * second link appears later in the succession is still looked at again.
     */
    @Test
    void asksKeycloakAgainOnceTheWindowHasPassed() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-entra");
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");
        clock.advance(UnmatchedArrivals.RECHECK_AFTER);

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        verify(broker, times(2)).federatedIdentitiesOf(SUBJECT);
    }

    /**
     * The memo is per member and per connection, never per connection alone: remembering that one arrival was not a
     * match must not stop the next member from being looked at at all.
     */
    @Test
    void stillAsksAboutTheNextMemberArrivingOnTheSameConnection() {

        // given
        givenAnOpenSuccession();
        when(broker.federatedIdentitiesOf(SUBJECT)).thenReturn(List.of("acme-entra"));
        when(broker.federatedIdentitiesOf("sub-grace")).thenReturn(List.of("acme-entra", "acme-okta"));
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", "sub-grace", "grace@new.ch");

        // then
        assertThat(linkRows).hasSize(1);
        assertThat(savedLink().getUserId()).isEqualTo("sub-grace");
    }

    /** Almost every sign-in in the product. Nothing is read from Keycloak for it. */
    @Test
    void recordsNothingWhenTheArrivingConnectionDeclaresNoSuccession() {

        // given
        savedConnection(2L, "acme-entra", null, null);

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(linkRows).isEmpty();
        verifyNoInteractions(broker);
    }

    /** A window that has run out matches nobody, so there is nothing left for it to have matched. */
    @Test
    void recordsNothingOnceTheWindowHasLapsed() {

        // given
        savedConnection(1L, "acme-okta", null, null);
        savedConnection(2L, "acme-entra", 1L, PAST);

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(linkRows).isEmpty();
        verifyNoInteractions(broker);
    }

    /**
     * The record is written once. It sits inside the just-in-time provisioning window for that reason, and a second
     * sign-in must not put an admin-API round trip in front of a page load either.
     */
    @Test
    void recordsNothingFurtherOnASecondSignIn() {

        // given
        givenAnOpenSuccession();
        givenTheMemberHolds("acme-entra", "acme-okta");
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "ada@new.ch");

        // then
        assertThat(linkRows).hasSize(1);
        verify(broker, times(1)).federatedIdentitiesOf(SUBJECT);
    }

    /**
     * A sign-in that carries no address cannot have been matched by one. The same guard covers the caller that has no
     * Organization, no alias (every sign-in that is not brokered at all) or no subject.
     */
    @Test
    void recordsNothingWhenTheSignInCarriesNoAddress() {

        // given
        givenAnOpenSuccession();

        // when
        sut.recordFromSignIn(ORG, "acme-entra", SUBJECT, "   ");

        // then
        assertThat(linkRows).isEmpty();
        verifyNoInteractions(aliasOwner, broker);
    }

    /** An alias of another Organization's connection, or of a realm-level social broker, names nothing here. */
    @Test
    void recordsNothingWhenTheAliasNamesNoConnectionOfThisOrganization() {

        // given
        givenAnOpenSuccession();

        // when
        sut.recordFromSignIn(ORG, "google", SUBJECT, "ada@new.ch");

        // then
        assertThat(linkRows).isEmpty();
        verifyNoInteractions(broker);
    }

    // ── fixtures ──────────────────────────────────────────────────────────────

    private void givenAnOpenSuccession() {

        savedConnection(1L, "acme-okta", null, null);
        savedConnection(2L, "acme-entra", 1L, FUTURE);
    }

    private void givenTheMemberHolds(String... aliases) {

        when(broker.federatedIdentitiesOf(SUBJECT)).thenReturn(List.of(aliases));
    }

    private void givenTheStoredAddressIs(String address) {

        when(directory.byIds(ORG, List.of(SUBJECT)))
                .thenReturn(List.of(new DirectoryUser(SUBJECT, "Member", address, null, null, MemberStatus.PRESENT)));
    }

    private SsoConnectionRecord savedConnection(Long id, String alias, Long succeeds, Instant closesAt) {

        var connection = SsoConnectionRecordMother.any().id(id).organizationId(ORG).keycloakIdpAlias(alias)
                .displayName(alias).succeedsConnectionId(succeeds).successionClosesAt(closesAt).build();
        stored.put(id, connection);
        return connection;
    }

    private static SsoConnectionDomainRecord routeRow(Long connectionId, String domain, String alias) {

        return SsoConnectionDomainRecord.builder().ssoConnectionId(connectionId).organizationId(ORG).domain(domain)
                .keycloakIdpAlias(alias).build();
    }

    private SuccessionLinkRecord savedLink() {

        var saved = ArgumentCaptor.forClass(SuccessionLinkRecord.class);
        verify(links).save(saved.capture());
        return saved.getValue();
    }
}
