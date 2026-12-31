package dev.axonia.keycloak.assertion;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import jakarta.ws.rs.core.Response;

import org.keycloak.broker.oidc.OIDCIdentityProvider;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.forms.login.LoginFormsProvider;
import org.keycloak.models.IdentityProviderMapperModel;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderStorageProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakTransactionManager;
import org.keycloak.models.OrganizationDomainModel;
import org.keycloak.models.OrganizationModel;
import org.keycloak.organization.OrganizationProvider;
import org.keycloak.representations.JsonWebToken;
import org.keycloak.sessions.AuthenticationSessionModel;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Somebody arriving through {@link #ALIAS}, whose Organization has proved {@code northwind.example}. */
final class Arrivals {

    static final String ALIAS = "northwind";
    static final String CONNECTION = "northwind-connection";
    static final String ORGANIZATION = "northwind-organization";

    private Arrivals() {
    }

    static IdentityProviderModel provider(String alias, String connection, String... organizations) {

        var provider = new IdentityProviderModel();
        provider.setAlias(alias);
        provider.setEnabled(true);
        provider.setTrustEmail(true);
        provider.setOrganizationIds(Set.of(organizations));
        if (connection != null) {
            provider.getConfig().put("axonia.connection", connection);
        }
        return provider;
    }

    static IdentityProviderModel connection() {
        return provider(ALIAS, CONNECTION, ORGANIZATION);
    }

    static BrokeredIdentityContext through(IdentityProviderModel provider, String address) {

        var context = new BrokeredIdentityContext("upstream-subject", provider);
        context.setEmail(address);
        return context;
    }

    static void claims(BrokeredIdentityContext context, Map<String, Object> claims) {

        var token = new JsonWebToken();
        claims.forEach(token::setOtherClaims);
        context.getContextData().put(OIDCIdentityProvider.VALIDATED_ID_TOKEN, token);
    }

    static IdentityProviderMapperModel importer(String attribute, String claim) {

        var mapper = new IdentityProviderMapperModel();
        mapper.setConfig(attribute == null
                ? Map.of()
                : Map.of("user.attribute", attribute, "claim", claim, "attribute.name", claim));
        return mapper;
    }

    static KeycloakSession session(OrganizationDomainModel... domains) {

        var session = mock(KeycloakSession.class);
        var organizations = mock(OrganizationProvider.class);
        var organization = mock(OrganizationModel.class);
        when(session.getProvider(OrganizationProvider.class)).thenReturn(organizations);
        when(organizations.getById(ORGANIZATION)).thenReturn(organization);
        when(organization.getDomains()).thenAnswer(call -> Stream.of(domains));
        return session;
    }

    static KeycloakSession northwind() {
        return session(routed("northwind.example"));
    }

    /** A domain {@code alias} was given by the directory that vouches for it, and no DNS zone proves. */
    static OrganizationDomainModel vouchedFor(String name, String alias) {
        return new OrganizationDomainModel(name, false, alias, true);
    }

    static OrganizationDomainModel routed(String name) {
        return new OrganizationDomainModel(name, true, ALIAS, true);
    }

    static AuthenticationSessionModel askingForALink() {

        var asking = mock(AuthenticationSessionModel.class);
        when(asking.getAuthNote("LINKING_IDENTITY_PROVIDER")).thenReturn("asked");
        return asking;
    }

    /** The page {@code session} answers a refusal with. */
    static Response refusalPage(KeycloakSession session) {

        when(session.getTransactionManager()).thenReturn(mock(KeycloakTransactionManager.class));
        var pages = mock(LoginFormsProvider.class, RETURNS_SELF);
        when(session.getProvider(LoginFormsProvider.class)).thenReturn(pages);
        var refused = mock(Response.class);
        when(pages.createErrorPage(Response.Status.BAD_REQUEST)).thenReturn(refused);
        return refused;
    }

    static void realmHolds(KeycloakSession session, List<IdentityProviderModel> providers) {

        var storage = mock(IdentityProviderStorageProvider.class);
        when(session.identityProviders()).thenReturn(storage);
        when(storage.getMappersByAliasStream(any())).thenAnswer(call -> Stream.empty());
        providers.forEach(provider -> when(storage.getByAlias(provider.getAlias())).thenReturn(provider));
    }
}
