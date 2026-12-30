package dev.axonia.broker.domain;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.EntraTenantGuard;
import dev.axonia.identity.api.IdpProvider;

import static org.assertj.core.api.Assertions.assertThat;

class EntraIssuerTest {

    private static final String TENANT = "a1b2c3d4-0000-4000-8000-0123456789ab";

    private final EntraTenantGuard guard = new EntraTenantGuard();

    /**
     * Confirmed against a live directory: its OpenID discovery returns an issuer of precisely this form, so what axonia
     * builds is the string Microsoft itself declares rather than a plausible guess.
     */
    @Test
    void derivesTheIssuerFromTheDirectoryId() {

        assertThat(EntraIssuer.of(TENANT))
                .isEqualTo("https://login.microsoftonline.com/a1b2c3d4-0000-4000-8000-0123456789ab/v2.0");
    }

    /**
     * The test that matters. {@link EntraTenantGuard} is unchanged and exactly as strict as it was; this asserts that
     * the string axonia now builds passes it, rather than that the guard was loosened to let something through.
     */
    @Test
    void theDerivedIssuerSatisfiesTheGuardThatPinsTheHost() {

        // given
        var config = OidcIssuerSource.resolvedInto(IdpProvider.ENTRA, SsoProtocol.OIDC, TENANT,
                credentialWithNoIssuer());

        // when
        var actual = guard.validatedTenantForCreate(IdpProvider.ENTRA, TENANT, SsoProtocol.OIDC, config);

        // then
        assertThat(actual).isEqualTo(TENANT);
    }

    /** What an Entra body now carries: a client and a secret, and nothing saying where to send anybody. */
    private static SsoProviderConfig credentialWithNoIssuer() {

        return new SsoProviderConfig(new SsoProviderConfig.OidcConfig(null, "cid", "sec", null), null);
    }
}
