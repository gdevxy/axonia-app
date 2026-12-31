package dev.axonia.keycloak.assertion;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import javax.xml.datatype.XMLGregorianCalendar;

import jakarta.ws.rs.ext.RuntimeDelegate;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.keycloak.Config;
import org.keycloak.broker.provider.AuthenticationRequest;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.broker.provider.IdentityBrokerException;
import org.keycloak.broker.provider.IdentityProviderFactory;
import org.keycloak.broker.provider.IdentityProviderMapper;
import org.keycloak.broker.provider.UserAuthenticationIdentityProvider;
import org.keycloak.broker.saml.SAMLEndpoint;
import org.keycloak.dom.saml.v2.assertion.AssertionType;
import org.keycloak.dom.saml.v2.assertion.AttributeStatementType;
import org.keycloak.dom.saml.v2.assertion.AttributeType;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.IdentityProviderMapperModel;
import org.keycloak.models.IdentityProviderMapperSyncMode;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.KeycloakContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.SubjectCredentialManager;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.keycloak.organization.OrganizationProvider;
import org.keycloak.sessions.AuthenticationSessionModel;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Both protocols, through the two moments Keycloak gives them: an importer before the account is looked up, and the
 * provider onto an account that exists.
 */
class ConnectionImportTest {

    private static final String PROVEN = "ada@northwind.example";
    private static final String UNPROVEN = "ada@elsewhere.example";

    private final KeycloakSession session = Arrivals.northwind();
    private final RealmModel realm = mock(RealmModel.class);
    private final UserModel user = mock(UserModel.class);

    /** Keycloak's OIDC provider looks one up as its class loads, and only a running server brings its own. */
    @BeforeAll
    static void aRestRuntime() {
        RuntimeDelegate.setInstance(mock(RuntimeDelegate.class, RETURNS_DEEP_STUBS));
    }

    @AfterAll
    static void noRestRuntime() {
        RuntimeDelegate.setInstance(null);
    }

    @BeforeEach
    void anAccountWithoutAddressOrGroups() {

        when(session.users()).thenReturn(mock(UserProvider.class));
        when(user.getAttributeStream("groups")).thenAnswer(call -> Stream.of());
        Arrivals.realmHolds(session, List.of());
        when(session.getContext()).thenReturn(mock(KeycloakContext.class));
    }

    enum Protocol {

        OIDC(new OidcAttributeImporter(), new OidcProviderFactory()), SAML(new SamlAttributeImporter(),
                new SamlProviderFactory());

        private final IdentityProviderMapper importer;
        private final IdentityProviderFactory<?> factory;

        Protocol(IdentityProviderMapper importer, IdentityProviderFactory<?> factory) {
            this.importer = importer;
            this.factory = factory;
        }

        UserAuthenticationIdentityProvider<?> provider(KeycloakSession session, IdentityProviderModel model) {

            factory.init(new Config.SystemPropertiesScope("none."));
            return (UserAuthenticationIdentityProvider<?>) factory.create(session, model);
        }
    }

    @ParameterizedTest
    @EnumSource
    void eachIsPreferredToTheOneItExtends(Protocol protocol) {

        assertThat(protocol.factory.order()).isPositive();
        assertThat(protocol.factory.getId()).isEqualTo(protocol.name().toLowerCase(Locale.ROOT));
        assertThat(protocol.importer.order()).isPositive();
        assertThat(protocol.importer.getId()).isEqualTo(protocol.factory.getId() + "-user-attribute-idp-mapper");
    }

    @ParameterizedTest
    @EnumSource
    void aConnectionsUnprovenAddressReachesNeitherTheArrivalNorTheAccount(Protocol protocol) {

        var context = asserting(Arrivals.connection(), "email", UNPROVEN);

        run(protocol, "email", context);

        assertThat(context.getEmail()).isNull();
        verify(user, never()).setEmail(any());
    }

    @ParameterizedTest
    @EnumSource
    void aConnectionsProvenAddressReachesBoth(Protocol protocol) {

        var context = asserting(Arrivals.connection(), "email", PROVEN);

        run(protocol, "email", context);

        assertThat(context.getEmail()).isEqualTo(PROVEN);
        verify(user).setEmail(PROVEN);
    }

    @ParameterizedTest
    @EnumSource
    void aConnectionsGroupsAreStoredWithItsAlias(Protocol protocol) {

        var context = asserting(Arrivals.connection(), "groups", "a", "urn:b");

        run(protocol, "groups", context);

        assertThat(context.getAttributes().get("groups")).containsExactly("northwind:a", "northwind:urn:b");
        verify(user).setAttribute("groups", List.of("northwind:a", "northwind:urn:b"));
    }

