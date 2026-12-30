package dev.axonia.broker.domain;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.api.ConnectionTestOutcome;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The step-three tick, whose meaning differs by protocol. Pinned here rather than only through the service, because
 * that difference is the thing a future reader is most likely to flatten.
 */
class ConnectionHandoverTest {

    private static final Instant ACKNOWLEDGED = Instant.parse("2026-09-05T09:00:00Z");

    /** Checked: the customer published their metadata and axonia received it. */
    @Test
    void samlIsHandedOverWhenTheMetadataCameBack() {

        assertThat(ConnectionHandover.of(SsoProtocol.SAML, "https://idp.acme/saml/sso", null, null)).isTrue();
    }

    @Test
    void samlIsNotHandedOverWhileItsMetadataIsStillMissing() {

        assertThat(ConnectionHandover.of(SsoProtocol.SAML, null, null, null)).isFalse();
    }

    @Test
    void samlTreatsABlankDestinationAsNoMetadataAtAll() {

        assertThat(ConnectionHandover.of(SsoProtocol.SAML, "   ", null, null)).isFalse();
    }

    /**
     * An acknowledgement stamp says nothing about SAML: there the handover is the metadata and only the metadata, so an
     * OIDC-shaped assertion left on a SAML row must not tick the step.
     */
    @Test
    void samlIgnoresTheAcknowledgementStamp() {

        assertThat(ConnectionHandover.of(SsoProtocol.SAML, null, ACKNOWLEDGED, null)).isFalse();
    }

    /** Asserted, never checked: nothing here can see inside the customer's own OIDC client. */
    @Test
    void oidcIsHandedOverOnlyOnceAnAdministratorSaysSo() {

        assertThat(ConnectionHandover.of(SsoProtocol.OIDC, null, ACKNOWLEDGED, null)).isTrue();
    }

    @Test
    void oidcIsNotHandedOverBeforeAnybodySaysSo() {

        assertThat(ConnectionHandover.of(SsoProtocol.OIDC, null, null, null)).isFalse();
    }

    /**
     * The defect this branch exists for. Nothing requires the attestation button before the sign-in test, and skipping
     * it is the ordinary path, so a connection could be Live with a domain routing through it and still be stuck on
     * step three forever, unable to finish its own walk.
     *
     * <p>
     * The evidence is strictly stronger than the attestation it replaces: an OpenID provider refuses an unregistered
     * redirect URI before it issues anything, so a test that came back with an identity could not have happened unless
     * the callback was registered.
     */
    @Test
    void oidcIsHandedOverByAPassedSignInTestWithNoAttestationAtAll() {

        assertThat(ConnectionHandover.of(SsoProtocol.OIDC, null, null, ConnectionTestOutcome.PASSED)).isTrue();
    }

    @Test
    void oidcIsNotHandedOverByATestThatFailed() {

        assertThat(ConnectionHandover.of(SsoProtocol.OIDC, null, null, ConnectionTestOutcome.FAILED)).isFalse();
    }

    /**
     * SAML is untouched by the test outcome for the same reason it is untouched by the attestation: there the handover
     * is the metadata and only the metadata.
     */
    @Test
    void samlIgnoresAPassedSignInTest() {

        assertThat(ConnectionHandover.of(SsoProtocol.SAML, null, null, ConnectionTestOutcome.PASSED)).isFalse();
    }
}
