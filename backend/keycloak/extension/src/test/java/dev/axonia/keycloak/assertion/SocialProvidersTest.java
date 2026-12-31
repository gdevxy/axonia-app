package dev.axonia.keycloak.assertion;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.ws.rs.ext.RuntimeDelegate;

import org.apache.http.impl.client.HttpClients;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.broker.provider.IdentityBrokerException;
import org.keycloak.broker.provider.IdentityProviderFactory;
import org.keycloak.broker.provider.UserAuthenticationIdentityProvider;
import org.keycloak.connections.httpclient.HttpClientProvider;
import org.keycloak.models.KeycloakContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.keycloak.sessions.AuthenticationSessionModel;

import com.sun.net.httpserver.HttpServer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialProvidersTest {

    private static final String ADDRESS = "ada@northwind.example";

    private final KeycloakSession session = Arrivals.northwind();
    private final RealmModel realm = mock(RealmModel.class);
    private final UserModel user = mock(UserModel.class);
    private final UserProvider users = mock(UserProvider.class);
    private final Map<String, String> answers = new ConcurrentHashMap<>();
    private HttpServer github;

    enum Social {

        GOOGLE(new GoogleProviderFactory()), GITHUB(new GitHubProviderFactory());

        private final IdentityProviderFactory<?> factory;

        Social(IdentityProviderFactory<?> factory) {
            this.factory = factory;
        }

        UserAuthenticationIdentityProvider<?> provider(KeycloakSession session) {
            return (UserAuthenticationIdentityProvider<?>) factory.create(session, Arrivals.provider(alias(), null));
        }

        String alias() {
            return factory.getId();
        }
    }

    @BeforeAll
    static void aRestRuntime() {
        RuntimeDelegate.setInstance(mock(RuntimeDelegate.class, RETURNS_DEEP_STUBS));
    }

    @AfterAll
    static void noRestRuntime() {
        RuntimeDelegate.setInstance(null);
    }

    @BeforeEach
    void aGitHubToAsk() throws IOException {

        when(session.users()).thenReturn(users);
        when(session.getContext()).thenReturn(mock(KeycloakContext.class));
        var client = mock(HttpClientProvider.class);
        when(client.getHttpClient()).thenReturn(HttpClients.createDefault());
        when(client.getMaxConsumedResponseSize()).thenReturn(HttpClientProvider.DEFAULT_MAX_CONSUMED_RESPONSE_SIZE);
        when(session.getProvider(HttpClientProvider.class)).thenReturn(client);
        github = HttpServer.create(new InetSocketAddress(0), 0);
        github.createContext("/", exchange -> {
            var body = answers.get(exchange.getRequestURI().getPath());
            var bytes = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(body == null ? 403 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        github.start();
    }

    @AfterEach
    void noGitHub() {
        github.stop(0);
    }

    @ParameterizedTest
    @EnumSource
    void eachTakesThePlaceOfKeycloaks(Social social) {

        assertThat(social.factory.order()).isPositive();
        assertThat(social.alias()).isEqualTo(social.name().toLowerCase(Locale.ROOT));
    }

    @ParameterizedTest
    @EnumSource
    void aNewAccountIsNamedByTheProviderAndItsId(Social social) {

        assertThat(arrive(social, true).getModelUsername()).isEqualTo(social.alias() + ".upstream-subject");
    }

    @ParameterizedTest
    @EnumSource
    void itIsNotLinkedOnRequest(Social social) {

        var refused = Arrivals.refusalPage(session);
        var asked = arriving(social, true);
        asked.setAuthenticationSession(Arrivals.askingForALink());
        var provider = social.provider(session);

        assertThat(provider.performLogin(request(Arrivals.askingForALink()))).isSameAs(refused);
        assertThatThrownBy(() -> provider.performLogin(request(mock(AuthenticationSessionModel.class))))
                .isInstanceOf(IdentityBrokerException.class);
        assertThatThrownBy(() -> provider.preprocessFederatedIdentity(session, realm, asked))
                .isInstanceOf(IdentityBrokerException.class);
    }

    @Test
    void googleKeepsAnAddressItVerified() {

        assertThat(arrive(Social.GOOGLE, true).getEmail()).isEqualTo(ADDRESS);
    }

    @Test
    void googleKeepsNoOther() {

        assertThat(arrive(Social.GOOGLE, false).getEmail()).isNull();
        var unsaid = arrive(Social.GOOGLE, null);
        assertThat(unsaid.getEmail()).isNull();
        assertThat(unsaid.getUsername()).isEqualTo("google.upstream-subject");
    }

    @ParameterizedTest
    @EnumSource
    void anAccountWithoutAnAddressTakesTheVerifiedOne(Social social) {

        signInAgain(social, ADDRESS);

        verify(user).setEmail(ADDRESS);
        verify(user).setEmailVerified(true);
    }

    @ParameterizedTest
    @EnumSource
    void anAddressHeldAlreadyStaysWhereItIs(Social social) {

        when(users.getUserByEmail(realm, ADDRESS)).thenReturn(mock(UserModel.class));
        signInAgain(social, ADDRESS);
        when(user.getEmail()).thenReturn("ada@elsewhere.example");
        signInAgain(social, ADDRESS);
        signInAgain(social, null);

        verify(user, never()).setEmail(any());
    }

    @Test
    void gitHubGivesTheAddressItListsAsVerified() {

        answers.put("/user", "{\"id\":7,\"login\":\"ada\",\"name\":\"Ada L\",\"email\":\"shown@x.example\"}");
        answers.put("/user/emails", "[{\"email\":\"shown@x.example\",\"primary\":true,\"verified\":true}]");

        var person = askGitHub();

        assertThat(person.getId()).isEqualTo("7");
        assertThat(person.getEmail()).isEqualTo("shown@x.example");
        assertThat(person.getFirstName()).isEqualTo("Ada");
    }

    @Test
    void somebodyWithoutANameOnGitHubIsCalledByTheirLogin() {

        answers.put("/user", "{\"id\":7,\"login\":\"ada\",\"name\":null,\"email\":\"shown@x.example\"}");

        var person = askGitHub();

        assertThat(person.getEmail()).isNull();
        assertThat(person.getFirstName()).isEqualTo("ada");
    }

    @Test
    void withoutAProfileNobodySignsInWithGitHub() {
        assertThatThrownBy(this::askGitHub).isInstanceOf(IdentityBrokerException.class);
    }

    private BrokeredIdentityContext askGitHub() {

        var model = Arrivals.provider("github", null);
        var url = "http://localhost:" + github.getAddress().getPort();
        model.getConfig().putAll(Map.of("baseUrl", url, "apiUrl", url));
        return new GitHubProviderFactory().create(session, model)
                .getFederatedIdentity("{\"access_token\":\"token\",\"token_type\":\"bearer\"}");
    }

    private BrokeredIdentityContext arrive(Social social, Boolean verified) {

        var context = arriving(social, verified);
        social.provider(session).preprocessFederatedIdentity(session, realm, context);
        return context;
    }

    private static BrokeredIdentityContext arriving(Social social, Boolean verified) {

        var context = Arrivals.through(Arrivals.provider(social.alias(), null), ADDRESS);
        context.getContextData().put("email_verified", verified);
        return context;
    }

    private void signInAgain(Social social, String address) {

        var context = arriving(social, true);
        context.setEmail(address);
        context.setAuthenticationSession(mock(AuthenticationSessionModel.class));
        social.provider(session).updateBrokeredEmail(session, realm, user, context);
    }

    private AuthenticationRequest request(AuthenticationSessionModel signingIn) {
        return new AuthenticationRequest(session, realm, signingIn, null, null, null, null);
    }
}
