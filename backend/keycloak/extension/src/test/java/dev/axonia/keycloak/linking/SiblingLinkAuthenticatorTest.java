package dev.axonia.keycloak.linking;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.AuthenticationExecutionModel.Requirement;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderQuery;
import org.keycloak.models.IdentityProviderStorageProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SiblingLinkAuthenticatorTest {

    private static final String SUBJECT = "upstream-oid-1";

    private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);
    private final KeycloakSession session = mock(KeycloakSession.class);
    private final UserProvider users = mock(UserProvider.class);
    private final RealmModel realm = mock(RealmModel.class);

    private final SiblingLinkAuthenticator authenticator = new SiblingLinkAuthenticator();

    @BeforeEach
    void wireTheSession() {

        when(context.getSession()).thenReturn(session);
        when(context.getRealm()).thenReturn(realm);
        when(session.users()).thenReturn(users);
    }

    @Test
    void linksToTheUserAlreadyLinkedOnASiblingAlias() {

        var user = mock(UserModel.class);
        realmHolds(Map.of("acme-okta", "acme-okta", "acme-okta--acme-co-uk", "acme-okta"));
        when(users.getUserByFederatedIdentity(eq(realm), any(FederatedIdentityModel.class))).thenReturn(user);

        authenticator.authenticateImpl(context, null, arrivingOn("acme-okta--acme-co-uk"));

        var lookedUp = ArgumentCaptor.forClass(FederatedIdentityModel.class);
        verify(users).getUserByFederatedIdentity(eq(realm), lookedUp.capture());
        assertThat(lookedUp.getValue().getIdentityProvider()).isEqualTo("acme-okta");
        assertThat(lookedUp.getValue().getUserId()).isEqualTo(SUBJECT);
        verify(context).setUser(user);
        verify(context).success();
    }

    @Test
    void fallsThroughWhenNoSiblingHoldsThatSubject() {

        realmHolds(Map.of("acme-okta", "acme-okta", "acme-okta--acme-co-uk", "acme-okta"));
        when(users.getUserByFederatedIdentity(eq(realm), any(FederatedIdentityModel.class))).thenReturn(null);

        authenticator.authenticateImpl(context, null, arrivingOn("acme-okta--acme-co-uk"));

        verify(context).attempted();
        verify(context, never()).setUser(any());
    }

    @Test
    void fallsThroughForAProviderThatNamesNoConnection() {

        realmHolds(Map.of("acme-okta", "acme-okta"));

        authenticator.authenticateImpl(context, null, arrivingOn("google"));

        verify(context).attempted();
        verify(users, never()).getUserByFederatedIdentity(any(), any());
    }

    @Test
    void anArrivalWithNoSubjectIsNotLinkedToAnybody() {

        realmHolds(Map.of("acme-okta", "acme-okta", "acme-okta--acme-co-uk", "acme-okta"));
        var brokerContext = arrivingOn("acme-okta--acme-co-uk");
        when(brokerContext.getId()).thenReturn(null);

        authenticator.authenticateImpl(context, null, brokerContext);

        verify(context).attempted();
        verify(users, never()).getUserByFederatedIdentity(any(), any());
    }

    @Test
    void aBlankSubjectIsNotLinkedToAnybody() {

        realmHolds(Map.of("acme-okta", "acme-okta", "acme-okta--acme-co-uk", "acme-okta"));
        var brokerContext = arrivingOn("acme-okta--acme-co-uk");
        when(brokerContext.getId()).thenReturn(" ");

        authenticator.authenticateImpl(context, null, brokerContext);

        verify(context).attempted();
        verify(users, never()).getUserByFederatedIdentity(any(), any());
    }

    @Test
    void skipsProvidersThatCarryNoConnectionOrNoConfigAtAll() {

        var withConnection = new IdentityProviderModel();
        withConnection.setAlias("acme-okta");
        withConnection.setConfig(new java.util.HashMap<>(Map.of(SiblingAliases.CONNECTION_CONFIG_KEY, "acme-okta")));

        var withNoConnectionKey = new IdentityProviderModel();
        withNoConnectionKey.setAlias("google");

        var withNoConfigAtAll = new IdentityProviderModel();
        withNoConfigAtAll.setAlias("github");
        withNoConfigAtAll.setConfig(null);

        stubProviders(List.of(withConnection, withNoConnectionKey, withNoConfigAtAll));

        authenticator.authenticateImpl(context, null, arrivingOn("acme-okta"));

        verify(context).attempted();
        verify(users, never()).getUserByFederatedIdentity(any(), any());
    }

    @Test
    void theActionCallbackIsNeverASuccess() {

        authenticator.actionImpl(context, null, arrivingOn("acme-okta"));

        verify(context).attempted();
    }

    @Test
    void itNeedsNoLocalUserAndNoConfiguration() {

        assertThat(authenticator.requiresUser()).isFalse();
        assertThat(authenticator.configuredFor(session, realm, null)).isTrue();
        authenticator.setRequiredActions(session, realm, null);
        authenticator.close();
    }

    @Test
    void theFactoryOffersTheAuthenticatorUnderTheIdTheScriptNames() {

        var factory = new SiblingLinkAuthenticatorFactory();

        assertThat(factory.getId()).isEqualTo("axonia-sibling-link");
        assertThat(factory.isConfigurable()).isFalse();
        assertThat(factory.isUserSetupAllowed()).isFalse();
        assertThat(factory.getConfigProperties()).isEmpty();
        assertThat(factory.getReferenceCategory()).isEqualTo("Broker");
        assertThat(factory.getDisplayType()).isNotBlank();
        assertThat(factory.getHelpText()).isNotBlank();
        assertThat(factory.create(session)).isNotNull();
        factory.init(null);
        factory.postInit(null);
        factory.close();
    }

    /**
     * REQUIRED must not be on offer in the admin console. A miss is {@code attempted()}, which a REQUIRED execution
     * turns into a failed subflow rather than a fallthrough, so an operator choosing it would break first-broker-login
     * for every genuinely new member.
     */
    @Test
    void theOnlyRequirementsOfferedAreAlternativeAndDisabled() {

        assertThat(new SiblingLinkAuthenticatorFactory().getRequirementChoices())
                .containsExactly(Requirement.ALTERNATIVE, Requirement.DISABLED);
    }

    /** The realm's providers, as Keycloak reports them: alias plus whatever config each carries. */
    private void realmHolds(Map<String, String> connectionByAlias) {

        var models = connectionByAlias.entrySet().stream().map(entry -> {
            var model = new IdentityProviderModel();
            model.setAlias(entry.getKey());
            model.setConfig(new java.util.HashMap<>(Map.of(SiblingAliases.CONNECTION_CONFIG_KEY, entry.getValue())));
            return model;
        }).toList();
        stubProviders(models);
    }

    /**
     * {@link org.keycloak.models.RealmModel#getIdentityProvidersStream()} and the no-arg
     * {@link IdentityProviderStorageProvider#getAllStream()} are both {@code @Deprecated} on the 26.7.3 SPI jar
     * (confirmed by {@code javap -verbose}), so the authenticator enumerates through the non-deprecated
     * {@code getAllStream(IdentityProviderQuery)} overload instead - stubbed here on a session-scoped
     * {@link IdentityProviderStorageProvider} rather than on {@link RealmModel} directly.
     */
    private void stubProviders(List<IdentityProviderModel> models) {

        var identityProviders = mock(IdentityProviderStorageProvider.class);
        when(identityProviders.getAllStream(any(IdentityProviderQuery.class))).thenReturn(models.stream());
        when(session.identityProviders()).thenReturn(identityProviders);
    }

    private static BrokeredIdentityContext arrivingOn(String alias) {

        var brokerContext = mock(BrokeredIdentityContext.class);
        var idpConfig = new IdentityProviderModel();
        idpConfig.setAlias(alias);
        when(brokerContext.getIdpConfig()).thenReturn(idpConfig);
        when(brokerContext.getId()).thenReturn(SUBJECT);
        return brokerContext;
    }
}