    @ParameterizedTest
    @EnumSource
    void aConnectionAssertingNoGroupsClearsItsOwn(Protocol protocol) {

        when(user.getAttributeStream("groups")).thenAnswer(call -> Stream.of("northwind:a"));

        run(protocol, "groups", asserting(Arrivals.connection(), "name", "Ada"));

        verify(user).setAttribute("groups", List.of());
    }

    @ParameterizedTest
    @EnumSource
    void anyOtherAttributeOfAConnectionIsReadAsKeycloakDoes(Protocol protocol) {

        var context = asserting(Arrivals.connection(), "name", "Ada");

        protocol.importer.preprocessFederatedIdentity(session, realm, Arrivals.importer("displayName", "name"),
                context);

        assertThat(context.getUserAttribute("displayName")).isEqualTo("Ada");
    }

    @ParameterizedTest
    @EnumSource
    void aProviderOfNoConnectionIsLeftToKeycloak(Protocol protocol) {

        var context = asserting(Arrivals.provider("social", null), "email", UNPROVEN);

        run(protocol, "email", context);

        assertThat(context.getEmail()).isEqualTo(UNPROVEN);
        verifyNoInteractions(user);
    }

    @ParameterizedTest
    @EnumSource
    void anImporterNamingNoAttributeReadsNothing(Protocol protocol) {

        var context = asserting(Arrivals.connection(), "email", PROVEN);

        run(protocol, null, context);

        assertThat(context.getEmail()).isNull();
        verify(user, never()).setEmail(any());
    }

    @ParameterizedTest
    @EnumSource
    void aConnectionWithoutImportersIsSettledByItsProvider(Protocol protocol) {

        var context = Arrivals.through(Arrivals.connection(), UNPROVEN);
        context.setUserAttribute("groups", List.of("other:theirs"));

        arrive(protocol, context);

        assertThat(context.getEmail()).isNull();
        assertThat(context.getUsername()).isEqualTo(UNPROVEN);
        assertThat(context.getModelUsername()).startsWith("northwind.");
        assertThat(context.getAttributes()).doesNotContainKey("groups");
    }

    @ParameterizedTest
    @EnumSource
    void aSocialArrivalIsLeftToKeycloak(Protocol protocol) {

        var context = Arrivals.through(Arrivals.provider("social", null), UNPROVEN);

        arrive(protocol, context);

        assertThat(context.getEmail()).isEqualTo(UNPROVEN);
        assertThat(context.getModelUsername()).isNull();
    }

    @ParameterizedTest
    @EnumSource
    void anImporterOfWhatTheProviderSettlesIsHeldToLeavingTheAccountAlone(Protocol protocol) {

        var email = named("email", Map.of("user.attribute", "email", "syncMode", "FORCE"));
        var groups = named("groups", Map.of("user.attribute", "groups"));
        var current = named("current", Map.of("user.attribute", "email", "syncMode", "IMPORT"));
        var picture = named("picture", Map.of("user.attribute", "picture", "syncMode", "INHERIT"));
        var hardcoded = named("hardcoded", Map.of("attribute", "displayName", "syncMode", "FORCE"));
        when(session.identityProviders().getMappersByAliasStream(Arrivals.ALIAS))
                .thenAnswer(call -> Stream.of(email, groups, current, picture, hardcoded));

        arrive(protocol, Arrivals.through(Arrivals.connection(), UNPROVEN));

        var held = ArgumentCaptor.forClass(IdentityProviderMapperModel.class);
        verify(session.identityProviders(), times(2)).updateMapper(held.capture());
        assertThat(held.getAllValues()).extracting(IdentityProviderMapperModel::getName).containsExactly("email",
                "groups");
        assertThat(held.getAllValues()).extracting(IdentityProviderMapperModel::getSyncMode)
                .containsOnly(IdentityProviderMapperSyncMode.IMPORT);
        assertThat(email.getSyncMode()).isEqualTo(IdentityProviderMapperSyncMode.FORCE);
    }

    @ParameterizedTest
    @EnumSource
    void somebodySignedInCannotAskForAProvider(Protocol protocol) {

        for (var provider : List.of(Arrivals.connection(), Arrivals.provider("social", null))) {
            var context = Arrivals.through(provider, PROVEN);
            context.setAuthenticationSession(Arrivals.askingForALink());

            assertThatThrownBy(() -> arrive(protocol, context)).isInstanceOf(IdentityBrokerException.class);
        }
    }

    @ParameterizedTest
    @EnumSource
    void somebodyAskingForAProviderIsNotSentToIt(Protocol protocol) {

        var refused = Arrivals.refusalPage(session);

        var connection = protocol.provider(session, Arrivals.connection());
        var social = protocol.provider(session, Arrivals.provider("social", null));

        assertThat(connection.performLogin(request(Arrivals.askingForALink()))).isSameAs(refused);
        assertThat(social.performLogin(request(Arrivals.askingForALink()))).isSameAs(refused);
        assertThatThrownBy(() -> connection.performLogin(request(mock(AuthenticationSessionModel.class))))
                .isInstanceOf(IdentityBrokerException.class);
    }

