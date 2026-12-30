package dev.axonia.broker.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.broker.application.ConnectionIssuerCheck.Verdict;
import dev.axonia.broker.application.port.out.OpenIdDiscovery;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.broker.domain.SsoProtocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@MockitoSettings
class ConnectionIssuerCheckTest {

    private static final String ISSUER = "https://login.acme.example/realms/staff";

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-09-05T09:00:00Z"), ZoneOffset.UTC);

    @Mock
    private OpenIdDiscovery discovery;

    private ConnectionIssuerCheck check() {

        return new ConnectionIssuerCheck(discovery, CLOCK);
    }

    // ── OIDC ──────────────────────────────────────────────────────────────────

    @Test
    void oidc_aProviderNamingTheConfiguredIssuerAnswered() {

        when(discovery.issuerAt(ISSUER)).thenReturn(Optional.of(ISSUER));

        assertThat(check().verdictFor(oidc(ISSUER))).isEqualTo(Verdict.ANSWERED);
    }

    @Test
    void oidc_nothingAnsweredAtAll() {

        when(discovery.issuerAt(ISSUER)).thenReturn(Optional.empty());

        assertThat(check().verdictFor(oidc(ISSUER))).isEqualTo(Verdict.NO_ANSWER);
    }

    /**
     * The failure this check exists for. A shortened issuer very often answers 200 - from a load balancer, a marketing
     * site, or the provider's own tenant picker - so settling for any document would tick the credentials step for the
     * exact typo it is there to catch.
     */
    @Test
    void oidc_aProviderNamingSomebodyElseIsNotAnAnswer() {

        when(discovery.issuerAt("https://login.acme.example"))
                .thenReturn(Optional.of("https://login.acme.example/realms/other"));

        assertThat(check().verdictFor(oidc("https://login.acme.example"))).isEqualTo(Verdict.NO_ANSWER);
    }

    /** A trailing slash is punctuation, not a different issuer - and providers disagree about writing one. */
    @Test
    void oidc_aTrailingSlashOnEitherSideStillMatches() {

        when(discovery.issuerAt(ISSUER + "/")).thenReturn(Optional.of(ISSUER));

        assertThat(check().verdictFor(oidc(ISSUER + "/"))).isEqualTo(Verdict.ANSWERED);
    }

    /**
     * OpenID Connect Core requires the returned issuer to be identical to the one used, so a provider that only differs
     * by case is out of spec. Accepting it here would hide that rather than surface it.
     */
    @Test
    void oidc_anIssuerDifferingOnlyByCaseIsNotAMatch() {

        when(discovery.issuerAt(ISSUER)).thenReturn(Optional.of(ISSUER.toUpperCase(java.util.Locale.ROOT)));

        assertThat(check().verdictFor(oidc(ISSUER))).isEqualTo(Verdict.NO_ANSWER);
    }

