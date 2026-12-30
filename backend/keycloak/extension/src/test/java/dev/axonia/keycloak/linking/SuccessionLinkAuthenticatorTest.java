package dev.axonia.keycloak.linking;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.broker.provider.BrokeredIdentityContext;
import org.keycloak.models.AuthenticationExecutionModel.Requirement;
import org.keycloak.models.FederatedIdentityModel;
import org.keycloak.models.IdentityProviderModel;
import org.keycloak.models.IdentityProviderQuery;
import org.keycloak.models.IdentityProviderStorageProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.ModelValidationException;
import org.keycloak.models.OrganizationDomainModel;
import org.keycloak.models.OrganizationModel;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.UserProvider;
import org.keycloak.organization.OrganizationProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SuccessionLinkAuthenticatorTest {

    @Test
    void anArrivalWithNoAddressIsAMiss() {

        var fixture = Fixture.arriving(null).withOpenSuccession();

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.context(), never()).setUser(any());
    }

    @Test
    void anArrivalUnderNoSuccessionIsAMiss() {

        var fixture = Fixture.arriving("ada@new.ch");

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.users(), never()).getUserByEmail(any(), any());
    }

    @Test
    void aLapsedWindowIsAMiss() {

        var fixture = Fixture.arriving("ada@new.ch").withLapsedSuccession().withUserAt("ada@old.ch")
                .holdingPredecessorLink();

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.users(), never()).getUserByEmail(any(), any());
    }

    @Test
    void anAddressMatchingNobodyIsAMiss() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession().withNoUserAt("ada@old.ch");

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.context(), never()).setUser(any());
    }

    @Test
    void aUserWithNoPredecessorLinkIsAMiss() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession().withUserAt("ada@old.ch")
                .holdingNoPredecessorLink();

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.context(), never()).setUser(any());
    }

    /**
     * The clause the whole feature rests on, stated as a drive: the search covers the predecessor connection's aliases
     * and nothing else, so a member another customer's connection authenticated is never even asked about.
     */
    @Test
    void aUserLinkedOnlyOnAnotherCustomersConnectionIsAMiss() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession().withUserAt("ada@old.ch")
                .holdingAStrangersLink();

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.context(), never()).setUser(any());
        verify(fixture.users(), never()).getFederatedIdentity(fixture.realm(), fixture.user(), Fixture.STRANGER_ALIAS);
    }

    @Test
    void aUserAlreadyLinkedOnTheArrivingAliasIsAMiss() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession().withUserAt("ada@old.ch")
                .holdingPredecessorLink().alreadyLinkedOnTheArrivingAlias();

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.context(), never()).setUser(any());
    }

    /**
     * A realm that allows duplicate addresses has no one user at an address, so there is nothing here to match on.
     * Keycloak answers that lookup with a {@code ModelDuplicateException} rather than a user, which would turn a miss
     * into a failed sign-in, so the address is never asked for at all.
     */
    @Test
    void aRealmAllowingDuplicateAddressesIsAMiss() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession().allowingDuplicateAddresses();

        fixture.authenticate();

        verify(fixture.context()).attempted();
        verify(fixture.users(), never()).getUserByEmail(any(), any());
    }

    @Test
    void aMatchedMemberIsSignedInAsThemselves() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession().withUserAt("ada@old.ch")
                .holdingPredecessorLink();

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "ada@old.ch");
        verify(fixture.context()).setUser(fixture.user());
        verify(fixture.context()).success();
    }

    /**
     * With no domain rewrite declared, the arriving address is looked up as it arrived. Nothing here parses it, so an
     * upstream asserting something that is not an address at all is a lookup that finds nobody, not a crash.
     */
    @Test
    void aSuccessionThatRewroteNoDomainLooksUpTheArrivingAddressVerbatim() {

        var fixture = Fixture.arriving("ada").withOpenSuccessionKeepingAddresses().withNoUserAt("ada");

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "ada");
        verify(fixture.context()).attempted();
    }

    /**
     * The rewrite belongs to the alias's own domain. Keycloak selects a provider by the address a member types, so an
     * upstream can then assert one on another of the connection's domains: that address is looked up as it arrived
     * rather than rewritten by a rule the customer declared about a different domain.
     */
    @Test
    void anAddressOnAnotherDomainIsLookedUpVerbatim() {

        var fixture = Fixture.arriving("bob@b.ch").withOpenSuccession().withNoUserAt("bob@b.ch");

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "bob@b.ch");
        verify(fixture.context()).attempted();
    }

    /**
     * Which domain an alias routes is the Organization's to say. A domain its Organization routes to a different alias
     * is not this alias's, however the address arrived here.
     */
    @Test
    void anAddressOnADomainRoutedElsewhereIsLookedUpVerbatim() {

        var fixture = Fixture.arriving("bob@b.ch").withOpenSuccession().routing("b.ch", Fixture.STRANGER_ALIAS)
                .withNoUserAt("bob@b.ch");

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "bob@b.ch");
        verify(fixture.context()).attempted();
    }

    /** Bound to this alias without the redirect, a domain sends nobody here, so it is not this alias's to rewrite. */
    @Test
    void anAddressOnADomainBoundHereWithoutTheRedirectIsLookedUpVerbatim() {

        var fixture = Fixture.arriving("bob@b.ch").withOpenSuccession().routing("b.ch", Fixture.ARRIVING_ALIAS, false)
                .withNoUserAt("bob@b.ch");

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "bob@b.ch");
        verify(fixture.context()).attempted();
    }

    /** Keycloak's domain lookup ignores case, so a domain held as it was typed still routes a lowercased address. */
    @Test
    void aDomainHeldInAnotherCaseStillRoutesHere() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession()
                .routing("new.ch", "New.CH", Fixture.ARRIVING_ALIAS, true).withUserAt("ada@old.ch");

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "ada@old.ch");
    }

    /**
     * An upstream controls the address it asserts, so it can assert one Keycloak refuses to look a domain up for. That
     * address is not rewritten, and the flow goes on rather than failing on an exception.
     */
    @Test
    void aDomainKeycloakRefusesToLookUpIsNotRewritten() {

        var fixture = Fixture.arriving("bob@-x.ch").withOpenSuccession().refusingToLookUp("-x.ch")
                .withNoUserAt("bob@-x.ch");

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "bob@-x.ch");
        verify(fixture.context()).attempted();
    }

    /** A realm with organizations switched off routes no domain at all, so no rewrite applies to anybody. */
    @Test
    void aRealmWithoutOrganizationsRewritesNothing() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession().withoutOrganizations()
                .withNoUserAt("ada@new.ch");

        fixture.authenticate();

        verify(fixture.users()).getUserByEmail(fixture.realm(), "ada@new.ch");
        verify(fixture.context()).attempted();
    }

    @Test
    void theActionCallbackIsNeverASuccess() {

        var fixture = Fixture.arriving("ada@new.ch").withOpenSuccession();

        fixture.action();

        verify(fixture.context()).attempted();
    }

    @Test
    void itNeedsNoLocalUserAndNoConfiguration() {

        var session = mock(KeycloakSession.class);
        var realm = mock(RealmModel.class);
        var authenticator = new SuccessionLinkAuthenticator();

        assertThat(authenticator.requiresUser()).isFalse();
        assertThat(authenticator.configuredFor(session, realm, null)).isTrue();
        authenticator.setRequiredActions(session, realm, null);
        authenticator.close();
    }

    @Test
    void theFactoryOffersTheAuthenticatorUnderTheIdTheScriptNames() {

        var factory = new SuccessionLinkAuthenticatorFactory();

        assertThat(factory.getId()).isEqualTo("axonia-succession-link");
        assertThat(factory.isConfigurable()).isFalse();
        assertThat(factory.isUserSetupAllowed()).isFalse();
        assertThat(factory.getConfigProperties()).isEmpty();
        assertThat(factory.getReferenceCategory()).isEqualTo("Broker");
        assertThat(factory.getDisplayType()).isNotBlank();
        assertThat(factory.getHelpText()).isNotBlank();
        assertThat(factory.create(mock(KeycloakSession.class))).isNotNull();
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

        assertThat(new SuccessionLinkAuthenticatorFactory().getRequirementChoices())
                .containsExactly(Requirement.ALTERNATIVE, Requirement.DISABLED);
    }

    /**
     * One arrival at one realm, built up a clause at a time. The realm always holds the same four providers: the
     * arriving one, the two aliases of the connection it succeeds, and one belonging to somebody else entirely.
     */
    private static final class Fixture {

        private static final String ARRIVING_ALIAS = "acme-entra";
        private static final String ARRIVING_DOMAIN = "new.ch";
        private static final String PREDECESSOR_CONNECTION = "acme-okta";
        private static final String PREDECESSOR_SIBLING_ALIAS = "acme-okta--acme-co-uk";
        private static final String STRANGER_ALIAS = "other-corp-okta";
        private static final String SUBJECT = "upstream-oid-1";

        private final AuthenticationFlowContext context = mock(AuthenticationFlowContext.class);
        private final KeycloakSession session = mock(KeycloakSession.class);
        private final IdentityProviderStorageProvider identityProviders = mock(IdentityProviderStorageProvider.class);
        private final UserProvider users = mock(UserProvider.class);
        private final RealmModel realm = mock(RealmModel.class);
        private final UserModel user = mock(UserModel.class);
        private final BrokeredIdentityContext brokerContext = mock(BrokeredIdentityContext.class);
        private final OrganizationProvider organizations = mock(OrganizationProvider.class);
        private final Map<String, String> arrivingConfig = new HashMap<>(
                Map.of(SiblingAliases.CONNECTION_CONFIG_KEY, ARRIVING_ALIAS));

        private final SuccessionLinkAuthenticator authenticator = new SuccessionLinkAuthenticator();

        private Fixture(String arrivingAddress) {

            when(context.getSession()).thenReturn(session);
            when(context.getRealm()).thenReturn(realm);
            when(session.users()).thenReturn(users);
            when(session.identityProviders()).thenReturn(identityProviders);
            when(identityProviders.getAllStream(any(IdentityProviderQuery.class)))
                    .thenAnswer(invocation -> realmProviders());

            var idpConfig = new IdentityProviderModel();
            idpConfig.setAlias(ARRIVING_ALIAS);
            idpConfig.setConfig(arrivingConfig);
            when(brokerContext.getIdpConfig()).thenReturn(idpConfig);
            when(brokerContext.getEmail()).thenReturn(arrivingAddress);
            when(session.getProvider(OrganizationProvider.class)).thenReturn(organizations);
            routing(ARRIVING_DOMAIN, ARRIVING_ALIAS);
        }

        /**
         * The Organization owning {@code domain} routes it to {@code alias}, beside a second domain routed to the same
         * alias, so a lookup has to pick the right domain rather than the first one the Organization holds.
         */
        private Fixture routing(String domain, String alias) {

            return routing(domain, alias, true);
        }

        private Fixture routing(String domain, String alias, boolean autoRedirect) {

            return routing(domain, domain, alias, autoRedirect);
        }

        /** As {@link #routing(String, String)}, with the Organization holding the domain under {@code heldName}. */
        private Fixture routing(String domain, String heldName, String alias, boolean autoRedirect) {

            var organization = mock(OrganizationModel.class);
            when(organization.getDomains()).thenAnswer(
                    invocation -> Stream.of(new OrganizationDomainModel("elsewhere." + domain, true, alias, true),
                            new OrganizationDomainModel(heldName, true, alias, autoRedirect)));
            when(organizations.getByDomainName(domain)).thenReturn(organization);
            return this;
        }

        /** What {@code JpaOrganizationProvider.getByDomainName} does with a domain {@code validateDomain} refuses. */
        private Fixture refusingToLookUp(String domain) {

            when(organizations.getByDomainName(domain))
                    .thenThrow(new ModelValidationException("Invalid domain: " + domain));
            return this;
        }

        private Fixture withoutOrganizations() {

            when(session.getProvider(OrganizationProvider.class)).thenReturn(null);
            return this;
        }

        private static Fixture arriving(String arrivingAddress) {

            return new Fixture(arrivingAddress);
        }

        /** The customer declared that acme-entra succeeds acme-okta and that old.ch addresses became new.ch ones. */
        private Fixture withOpenSuccession() {

            return declareSuccession("old.ch", Instant.now().plus(Duration.ofDays(30)));
        }

        private Fixture withOpenSuccessionKeepingAddresses() {

            return declareSuccession(null, Instant.now().plus(Duration.ofDays(30)));
        }

        private Fixture withLapsedSuccession() {

            return declareSuccession("old.ch", Instant.now().minus(Duration.ofDays(1)));
        }

        private Fixture declareSuccession(String movedFrom, Instant until) {

            arrivingConfig.put(SuccessionMatch.SUCCEEDS_KEY, PREDECESSOR_CONNECTION);
            arrivingConfig.put(SuccessionMatch.SUCCEEDS_UNTIL_KEY, until.toString());
            if (movedFrom != null) {
                arrivingConfig.put(SuccessionMatch.SUCCEEDS_DOMAIN_KEY, movedFrom);
            }
            return this;
        }

        private Fixture withUserAt(String address) {

            when(users.getUserByEmail(realm, address)).thenReturn(user);
            return this;
        }

        private Fixture withNoUserAt(String address) {

            when(users.getUserByEmail(realm, address)).thenReturn(null);
            return this;
        }

        private Fixture holdingNoPredecessorLink() {

            when(users.getFederatedIdentity(eq(realm), eq(user), anyString())).thenReturn(null);
            return this;
        }

        private Fixture holdingPredecessorLink() {

            return linkedOn(PREDECESSOR_SIBLING_ALIAS);
        }

        private Fixture holdingAStrangersLink() {

            return linkedOn(STRANGER_ALIAS);
        }

        private Fixture alreadyLinkedOnTheArrivingAlias() {

            return linkedOn(ARRIVING_ALIAS);
        }

        private Fixture linkedOn(String alias) {

            when(users.getFederatedIdentity(realm, user, alias))
                    .thenReturn(new FederatedIdentityModel(alias, SUBJECT, "ada"));
            return this;
        }

        private Fixture allowingDuplicateAddresses() {

            when(realm.isDuplicateEmailsAllowed()).thenReturn(true);
            return this;
        }

        private void authenticate() {

            authenticator.authenticateImpl(context, null, brokerContext);
        }

        private void action() {

            authenticator.actionImpl(context, null, brokerContext);
        }

        private AuthenticationFlowContext context() {

            return context;
        }

        private UserProvider users() {

            return users;
        }

        private RealmModel realm() {

            return realm;
        }

        private UserModel user() {

            return user;
        }

        /** The realm's providers, as Keycloak reports them: alias plus the connection each names. */
        private Stream<IdentityProviderModel> realmProviders() {

            var byAlias = new LinkedHashMap<String, String>();
            byAlias.put(ARRIVING_ALIAS, ARRIVING_ALIAS);
            byAlias.put(PREDECESSOR_CONNECTION, PREDECESSOR_CONNECTION);
            byAlias.put(PREDECESSOR_SIBLING_ALIAS, PREDECESSOR_CONNECTION);
            byAlias.put(STRANGER_ALIAS, STRANGER_ALIAS);
            return byAlias.entrySet().stream().map(entry -> {
                var model = new IdentityProviderModel();
                model.setAlias(entry.getKey());
                model.setConfig(new HashMap<>(Map.of(SiblingAliases.CONNECTION_CONFIG_KEY, entry.getValue())));
                return model;
            });
        }
    }
}