    private AuthenticationRequest request(AuthenticationSessionModel signingIn) {
        return new AuthenticationRequest(session, realm, signingIn, null, null, null, null);
    }

    @ParameterizedTest
    @EnumSource
    void aNewAccountTakesItsAddressAsKeycloakGivesIt(Protocol protocol) {

        var context = arrivingAnew("true");

        protocol.provider(session, context.getIdpConfig()).updateBrokeredEmail(session, realm, user, context);

        verify(user).setEmail(PROVEN);
        verify(session, never()).getProvider(OrganizationProvider.class);
    }

    @ParameterizedTest
    @EnumSource
    void anAccountThatExistsTakesItsAddressFromTheConnection(Protocol protocol) {

        when(user.getEmail()).thenReturn(null, null, null, PROVEN);
        var context = arrivingAnew(null);

        protocol.provider(session, context.getIdpConfig()).updateBrokeredEmail(session, realm, user, context);

        verify(user).setEmail(PROVEN);
        verify(session).getProvider(OrganizationProvider.class);
    }

    @ParameterizedTest
    @EnumSource
    void anAddressThatFollowsItsConnectionJoinsNothing(Protocol protocol) {

        var before = "before@northwind.example";
        when(user.getEmail()).thenReturn(before);
        when(user.credentialManager()).thenReturn(mock(SubjectCredentialManager.class));
        when(session.users().getFederatedIdentitiesStream(realm, user))
                .thenAnswer(call -> Stream.of(new FederatedIdentityModel(Arrivals.ALIAS, "upstream-subject", before)));
        var context = arrivingAnew(null);

        protocol.provider(session, context.getIdpConfig()).updateBrokeredEmail(session, realm, user, context);

        verify(user).setEmail(PROVEN);
        verify(session.getProvider(OrganizationProvider.class), never()).getIdentityProviderLink(any(), any());
    }

    @ParameterizedTest
    @EnumSource
    void anAccountAConnectionMakesIsStampedAndAnotherProvidersIsNot(Protocol protocol) {

        when(session.getProvider(OrganizationProvider.class).getByMember(user)).thenAnswer(call -> Stream.empty());
        var social = Arrivals.provider("social", null);

        protocol.provider(session, social).importNewUser(session, realm, user, Arrivals.through(social, PROVEN));
        verify(user, never()).setSingleAttribute(NewAccount.ATTRIBUTE, "true");
        protocol.provider(session, Arrivals.connection()).importNewUser(session, realm, user,
                Arrivals.through(Arrivals.connection(), PROVEN));

        verify(user).setSingleAttribute(NewAccount.ATTRIBUTE, "true");
    }

    private static BrokeredIdentityContext arrivingAnew(String registered) {

        var signingIn = mock(AuthenticationSessionModel.class);
        when(signingIn.getAuthNote("BROKER_REGISTERED_NEW_USER")).thenReturn(registered);
        var context = Arrivals.through(Arrivals.connection(), PROVEN);
        context.setAuthenticationSession(signingIn);
        return context;
    }

    private static IdentityProviderMapperModel named(String name, Map<String, String> config) {

        var importer = new IdentityProviderMapperModel();
        importer.setName(name);
        importer.setConfig(config);
        return importer;
    }

    private void arrive(Protocol protocol, BrokeredIdentityContext context) {

        protocol.provider(session, context.getIdpConfig()).preprocessFederatedIdentity(session, realm, context);
    }

    private void run(Protocol protocol, String attribute, BrokeredIdentityContext context) {

        protocol.importer.preprocessFederatedIdentity(session, realm, Arrivals.importer(attribute, attribute), context);
        protocol.provider(session, context.getIdpConfig()).updateBrokeredUser(session, realm, user, context);
    }

    /** The same assertion in both protocols' shapes, so either importer finds it. */
    private static BrokeredIdentityContext asserting(IdentityProviderModel provider, String name, String... values) {

        var context = Arrivals.through(provider, null);
        Arrivals.claims(context, new HashMap<>(Map.of(name, List.of(values))));
        var attribute = new AttributeType(name);
        List.of(values).forEach(attribute::addAttributeValue);
        var statement = new AttributeStatementType();
        statement.addAttribute(new AttributeStatementType.ASTChoiceType(attribute));
        var assertion = new AssertionType("id", mock(XMLGregorianCalendar.class));
        assertion.addStatement(statement);
        context.getContextData().put(SAMLEndpoint.SAML_ASSERTION, assertion);
        return context;
    }
}