    /**
     * A row written before the issuer was kept on it. Nothing was asked, so nothing may be reported - reporting
     * {@code NO_ANSWER} would say a check ran and failed, which is the lie the whole derivation exists to stop.
     */
    @Test
    void oidc_aConnectionCarryingNoIssuerIsNotCheckable() {

        assertThat(check().verdictFor(oidc(null))).isEqualTo(Verdict.NOT_CHECKABLE);

        verify(discovery, never()).issuerAt(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void oidc_aBlankIssuerIsNotCheckableEither() {

        assertThat(check().verdictFor(oidc("   "))).isEqualTo(Verdict.NOT_CHECKABLE);

        verify(discovery, never()).issuerAt(org.mockito.ArgumentMatchers.any());
    }

    // ── SAML ──────────────────────────────────────────────────────────────────

    /**
     * No network at all. {@link SamlMetadataParser} refuses a document missing the SSO destination, the entity id or
     * the signing certificate and is the only writer of this column, so a value here witnesses all three.
     */
    @Test
    void saml_metadataThatParsedIsTheAnswer() {

        assertThat(check().verdictFor(saml("https://idp.acme/saml/sso"))).isEqualTo(Verdict.ANSWERED);

        verify(discovery, never()).issuerAt(org.mockito.ArgumentMatchers.any());
    }

    /**
     * A draft whose metadata has never arrived has not been asked anything, and the console offers exactly this state
     * as the way to start a SAML connection: the metadata is supplied at the Connect step. Stamping it {@code false}
     * opened every new SAML connection on a red alert pointing at the step before the one that owns the remedy.
     */
    @Test
    void saml_aDraftWhoseMetadataNeverArrivedHasNotBeenChecked() {

        assertThat(check().verdictFor(saml(null))).isEqualTo(Verdict.NOT_CHECKABLE);
    }

    @Test
    void saml_blankMetadataCountsAsNone() {

        assertThat(check().verdictFor(saml("   "))).isEqualTo(Verdict.NOT_CHECKABLE);
    }

    /**
     * Metadata that was held and is now gone is a different thing, and must stay an answer. Clearing the document is a
     * real change to a real fact, and leaving the earlier {@code true} standing would keep two ticks alive for a
     * document the connection no longer holds.
     */
    @Test
    void saml_metadataThatWasHeldAndClearedIsAnAnswer() {

        assertThat(check().verdictFor(saml(null).toBuilder().issuerReachable(true).build()))
                .isEqualTo(Verdict.NO_ANSWER);
    }

    // ── stamping ──────────────────────────────────────────────────────────────

    @Test
    void stamped_recordsTheVerdictAndWhenItWasTaken() {

        when(discovery.issuerAt(ISSUER)).thenReturn(Optional.of(ISSUER));

        var stamped = check().stamped(oidc(ISSUER));

        assertThat(stamped.getIssuerReachable()).isTrue();
        assertThat(stamped.getIssuerCheckedAt()).isEqualTo(Instant.parse("2026-09-05T09:00:00Z"));
    }

    @Test
    void stamped_recordsAFailedCheckAsFalseRatherThanLeavingItUnknown() {

        when(discovery.issuerAt(ISSUER)).thenReturn(Optional.empty());

        var stamped = check().stamped(oidc(ISSUER));

        assertThat(stamped.getIssuerReachable()).isFalse();
        assertThat(stamped.getIssuerCheckedAt()).isEqualTo(Instant.parse("2026-09-05T09:00:00Z"));
    }

    /** Nothing was asked, so the stored verdict and its timestamp survive untouched rather than being overwritten. */
    @Test
    void stamped_aConnectionWithNothingToCheckKeepsWhatItHad() {

        var stored = oidc(null).toBuilder().issuerReachable(true).issuerCheckedAt(Instant.parse("2026-08-01T00:00:00Z"))
                .build();

        var stamped = check().stamped(stored);

        assertThat(stamped.getIssuerReachable()).isTrue();
        assertThat(stamped.getIssuerCheckedAt()).isEqualTo(Instant.parse("2026-08-01T00:00:00Z"));
    }

    /**
     * The port is written never to throw for an unreachable provider, so reaching this catch means something worse went
     * wrong. It still must not take the connection write down with it: this runs at the end of every create and update.
     */
    @Test
    void stamped_aCheckThatBlowsUpChangesNothing() {

        when(discovery.issuerAt(ISSUER)).thenThrow(new IllegalStateException("client blew up"));

        var stamped = check().stamped(oidc(ISSUER));

        assertThat(stamped.getIssuerReachable()).isNull();
        assertThat(stamped.getIssuerCheckedAt()).isNull();
    }

    private static SsoConnectionRecord oidc(String issuer) {

        return SsoConnectionRecord.builder().id(1L).organizationId("default").protocol(SsoProtocol.OIDC)
                .oidcIssuer(issuer).build();
    }

    private static SsoConnectionRecord saml(String ssoUrl) {

        return SsoConnectionRecord.builder().id(1L).organizationId("default").protocol(SsoProtocol.SAML)
                .samlSsoUrl(ssoUrl).build();
    }
}
