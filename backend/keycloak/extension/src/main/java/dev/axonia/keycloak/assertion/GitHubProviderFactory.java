package dev.axonia.keycloak.assertion;

import java.io.IOException;

import jakarta.ws.rs.core.Response;

import org.keycloak.broker.oidc.OAuth2IdentityProviderConfig;
import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.broker.provider.IdentityBrokerException;
import org.keycloak.events.EventBuilder;
import org.keycloak.http.simple.SimpleHttp;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.social.github.GitHubIdentityProvider;
import org.keycloak.social.github.GitHubIdentityProviderFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

/** Keycloak's GitHub provider, under its own id, keeping an address GitHub lists as verified. */
public class GitHubProviderFactory extends GitHubIdentityProviderFactory {

    @Override
    public int order() {
        return 1;
    }

    @Override
    public GitHubIdentityProvider create(KeycloakSession session, IdentityProviderModel model) {
        return new Provider(session, new OAuth2IdentityProviderConfig(model));
    }

    private static final class Provider extends GitHubIdentityProvider {

        private static final String SHOWN_ADDRESS = "email";
        private static final String NAME = "name";
        private static final String EVERY_ADDRESS = "?per_page=100";

        Provider(KeycloakSession session, OAuth2IdentityProviderConfig config) {
            super(session, config);
        }

        @Override
        public Response performLogin(AuthenticationRequest request) {
            return LinkingOnRequest.refusal(request).orElseGet(() -> super.performLogin(request));
        }

        @Override
        protected BrokeredIdentityContext doGetFederatedIdentity(String accessToken) {

            JsonNode profile;
            try {
                profile = read(getConfig().getUserInfoUrl(), accessToken);
            } catch (IOException e) {
                throw new IdentityBrokerException("GitHub did not answer with a profile", e);
            }
            var shown = getJsonProperty(profile, SHOWN_ADDRESS);
            var context = extractIdentityFromProfile(null, profile);
            context.setEmail(GitHubAddresses.verified(addresses(accessToken), shown));
            return context;
        }

        /** The profile says neither whether its address is verified nor, for many people, a name. */
        @Override
        protected BrokeredIdentityContext extractIdentityFromProfile(EventBuilder event, JsonNode profile) {

            var person = (ObjectNode) profile.deepCopy();
            person.remove(SHOWN_ADDRESS);
            if (getJsonProperty(person, NAME) == null) {
                person.set(NAME, person.get("login"));
            }
            return super.extractIdentityFromProfile(event, person);
        }

        /** Nobody is kept out because GitHub does not list their addresses: a later sign-in brings one. */
        private JsonNode addresses(String accessToken) {

            try {
                return read(getConfig().getConfig().get(EMAIL_URL_KEY) + EVERY_ADDRESS, accessToken);
            } catch (IOException e) {
                logger.warnf("GitHub did not list the addresses of somebody signing in: %s", e.getMessage());
                return JsonNodeFactory.instance.arrayNode();
            }
        }

        private JsonNode read(String url, String accessToken) throws IOException {

            try (var response = SimpleHttp.create(session).doGet(url).header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/json").asResponse()) {
                if (response.getStatus() != Response.Status.OK.getStatusCode()) {
                    throw new IOException("status " + response.getStatus());
                }
                return response.asJson();
            }
        }

        @Override
        public void preprocessFederatedIdentity(KeycloakSession session, RealmModel realm,
                BrokeredIdentityContext context) {

            super.preprocessFederatedIdentity(session, realm, context);
            SocialArrival.begin(context);
        }

        @Override
        public void updateBrokeredEmail(KeycloakSession session, RealmModel realm, UserModel user,
                BrokeredIdentityContext context) {

            super.updateBrokeredEmail(session, realm, user, context);
            SocialArrival.fillAddress(session, realm, user, context);
        }
    }
}
