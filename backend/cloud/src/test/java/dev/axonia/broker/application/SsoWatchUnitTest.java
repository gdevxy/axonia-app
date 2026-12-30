package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;

import dev.axonia.broker.adapter.out.http.SamlMetadataSource;
import dev.axonia.broker.adapter.out.persistence.JdbcSsoConnectionStore;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntity;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionEntityMother;
import dev.axonia.broker.adapter.out.persistence.SsoConnectionRepository;
import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.broker.application.SamlMetadataParser.SamlIdpMetadata;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SecretExpiry;
import dev.axonia.broker.domain.SsoAccess;
import dev.axonia.broker.domain.SsoConnectionRecordMother;
import dev.axonia.broker.domain.SsoProtocol;
import dev.axonia.communication.api.CommunicationPort;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.identity.api.spi.PermissionHolders;
import dev.axonia.shared.configuration.PublicUrlProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link SsoWatchUnit#check} is exercised directly here, never through {@link SsoWatchSweep#tick}: the sweep is covered
 * separately by {@link SsoWatchSweepTest} with every collaborator mocked, and this class is what actually proves the
 * two-timestamp stamping convention {@code SsoConnectionService#withDescriptor} established on the write path, and now
 * the expiry-warning threshold rule beside it. Extends {@link BrokerJdbcTestSupport} - the one import set every broker
 * container test shares - rather than a distinct {@code @DataJdbcTest} import set of its own, because the suite's
 * shared {@code jdbc:tc} Postgres exhausts under too many distinct {@code @Import} sets, and that only shows up in the
 * full gate.
 *
 * <p>
 * {@link #permissionHolders} is stubbed in {@link #setUp} to answer a non-empty holder list for every organization and
 * permission code, so that the plain expiry tests below - which say nothing about who holds {@code sso:write} - still
 * observe an enqueue rather than the empty-recipients path. {@code addressesTheWarningToTheHoldersOfSsoWrite} and
 * {@code logsRatherThanEnqueuingWhenNobodyHoldsSsoWrite} override that default for the one connection each of them
 * actually exercises.
 */
class SsoWatchUnitTest extends BrokerJdbcTestSupport {

    @Autowired
    private JdbcSsoConnectionStore ssoConnectionStore;

    private static final String ORGANIZATION = "acme";

    private static final String URL = "https://idp.acme.example/metadata";

    private static final Instant NOW = Instant.parse("2026-09-06T09:00:00Z");

    private static final Instant EARLIER = Instant.parse("2026-08-01T00:00:00Z");

    @Autowired
    private SsoConnectionRepository repository;

    private final SamlMetadataSource source = mock(SamlMetadataSource.class);

    private final PermissionHolders permissionHolders = mock(PermissionHolders.class);

    private final CommunicationPort port = mock(CommunicationPort.class);

    @BeforeEach
    void setUp() {

        when(permissionHolders.userIdsWith(any(), any())).thenReturn(List.of("some-admin"));
    }

    @Test
    void stampsConfirmedOnlyWhenTheDocumentAnswered() {

        var connection = save(aConnection().samlMetadataUrl(URL));
        when(source.fetch(URL)).thenReturn(Optional.of(metadata()));

        unit().check(ORGANIZATION);

        assertThat(reload(connection))
                .extracting(SsoConnectionEntity::getMetadataReachable, SsoConnectionEntity::getMetadataConfirmedAt)
                .containsExactly(Boolean.TRUE, NOW);
    }

    @Test
    void aFailedFetchLeavesTheLastConfirmationWhereItWas() {

        var connection = save(aConnection().samlMetadataUrl(URL).metadataConfirmedAt(EARLIER));
        when(source.fetch(URL)).thenReturn(Optional.empty());

        unit().check(ORGANIZATION);

        assertThat(reload(connection)).extracting(SsoConnectionEntity::getMetadataReachable,
                SsoConnectionEntity::getMetadataCheckedAt, SsoConnectionEntity::getMetadataConfirmedAt)
                .containsExactly(Boolean.FALSE, NOW, EARLIER);
    }

    /**
     * The guard {@link SsoConnectionRepository#stampMetadataCheck}'s {@code AND saml_metadata_url = :#{#v.url}} exists
     * for: an administrator repointing the connection to a different descriptor URL while this fetch is still in
     * flight. The mocked fetch itself performs the repoint, standing in for the real race window
     * {@link SamlMetadataSource#fetch} leaves open. The stamp must match zero rows rather than land describing a URL
     * the row no longer holds, so {@code metadataCheckedAt} stays null even though the fetch answered.
     */
    @Test
    void aConnectionRepointedDuringTheFetchIsLeftForTheNextTickRatherThanStampedAgainstTheOldUrl() {

        var connection = save(aConnection().samlMetadataUrl(URL));
        when(source.fetch(URL)).thenAnswer(invocation -> {
            repository.save(
                    reload(connection).toBuilder().samlMetadataUrl("https://idp.acme.example/new-metadata").build());
            return Optional.of(metadata());
        });

        unit().check(ORGANIZATION);

        assertThat(reload(connection).getMetadataCheckedAt()).isNull();
    }

    /**
     * A DRAFT is a connection Keycloak has never been told about, so nothing is validating anything against its
     * descriptor URL. Stamping one reachable would put a green "Metadata confirmed" on the console beside a connection
     * that signs nobody in.
     */
    @Test
    void ignoresAConnectionThatIsNotEnabled() {

        var connection = save(aConnection().samlMetadataUrl(URL).status(SsoConnectionStatus.DRAFT.name()));

        unit().check(ORGANIZATION);

        assertThat(reload(connection).getMetadataCheckedAt()).isNull();
        verifyNoInteractions(source);
    }

    @Test
    void ignoresAConnectionRestingOnAPaste() {

        var connection = save(aConnection().samlMetadataUrl(null));

        unit().check(ORGANIZATION);

        assertThat(reload(connection).getMetadataCheckedAt()).isNull();
        verifyNoInteractions(source);
    }

    @Test
    void warnsThirtyDaysOut() {

        var connection = save(
                anOidcConnection().oidcSecretExpiry("DATED").oidcSecretExpiresAt(NOW.plus(30, ChronoUnit.DAYS)));

        unit().check(ORGANIZATION);

        verify(port).enqueue(argThat(m -> BrokerMessages.SSO_CREDENTIAL_EXPIRING.equals(m.type())));
        assertThat(reload(connection).getExpiryWarnedThresholdDays()).isEqualTo(30);
    }

    @Test
    void saysNothingWhileTheCredentialHasLongerThanThat() {

        save(anOidcConnection().oidcSecretExpiry("DATED").oidcSecretExpiresAt(NOW.plus(31, ChronoUnit.DAYS)));

        unit().check(ORGANIZATION);

        verifyNoInteractions(port);
    }

    @Test
    void doesNotRepeatTheSameWarningTheNextMorning() {

        var connection = save(anOidcConnection().oidcSecretExpiry("DATED")
                .oidcSecretExpiresAt(NOW.plus(30, ChronoUnit.DAYS)).expiryWarnedThresholdDays(30));

        unit().check(ORGANIZATION);

        verifyNoInteractions(port);
        assertThat(reload(connection).getExpiryWarnedThresholdDays()).isEqualTo(30);
    }

    @Test
    void warnsAgainAtSevenDays() {

        var connection = save(anOidcConnection().oidcSecretExpiry("DATED")
                .oidcSecretExpiresAt(NOW.plus(7, ChronoUnit.DAYS)).expiryWarnedThresholdDays(30));

        unit().check(ORGANIZATION);

        verify(port).enqueue(any());
        assertThat(reload(connection).getExpiryWarnedThresholdDays()).isEqualTo(7);
    }

    /**
     * The failure a largest-first read of {@link SsoWatchUnit#EXPIRY_WARNING_THRESHOLDS_DAYS} produced: a credential
     * first seen with only three days of life matches 30 before it matches 7, warns at 30 on the day it is first seen,
     * and then warns again at 7 the next morning - two emails in 24 hours about one credential. Smallest-first fires
     * the 7 day warning directly on the first tick, and the second tick (one day closer to expiry, simulated with a
     * separate {@link SsoWatchUnit} on an advanced clock) finds 7 already warned about and says nothing.
     */
    @Test
    void aCredentialFirstSeenInsideTheSevenDayWindowWarnsOnceAndIsSilentTheNextMorning() {

        var connection = save(
                anOidcConnection().oidcSecretExpiry("DATED").oidcSecretExpiresAt(NOW.plus(3, ChronoUnit.DAYS)));

        unit().check(ORGANIZATION);

        assertThat(reload(connection).getExpiryWarnedThresholdDays()).isEqualTo(7);

        new SsoWatchUnit(ssoConnectionStore, source, permissionHolders, port,
                new PublicUrlProperties("https://axonia.dev"),
                Clock.fixed(NOW.plus(1, ChronoUnit.DAYS), ZoneOffset.UTC)).check(ORGANIZATION);

        verify(port, times(1)).enqueue(any());
    }

    @Test
    void staysSilentAfterTheSevenDayWarning() {

        save(anOidcConnection().oidcSecretExpiry("DATED").oidcSecretExpiresAt(NOW.plus(1, ChronoUnit.DAYS))
                .expiryWarnedThresholdDays(7));

        unit().check(ORGANIZATION);

        verifyNoInteractions(port);
    }

    @Test
    void saysNothingAboutACredentialThatDoesNotExpire() {

        save(anOidcConnection().oidcSecretExpiry("NEVER_EXPIRES").oidcSecretExpiresAt(null));

        unit().check(ORGANIZATION);

        verifyNoInteractions(port);
    }

    @Test
    void saysNothingAboutACredentialNobodyStatedADateFor() {

        save(anOidcConnection().oidcSecretExpiry("UNKNOWN").oidcSecretExpiresAt(null));

        unit().check(ORGANIZATION);

        verifyNoInteractions(port);
    }

    /**
     * A row naming {@code DATED} with no date is a state the database CHECK
     * {@code sso_connection_secret_expiry_agrees_with_its_date} should make impossible, so persisting one through
     * {@link #save} would only prove the CHECK works. The entity is built directly and handed back by a mocked
     * repository instead, to prove what actually matters: such a row is passed over rather than throwing mid-tick and
     * aborting the rest of the organization's sweep.
     */
    @Test
    void aRowThatContradictsItsOwnCheckIsPassedOverRatherThanAbortingTheSweep() {

        var contradictory = SsoConnectionRecordMother.any().organizationId(ORGANIZATION).protocol(SsoProtocol.OIDC)
                .oidcSecretExpiry(SecretExpiry.DATED).oidcSecretExpiresAt(null).build();
        var repositoryMock = mock(SsoConnectionStore.class);
        when(repositoryMock.findByOrganizationId(ORGANIZATION)).thenReturn(List.of(contradictory));

        new SsoWatchUnit(repositoryMock, source, permissionHolders, port, new PublicUrlProperties("https://axonia.dev"),
                Clock.fixed(NOW, ZoneOffset.UTC)).check(ORGANIZATION);

        verifyNoInteractions(port);
    }

    @Test
    void addressesTheWarningToTheHoldersOfSsoWrite() {

        save(anOidcConnection().oidcSecretExpiry("DATED").oidcSecretExpiresAt(NOW.plus(30, ChronoUnit.DAYS)));
        when(permissionHolders.userIdsWith(ORGANIZATION, SsoAccess.WRITE.code()))
                .thenReturn(List.of("admin-1", "admin-2"));

        unit().check(ORGANIZATION);

        verify(port).enqueue(argThat(m -> m.recipientUserIds().equals(List.of("admin-1", "admin-2"))));
    }

    @Test
    void logsRatherThanEnqueuingWhenNobodyHoldsSsoWrite() {

        var connection = save(
                anOidcConnection().oidcSecretExpiry("DATED").oidcSecretExpiresAt(NOW.plus(30, ChronoUnit.DAYS)));
        when(permissionHolders.userIdsWith(ORGANIZATION, SsoAccess.WRITE.code())).thenReturn(List.of());

        unit().check(ORGANIZATION);

        verifyNoInteractions(port);
        assertThat(reload(connection).getExpiryWarnedThresholdDays()).isEqualTo(30);
    }

    /**
     * Nothing validates {@code oidcSecretExpiresAt} as future, so a mistyped past date must still be passed over rather
     * than producing a mail reading a negative day count.
     */
    @Test
    void aCredentialAlreadyPastItsStatedExpiryIsPassedOverRatherThanWarningWithANegativeDayCount() {

        save(anOidcConnection().oidcSecretExpiry("DATED").oidcSecretExpiresAt(NOW.minus(1, ChronoUnit.DAYS)));

        unit().check(ORGANIZATION);

        verifyNoInteractions(port);
    }

    /**
     * {@code sessionTitle} feeds the mail shell's shared {@code h1} and the in-app panel headline, while
     * {@code connectionName} feeds this template's own subject and {@code .txt} body directly. Nothing else in the
     * codebase keeps the two from disagreeing - only this assertion does.
     */
    @Test
    void statesTheSessionTitleAndConnectionNameIdentically() {

        save(anOidcConnection().displayName("Acme Okta").oidcSecretExpiry("DATED")
                .oidcSecretExpiresAt(NOW.plus(30, ChronoUnit.DAYS)));

        unit().check(ORGANIZATION);

        verify(port).enqueue(argThat(m -> m.facts().get("connectionName").equals("Acme Okta")
                && m.facts().get("connectionName").equals(m.facts().get("sessionTitle"))));
    }

    static Stream<Arguments> providerNames() {

        return Stream.of(Arguments.of(IdpProvider.ENTRA, "Microsoft Entra ID"), Arguments.of(IdpProvider.OKTA, "Okta"),
                Arguments.of(IdpProvider.GOOGLE, "Google Workspace"),
                Arguments.of(IdpProvider.GENERIC_OIDC, "Generic OIDC"));
    }

    /**
     * Mirrors the console's own {@code provider-catalogue.ts#providerLabel}, by hand rather than by a shared source -
     * see {@link SsoWatchUnit#providerName} for why. Every arm of that mapping is asserted here, not just the generic
     * fallback the other tests in this class happen to exercise.
     */
    @ParameterizedTest
    @MethodSource("providerNames")
    void namesTheProviderTheSameWayTheConsoleDoes(IdpProvider provider, String expectedProviderName) {

        save(anOidcConnection().provider(provider.name()).oidcSecretExpiry("DATED")
                .oidcSecretExpiresAt(NOW.plus(30, ChronoUnit.DAYS)));

        unit().check(ORGANIZATION);

        verify(port).enqueue(argThat(m -> m.facts().get("providerName").equals(expectedProviderName)));
    }

    private SsoWatchUnit unit() {

        return new SsoWatchUnit(ssoConnectionStore, source, permissionHolders, port,
                new PublicUrlProperties("https://axonia.dev"), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private SsoConnectionEntity save(SsoConnectionEntity.SsoConnectionEntityBuilder builder) {

        return repository.save(builder.build());
    }

    private SsoConnectionEntity reload(SsoConnectionEntity connection) {

        return repository.findByOrganizationIdAndId(ORGANIZATION, connection.getId()).orElseThrow();
    }

    private static SsoConnectionEntity.SsoConnectionEntityBuilder aConnection() {

        return SsoConnectionEntityMother.any().organizationId(ORGANIZATION).protocol("SAML");
    }

    private static SsoConnectionEntity.SsoConnectionEntityBuilder anOidcConnection() {

        return SsoConnectionEntityMother.any().organizationId(ORGANIZATION).protocol("OIDC");
    }

    private static SamlIdpMetadata metadata() {

        return new SamlIdpMetadata("https://idp.acme.example/entity", "https://idp.acme.example/sso",
                List.of("MIIB-fake-certificate"));
    }
}
