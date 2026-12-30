package dev.axonia.broker.adapter.out.identity;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.DeclaredSuccession;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.identity.api.spi.SuccessionAddresses;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

/**
 * The directory door's half of a succession: the address a pushed member held before the declared rewrite, held to the
 * same declaration the sign-in door obeys. What identity then does with that address is
 * {@code SuccessionAdoptionTest}'s to prove.
 *
 * <p>
 * A customer replacing their identity provider generally replaces the SCIM directory behind it, and the new directory
 * pushes everybody under their new address. Every drive here is about which former address, if any, that push is
 * allowed to be read as.
 */
@MockitoSettings
class DeclaredSuccessionAddressesTest {

    private static final String ORG = "default";
    private static final Instant NOW = Instant.parse("2026-09-11T09:00:00Z");
    private static final Instant FUTURE = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant PAST = Instant.parse("2026-08-01T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private SsoConnectionStore connections;

    @Mock
    private SsoConnectionDomainStore domains;

    private final LinkedHashMap<Long, SsoConnectionRecord> connectionRows = new LinkedHashMap<>();
    private final List<SsoConnectionDomainRecord> domainRows = new ArrayList<>();

    private SuccessionAddresses sut;

    @BeforeEach
    void setUp() {

        sut = new DeclaredSuccessionAddresses(connections, domains, CLOCK);

        lenient().when(connections.findByOrganizationId(anyString())).thenAnswer(inv -> connectionRows.values().stream()
                .filter(row -> row.getOrganizationId().equals(inv.getArgument(0))).toList());
        lenient().when(connections.findByOrganizationIdAndId(anyString(), anyLong()))
                .thenAnswer(inv -> Optional.ofNullable(connectionRows.get((Long) inv.getArgument(1)))
                        .filter(row -> row.getOrganizationId().equals(inv.getArgument(0))));
        lenient().when(domains.findByOrganizationId(anyString())).thenAnswer(
                inv -> domainRows.stream().filter(row -> row.getOrganizationId().equals(inv.getArgument(0))).toList());
    }

    @Test
    void anOrganizationThatDeclaredNoSuccessionHasNoFormerAddress() {

        // given
        connection(1L, "acme-entra", "new.ch");

        // when / then
        assertThat(sut.formerAddressOf(ORG, "ada@new.ch")).isEmpty();
    }

    @Test
    void aSuccessionAnAdministratorClosedHasNoFormerAddress() {

        // given
        connection(1L, "acme-okta", "old.ch");
        var declared = succeeding(2L, "acme-entra", "new.ch", 1L, FUTURE);
        connectionRows.put(2L, declared.toBuilder().successionClosedAt(NOW).build());
        rewrite(2L, "new.ch", "old.ch");

        // when / then
        assertThat(sut.formerAddressOf(ORG, "ada@new.ch")).isEmpty();
    }

    @Test
    void aWindowThatHasAlreadyLapsedHasNoFormerAddress() {

        // given
        connection(1L, "acme-okta", "old.ch");
        succeeding(2L, "acme-entra", "new.ch", 1L, PAST);
        rewrite(2L, "new.ch", "old.ch");

        // when / then
        assertThat(sut.formerAddressOf(ORG, "ada@new.ch")).isEmpty();
    }

    /**
     * {@link DeclaredSuccession} is the only thing allowed to resolve a predecessor, and it answers with none for a
     * connection naming one this Organization no longer has. The address lookup inherits that refusal rather than
     * restating it.
     */
    @Test
    void aSuccessionNamingAPredecessorThisOrganizationDoesNotHaveHasNoFormerAddress() {

        // given
        succeeding(2L, "acme-entra", "new.ch", 404L, FUTURE);
        rewrite(2L, "new.ch", "old.ch");

        // when / then
        assertThat(sut.formerAddressOf(ORG, "ada@new.ch")).isEmpty();
    }

    @Test
    void aDeclaredRewriteAnswersTheAddressTheMemberUsedToHold() {

        // given
        connection(1L, "acme-okta", "old.ch");
        succeeding(2L, "acme-entra", "new.ch", 1L, FUTURE);
        rewrite(2L, "new.ch", "old.ch");

        // when / then
        assertThat(sut.formerAddressOf(ORG, "Ada@New.ch")).contains("ada@old.ch");
    }

    @Test
    void anOpenSuccessionThatMovedNobodysAddressAnswersTheSameAddress() {

        // given
        connection(1L, "acme-okta", "acme.ch");
        succeeding(2L, "acme-entra", "acme.ch", 1L, FUTURE);

        // when / then
        assertThat(sut.formerAddressOf(ORG, "ada@acme.ch")).contains("ada@acme.ch");
    }

    @Test
    void aUserNameCarryingNoDomainHasNoFormerAddress() {

        // given
        connection(1L, "acme-okta", "old.ch");
        succeeding(2L, "acme-entra", "new.ch", 1L, FUTURE);
        rewrite(2L, "new.ch", "old.ch");

        // when / then
        assertThat(sut.formerAddressOf(ORG, "ada")).isEmpty();
    }

    /**
     * A rewrite row outlives the window that put it there - closing does not erase what the customer declared - so the
     * rewrite has to be read under the connection whose succession is still open, never off the row alone.
     */
    @Test
    void aRewriteLeftOnAConnectionWhoseSuccessionIsShutIsNotApplied() {

        // given
        connection(1L, "acme-okta", "old.ch");
        succeeding(2L, "acme-entra", "new.ch", 1L, FUTURE);
        connection(3L, "acme-ping", "other.ch");
        rewrite(3L, "other.ch", "old.ch");

        // when / then
        assertThat(sut.formerAddressOf(ORG, "ada@other.ch")).contains("ada@other.ch");
    }

    // --- fixtures ---

    private SsoConnectionRecord connection(Long id, String alias, String domain) {

        var row = SsoConnectionRecordMother.any().id(id).organizationId(ORG).displayName(alias).keycloakIdpAlias(alias)
                .emailDomains(List.of(domain)).build();
        connectionRows.put(id, row);
        domainRows.add(SsoConnectionDomainRecord.builder().id(id * 10).ssoConnectionId(id).organizationId(ORG)
                .domain(domain).keycloakIdpAlias(alias).build());
        return row;
    }

    private SsoConnectionRecord succeeding(Long id, String alias, String domain, Long predecessorId, Instant closesAt) {

        var row = connection(id, alias, domain).toBuilder().succeedsConnectionId(predecessorId)
                .successionClosesAt(closesAt).build();
        connectionRows.put(id, row);
        return row;
    }

    private void rewrite(Long connectionId, String domain, String succeededDomain) {

        domainRows.replaceAll(row -> row.getSsoConnectionId().equals(connectionId) && row.getDomain().equals(domain)
                ? row.toBuilder().succeededDomain(succeededDomain).build()
                : row);
    }
}
