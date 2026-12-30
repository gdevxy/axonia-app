package dev.axonia.broker.domain;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.SsoProviderConfigMapper;
import dev.axonia.identity.api.IdpProvider;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OidcIssuerSourceTest {

    private static final String SAML_XML = """
            <EntityDescriptor entityID="https://idp.acme/sso" xmlns="urn:oasis:names:tc:SAML:2.0:metadata">
              <IDPSSODescriptor>
                <KeyDescriptor use="signing"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#">
                  <X509Data><X509Certificate>MIIBcert</X509Certificate></X509Data></KeyInfo></KeyDescriptor>
                <SingleSignOnService Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST"
                    Location="https://idp.acme/saml/sso"/>
              </IDPSSODescriptor>
            </EntityDescriptor>""";

    private static final String TENANT = "a1b2c3d4-0000-4000-8000-0123456789ab";

    @Test
    void entra_derivesTheIssuerFromTheDirectoryId() {

        // given - the body carries no issuer at all, which is the whole point of the change
        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig(null, "cid", "secret", null), null);

        // when
        var actual = OidcIssuerSource.resolvedInto(IdpProvider.ENTRA, SsoProtocol.OIDC, TENANT, config);

        // then
        assertThat(actual.oidc().issuer()).isEqualTo("https://login.microsoftonline.com/" + TENANT + "/v2.0");
        assertThat(actual.oidc().clientId()).isEqualTo("cid");
        assertThat(actual.oidc().clientSecret()).isEqualTo("secret");
    }

    /** Blank is "not supplied", which is what the console sends: the input the value came from is not drawn. */
    @Test
    void entraWithABlankIssuer_derivesRatherThanRefusing() {

        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig("  ", "cid", "secret", null), null);

        assertThat(OidcIssuerSource.resolvedInto(IdpProvider.ENTRA, SsoProtocol.OIDC, TENANT, config).oidc().issuer())
                .isEqualTo("https://login.microsoftonline.com/" + TENANT + "/v2.0");
    }

    /**
     * Refused rather than overwritten, even when the supplied value is the very one axonia would have derived. An API
     * client that believes it chose the sign-in address has to be told it did not, or the next value it sends - a
     * different one - would be dropped just as silently.
     */
    @Test
    void entraCarryingAnIssuer_isRefused() {

        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig(
                "https://login.microsoftonline.com/" + TENANT + "/v2.0", "cid", "secret", null), null);

        assertThatThrownBy(() -> OidcIssuerSource.resolvedInto(IdpProvider.ENTRA, SsoProtocol.OIDC, TENANT, config))
                .isInstanceOf(ValidationException.class).hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH")
                .hasMessageContaining("issuer").hasMessageContaining("aadTenantId");
    }

    @Test
    void entraWithNoDirectoryId_isRefused() {

        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig(null, "cid", "secret", null), null);

        assertThatThrownBy(() -> OidcIssuerSource.resolvedInto(IdpProvider.ENTRA, SsoProtocol.OIDC, null, config))
                .isInstanceOf(ValidationException.class).hasFieldOrPropertyWithValue("code", "SSO_CONFIG_MISMATCH")
                .hasMessageContaining("aadTenantId");
    }

    /**
     * The requirement moved, it did not vanish: a vendor with no derivation of its own still has to say where its
     * provider lives, or the connection would be saved with no address at all.
     */
    @Test
    void genericOidcWithNoIssuer_isRefused() {

        var config = new SsoProviderConfig(new SsoProviderConfig.OidcConfig("  ", "cid", "secret", null), null);

        assertThatThrownBy(
                () -> OidcIssuerSource.resolvedInto(IdpProvider.GENERIC_OIDC, SsoProtocol.OIDC, null, config))
                .isInstanceOf(ValidationException.class).hasFieldOrPropertyWithValue("code", "SSO_ISSUER_INVALID")
                .hasMessageContaining("GENERIC_OIDC");
    }

    @Test
    void genericOidcWithAnIssuer_keepsItUntouched() {

        var config = new SsoProviderConfig(
                new SsoProviderConfig.OidcConfig("https://acme.okta.com", "cid", "secret", null), null);

        assertThat(OidcIssuerSource.resolvedInto(IdpProvider.GENERIC_OIDC, SsoProtocol.OIDC, null, config))
                .isSameAs(config);
    }

    /** A SAML connection has no issuer to derive or demand, and an Entra one is no exception. */
    @Test
    void saml_leavesTheConfigAlone() {

        var config = new SsoProviderConfig(null, SAML_XML);

        assertThat(OidcIssuerSource.resolvedInto(IdpProvider.ENTRA, SsoProtocol.SAML, TENANT, config)).isSameAs(config);
    }

    /**
     * An OIDC body with no oidc block at all is left for {@link SsoProviderConfigMapper#toBrokerConfig} to refuse,
     * which names the actual problem. Deriving into a null block would throw, and refusing here would report a missing
     * issuer on a body missing far more than that.
     */
    @Test
    void oidcProtocolWithNoOidcBlock_leavesTheConfigForTheAlignmentCheck() {

        var config = new SsoProviderConfig(null, SAML_XML);

        assertThat(OidcIssuerSource.resolvedInto(IdpProvider.ENTRA, SsoProtocol.OIDC, TENANT, config)).isSameAs(config);
    }
}
