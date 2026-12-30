package dev.axonia.broker.adapter.out.keycloak;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.htmlunit.WebClient;
import org.htmlunit.WebRequest;
import org.htmlunit.WebResponse;
import org.htmlunit.WebResponseData;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlForm;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.htmlunit.util.NameValuePair;
import org.htmlunit.util.WebConnectionWrapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

import dev.axonia.SharedKeycloak;
import dev.axonia.broker.adapter.in.web.MultiDomainRoutingIntegrationTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Probe for [[docs/roadmap/0074-the-rename-that-made-a-stranger]]: does one upstream person arriving through two
 * aliases of the same connection stay one person?
 *
 * <p>
 * Roadmap 0035 provisions one Keycloak identity provider per routable domain. Every one of those providers points at
 * the same customer identity provider with the same configuration; only the alias differs. The open question 0074 is
 * written on is whether Keycloak's brokered link is per alias, in which case a company that renames itself splits every
 * member into two people while every internal check still agrees the connection is healthy.
 *
 * <p>
 * Routing is deliberately not exercised here. {@code kc_idp_hint} names the alias directly, so the one variable that
 * moves between drives is which alias the member arrived through - not which domain they typed, not whether the
 * Organization is bound. {@link MultiDomainRoutingIntegrationTest} owns routing and cannot answer this question at all:
 * its upstream is fictional, so its drives stop at the redirect and never produce a subject.
 *
 * <p>
 * The probe providers are cloned from the running {@code customer-acme} broker, then stripped back to the shape
 * {@code KeycloakIdentityBrokerAdapter} actually provisions - {@code trustEmail} on, no {@code syncMode}, no explicit
 * first-broker-login flow, plus the {@code axonia.connection} key and the {@code email-importer} mapper provisioning
 * writes - because the fixture carries settings a customer's provisioned connection does not, and lacks two things the
 * drives below are entirely about. A third provider turns {@code trustEmail} off, to measure that the linking never
 * rested on it. A fourth names a different connection, which is what a second customer's provider looks like from
 * Keycloak's side. A fifth and sixth are the first pair over again in SAML, against a service provider this class
 * creates for itself, because axonia provisions both protocols and a fix that worked for only one would have shipped
 * looking whole. One more declares that it succeeds the connection the fourth names, which is what a customer's
 * replacement identity provider looks like from Keycloak's side.
 *
 * <p>
 * Naming no first-broker-login flow is not tidiness, it is what lets this class measure anything: a provider that names
 * none inherits the realm's, and the realm is bound to {@code axonia first broker login} by the same script production
 * runs, from {@link dev.axonia.SharedKeycloak}'s class initializer. The realms' own fixture providers name
 * {@code first broker login} explicitly and so keep the built-in flow, unaffected.
 *
 * <p>
 * <strong>The answer, measured before the fix, and measured again after it.</strong> The link was per alias: a person
 * arriving on a second alias of the same connection was not recognised at all, only their address saved them, and when
 * a rename had changed the address too Keycloak created a second person in silence. Both cases now resolve to one
 * person, because the flow runs an authenticator that links on the upstream subject scoped to one connection. Taking
 * the realm's binding to that flow away was confirmed to make exactly those drives fail, which is how this class is
 * known to measure the fix rather than to agree with everything.
 *
 * <p>
 * The two controls exist because this probe's first green run was worthless - both drives had failed on the same error
 * page, and two identical error strings compared equal. The two security drives are what stands between this feature
 * and a cross-tenant account takeover, and they guard two different properties rather than one twice: that nothing in
 * the flow keys on an email address, and that the subject it does key on is scoped to one connection. Each is measured
 * by exactly one of them, so neither can be deleted on the strength of the other.
 *
 * <p>
 * <strong>The four succession drives, and what each of them measures.</strong>
 * [[docs/roadmap/0073-the-company-changed-the-person-did-not]] lets a customer declare that one connection succeeds
 * another and that every address moved with it, and for as long as the declared window is open an arrival on the
 * successor is matched to the member holding the rewritten address. That is matching on an address, which the two
 * security drives above exist to say never happens - so these four are about the boundary of that hole rather than
 * about the feature working. {@link #aMemberArrivingThroughTheSuccessorConnectionIsStillOnePerson} is the item itself,
 * and its control is {@link #theSameUpstreamPersonOnAnotherConnectionsAliasIsNotLinked}: the same rename, across the
 * same connection boundary, with no succession declared, coming back as two people. The declaration is the only
 * difference between them, so it is the only thing that can be doing the work.
 * {@link #anArrivalTheRuleDoesNotMatchIsSimplyANewPerson} pins the miss, which is the outcome the item asks for by
 * name. {@link #aLapsedWindowStopsMatchingOnTheAddress} pins that the hole shuts, and
 * {@link #aMemberWhoNeverCameThroughThePredecessorIsNotLinked} pins that it was never wide: a member the predecessor
 * connection never authenticated is out of a succession's reach however open the window and however exactly the address
 * matches.
 *
 * <p>
 * <strong>The two security drives above must stay green, and untouched, whatever the succession does.</strong> They are
 * what says the address hole opens only where a customer declared it. Neither of the aliases they drive carries
 * {@code axonia.succeeds}, so neither falls under any succession, and both are still stopped at the account-linking
 * screen. A change that turns either red has not changed the behaviour of a connection that declared a succession; it
 * has changed the behaviour of every connection that did not.
 *
 * <p>
 * <strong>How the four were falsified - measured against a running Keycloak 26.7.3, 2026-09-11.</strong> Baseline: 15
 * run, 0 failures. Then, one mutation at a time, each reverted and the extension jar rebuilt clean before the next.
 * Deleting {@code !holdsAPredecessorLink(context, existing, config)} from
 * {@code SuccessionLinkAuthenticator.authenticateImpl} left 15 run, 1 failure, and it was
 * {@link #aMemberWhoNeverCameThroughThePredecessorIsNotLinked} alone, reporting a completed sign-in - the account
 * takeover clause 2 exists to stop. That mutation also failed the build before any container started, because the
 * backend pom builds the extension through an {@code exec-maven-plugin} execution bound to
 * {@code process-test-resources} that runs the extension's whole {@code verify}, and deleting clause 2 broke the
 * extension's own unit tests first; reaching this class needed {@code ./mvnw -o surefire:test
 * -Dtest=AliasLinkingProbeTest} to bypass that lifecycle. Clause 2 is guarded at two independent layers. Replacing
 * {@code SuccessionMatch.isOpen}'s {@code now.isBefore(Instant.parse(until.trim()))} with {@code true} - keeping the
 * parse, so an unparseable window still fails closed - left 15 run, 1 failure, and it was
 * {@link #aLapsedWindowStopsMatchingOnTheAddress} alone, the same shape. Not the edit originally proposed for this
 * mutation, "make {@code isOpen} return true for an unparseable or absent window": this drive's window is present and
 * parseable, merely past, so that edit would not have touched it. Dropping {@code SUCCEEDS_DOMAIN_CONFIG_KEY} from the
 * {@code Map.of} in {@link #createSuccessorAlias} left 15 run, 1 failure, and it was
 * {@link #aMemberArrivingThroughTheSuccessorConnectionIsStillOnePerson} alone, failing on its own "the succession made
 * a new person" message - not {@code completeConfig}, which is backend provisioning code and does not write this
 * class's fixture. Each mutation turned exactly one drive red out of fifteen: that is what says these four isolate one
 * property apiece, because a drive that goes red for more than one reason proves nothing about which one it is testing.
 *
 * <p>
 * <strong>Re-measured against Keycloak 26.8.0, 2026-10-06</strong>, after the two drives that arrive on the successor
 * were restated to arrive under its own domain (each drive's javadoc says why). Baseline 15 run, 0 failures; deleting
 * clause 2 left 1 failure, {@link #aMemberWhoNeverCameThroughThePredecessorIsNotLinked} alone; the always-open window
 * left 1 failure, {@link #aLapsedWindowStopsMatchingOnTheAddress} alone. The {@code SUCCEEDS_DOMAIN_CONFIG_KEY}
 * mutation was not re-run; its drive was not restated.
 */
@Tag("integration")
public class AliasLinkingProbeTest {

    private static final String BROKERED_REALM = "axonia-dev";
    private static final String UPSTREAM_REALM = "customer-acme";
    private static final String UPSTREAM_CLIENT = "axonia-broker";
    private static final String UPSTREAM_CLIENT_SECRET = "broker-secret";
    private static final String SPA_CLIENT = "axonia-frontend";
    private static final String APP_REDIRECT = "http://localhost:3000/auth/callback";
    private static final String PASSWORD = "password";

    /** The two aliases one connection would hold after declaring two domains. */
    private static final String ALIAS_A = "probe-alias-a";
    private static final String ALIAS_B = "probe-alias-b";

    /** The same second alias, but making the member verify the address the upstream asserts. */
    private static final String ALIAS_B_UNTRUSTED = "probe-alias-b-untrusted";

    /**
     * An alias belonging to a different connection entirely, pointed at the same upstream realm.
     *
     * <p>
     * A second customer's provisioned provider, as far as Keycloak is concerned: it names its own connection and shares
     * none of its aliases with the three above. Pointing it at the same upstream realm is what lets the security drives
     * below assert an address, and an upstream id, that a member of the first connection already holds - which is
     * exactly what a customer admin can do with an identity provider they control.
     */
    private static final String ALIAS_OTHER_CONNECTION = "probe-alias-other-connection";

    /**
     * The alias of the identity provider a customer moved to, declaring that it succeeds
     * {@link #ALIAS_OTHER_CONNECTION}'s connection.
     *
     * <p>
     * One alias rather than the pair every other connection here holds, because a second would be fixture nothing
     * reads. The three {@code axonia.succeeds*} keys are per provider, so one provider exercises every one of them, and
     * what a second alias of a connection adds - that both of them recognise one member - is what the four sibling
     * drives above already measure and is not what a succession is about.
     */
    private static final String SUCCESSOR_ALIAS = "probe-successor-alias";

    /**
     * The same two aliases of one connection again, speaking SAML instead of OIDC.
     *
     * <p>
     * They belong to a connection of their own rather than joining {@link #CONNECTION}, because the aliases of one
     * axonia connection all point at one customer identity provider over one protocol. A connection holding both an
     * OIDC and a SAML alias is not a shape provisioning can produce, and pretending otherwise here would put a made-up
     * configuration under the one drive that is supposed to speak for production.
     */
    private static final String SAML_ALIAS_A = "probe-saml-alias-a";

    private static final String SAML_ALIAS_B = "probe-saml-alias-b";

    /**
     * A third pair of aliases, in the SAML shape axonia actually provisions rather than the one that makes the
     * mechanism visible: the NameID is the member's email address.
     *
     * <p>
     * The pair above asks its upstream for a persistent NameID, which is what lets it show subject linking working on
     * an opaque identifier - and is a shape no axonia connection has.
     * {@code SsoProviderConfigMapper.EMAIL_NAME_ID_FORMAT} pins {@code nameIDPolicyFormat} to the SAML 1.1 emailAddress
     * URN on every SAML connection axonia writes, so on a production connection the value the link is keyed on is the
     * address. These two aliases carry that URN verbatim, and their upstream entity answers it.
     *
     * <p>
     * They belong to [[docs/roadmap/0078-the-subject-that-was-an-address-all-along]], which exists because the drive
     * above proved the mechanism against a configuration production never produces.
     */
    private static final String SAML_EMAIL_ALIAS_A = "probe-saml-email-alias-a";

    private static final String SAML_EMAIL_ALIAS_B = "probe-saml-email-alias-b";

    /**
     * A fourth pair, differing from the third in one config key, to measure whether the failure the third one drives is
     * escapable at all.
     *
     * <p>
     * Everything a customer sees stays where it is: the same upstream entity shape, the same emailAddress NameID axonia
     * asks for, the same address in the assertion. Only {@code principalType} moves, from {@code SUBJECT} to
     * {@code ATTRIBUTE} against an id the upstream asserts and a rename does not touch - which is what Entra's
     * {@code objectidentifier} claim is. Whether that is the fix is a decision the roadmap item has not taken; whether
     * it is reachable is a fact, and a fact is what this pair is for.
     */
    private static final String SAML_STABLE_ALIAS_A = "probe-saml-stable-alias-a";

    private static final String SAML_STABLE_ALIAS_B = "probe-saml-stable-alias-b";

    /** Every provider this class adds to the shared realm, and therefore every one it has to take away again. */
    private static final List<String> PROBE_ALIASES = List.of(ALIAS_A, ALIAS_B, ALIAS_B_UNTRUSTED,
            ALIAS_OTHER_CONNECTION, SUCCESSOR_ALIAS, SAML_ALIAS_A, SAML_ALIAS_B, SAML_EMAIL_ALIAS_A, SAML_EMAIL_ALIAS_B,
            SAML_STABLE_ALIAS_A, SAML_STABLE_ALIAS_B);

    /**
     * The identity-provider config key naming the connection a provider belongs to.
     *
     * <p>
     * The literal, not {@code SiblingAliases.CONNECTION_CONFIG_KEY}: the authenticator that reads it is built from
     * {@code backend/keycloak/extension}, a separate Maven project compiled against a different JDK release and never
     * on this module's classpath. The constant is pinned to this same string on both sides - {@code SiblingAliasesTest}
     * for the reading half, {@code KeycloakIdentityBrokerAdapter.CONNECTION_KEY} for the writing half - so a drift
     * shows up as a red drive here rather than as a passing test measuring nothing.
     */
    private static final String CONNECTION_CONFIG_KEY = "axonia.connection";

    /** The one connection {@link #ALIAS_A}, {@link #ALIAS_B} and {@link #ALIAS_B_UNTRUSTED} all belong to. */
    private static final String CONNECTION = "probe-connection";

    /** Somebody else's connection, held by {@link #ALIAS_OTHER_CONNECTION} alone. */
    private static final String OTHER_CONNECTION = "probe-other-connection";

    /** The connection {@link #SUCCESSOR_ALIAS} belongs to, and which succeeds {@link #OTHER_CONNECTION}. */
    private static final String SUCCESSOR_CONNECTION = "probe-successor-connection";

    /**
     * The three config keys a customer's declared succession is carried on, verbatim from {@code SuccessionMatch}.
     *
     * <p>
     * Literals rather than the constants, for the reason {@link #CONNECTION_CONFIG_KEY} gives at length: the
     * authenticator that reads them is built from {@code backend/keycloak/extension} and is never on this module's
     * classpath. A drive that read the names out of the code it measures would agree with any rename of them, including
     * one that stopped provisioning writing them at all.
     */
    private static final String SUCCEEDS_CONFIG_KEY = "axonia.succeeds";

    private static final String SUCCEEDS_DOMAIN_CONFIG_KEY = "axonia.succeeds.domain";

    private static final String SUCCEEDS_UNTIL_CONFIG_KEY = "axonia.succeeds.until";

    /**
     * The Organization that routes {@link #SUCCESSOR_DOMAIN} to {@link #SUCCESSOR_ALIAS}, as provisioning would for the
     * successor connection's own Organization. Created by {@link #routeTheSuccessorDomain} and removed again by
     * {@link #leaveTheSharedRealmAsItWasFound}.
     */
    private static final String SUCCESSOR_ORGANIZATION = "probe-successor-organization";

    /**
     * The domain the predecessor connection's members are addressed at, and therefore what an address arriving on
     * {@link #SUCCESSOR_ALIAS} is rewritten to before anybody is looked for.
     *
     * <p>
     * It is the domain {@link #upstreamUser} creates everybody at, which is what makes the rewrite land on a real
     * member rather than on nobody.
     */
    private static final String SUCCEEDED_DOMAIN = "acme.example";

    /** The domain the customer's new identity provider addresses everybody at. */
    private static final String SUCCESSOR_DOMAIN = "newacme.example";

    /**
     * The member the succession is for, and the address their company's move gives them.
     *
     * <p>
     * Composed rather than written out, because the rewrite {@code axonia.succeeds.domain} performs replaces the domain
     * and nothing else. A renamed address whose local part had drifted from the one {@link #upstreamUser} created would
     * rewrite onto nobody, and the drive would then report the safe outcome for the wrong reason - a miss where it
     * meant to measure a match.
     */
    private static final String SUCCESSION_MEMBER = "probe-succession";

    private static final String SUCCESSION_RENAMED = SUCCESSION_MEMBER + "@" + SUCCESSOR_DOMAIN;

    /** A genuine new hire at the new company, composed the same way and for the same reason. */
    private static final String SUCCESSION_NEWCOMER_MEMBER = "probe-succession-newcomer";

    private static final String SUCCESSION_NEWCOMER = SUCCESSION_NEWCOMER_MEMBER + "@" + SUCCESSOR_DOMAIN;

    /** The member whose window has shut, composed the same way and for the same reason. */
    private static final String SUCCESSION_LAPSED_MEMBER = "probe-succession-lapsed";

    private static final String SUCCESSION_LAPSED = SUCCESSION_LAPSED_MEMBER + "@" + SUCCESSOR_DOMAIN;

    /** The member who never came through the predecessor, composed the same way and for the same reason. */
    private static final String SUCCESSION_STRANGER_MEMBER = "probe-succession-stranger";

    private static final String SUCCESSION_STRANGER = SUCCESSION_STRANGER_MEMBER + "@" + SUCCESSOR_DOMAIN;

    /** How far ahead {@link #createSuccessorAlias} opens the window, and what the lapsed drive puts back. */
    private static final Instant SUCCESSION_WINDOW_OPEN = Instant.now().plus(Duration.ofDays(30));

    /** A window that shut yesterday. Past, not absent: absent would fail closed one step earlier and measure less. */
    private static final Instant SUCCESSION_WINDOW_LAPSED = Instant.now().minus(Duration.ofDays(1));

    /** The connection {@link #SAML_ALIAS_A} and {@link #SAML_ALIAS_B} both belong to. */
    private static final String SAML_CONNECTION = "probe-saml-connection";

    /** The connection {@link #SAML_EMAIL_ALIAS_A} and {@link #SAML_EMAIL_ALIAS_B} both belong to. */
    private static final String SAML_EMAIL_CONNECTION = "probe-saml-email-connection";

    /** The connection {@link #SAML_STABLE_ALIAS_A} and {@link #SAML_STABLE_ALIAS_B} both belong to. */
    private static final String SAML_STABLE_CONNECTION = "probe-saml-stable-connection";

    /**
     * The SAML entity the two SAML aliases both present themselves as, and therefore the upstream client they share.
     *
     * <p>
     * One entity for both aliases is not a convenience, it is what makes the drive measurable at all. Keycloak mints a
     * persistent NameID <em>per service provider</em> and stores it as a user attribute keyed by the SP's entity id, so
     * two aliases declaring two entity ids would be handed two different subjects for the same human and no linking
     * could possibly join them. It is also the honest shape: an axonia realm is one SAML service provider however many
     * of a customer's domains route into it.
     */
    private static final String SAML_ENTITY_ID = "urn:axonia:probe:saml-service-provider";

    /**
     * The service provider {@link #SAML_EMAIL_ALIAS_A} and {@link #SAML_EMAIL_ALIAS_B} share, answering with the
     * member's address as the NameID.
     *
     * <p>
     * An entity of its own rather than a second format on the one above, for the reason that one is separate from the
     * committed fixture: Keycloak mints a NameID per service provider and the format is the entity's setting, so one
     * entity cannot answer two formats and reconfiguring it mid-class would move the ground under whichever drive ran
     * second.
     */
    private static final String SAML_EMAIL_ENTITY_ID = "urn:axonia:probe:saml-email-service-provider";

    /** The entity {@link #SAML_STABLE_ALIAS_A} and {@link #SAML_STABLE_ALIAS_B} share, answering the same way. */
    private static final String SAML_STABLE_ENTITY_ID = "urn:axonia:probe:saml-stable-id-service-provider";

    /**
     * The NameID format axonia writes on every SAML connection it provisions, verbatim from
     * {@code SsoProviderConfigMapper}.
     *
     * <p>
     * The literal rather than the constant, for the same reason {@link #CONNECTION_CONFIG_KEY} is a literal: a drive
     * that read the value out of the code it is measuring would agree with any change to it, including the one that
     * silently stopped provisioning this shape. Deliberately the SAML <strong>1.1</strong> URN - Entra accepts four
     * formats and the 2.0 emailAddress URN is not one of them.
     */
    private static final String PROVISIONED_NAME_ID_FORMAT = "urn:oasis:names:tc:SAML:1.1:nameid-format:emailAddress";

    /** What {@link #SAML_ALIAS_A} and {@link #SAML_ALIAS_B} ask for instead, to make the mechanism visible. */
    private static final String PERSISTENT_NAME_ID_FORMAT = "urn:oasis:names:tc:SAML:2.0:nameid-format:persistent";

    /**
     * The attribute every probe entity asserts alongside the address, carrying the upstream account's own id.
     *
     * <p>
     * It stands in for Entra's {@code http://schemas.microsoft.com/identity/claims/objectidentifier}: an immutable
     * identifier the directory asserts as an ordinary attribute rather than as the NameID, and which a rename leaves
     * alone. Asserted by all three entities rather than only the one that reads it, because an attribute no mapper and
     * no {@code principalType} names costs the other drives nothing and one shared entity builder is what stops them
     * from drifting apart.
     */
    private static final String STABLE_ID_ATTRIBUTE = "stableId";

    /** What the customer's directory rewrites the renamed person's sign-in name and address to. */
    private static final String RENAMED = "probe-rename-new@newacme.example";

    /** The same rename again, for the person who then arrives on another connection's alias instead. */
    private static final String CROSS_RENAMED = "probe-cross-new@newacme.example";

    /** And again, for the SAML member whose NameID is the address this rewrites. */
    private static final String SAML_RENAMED = "probe-saml-rename-new@newacme.example";

    /** And once more, for the member whose connection keys on an attribute instead of on that address. */
    private static final String SAML_STABLE_RENAMED = "probe-saml-stable-new@newacme.example";

    /**
     * Where the impersonation drive moves the member's upstream account to.
     *
     * <p>
     * A directory holds one account per address, so the impostor can only assert the member's address once the member's
     * own upstream account no longer carries it. The brokered account in {@code axonia-dev} keeps the original address
     * throughout, which is the one that matters: it is the existing member the impostor is trying to become.
     */
    private static final String VICTIM_MOVED = "probe-victim-moved@acme.example";

    static final GenericContainer<?> KEYCLOAK = SharedKeycloak.container();

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String admin;
    private static String successorOrganizationId;
    private static String upstreamClientId;
    private static String originalRedirectUris;
    private static final List<String> SAML_ENTITY_CLIENT_IDS = new ArrayList<>();

    @BeforeAll
    static void provisionTwoAliasesOfOneConnection() throws Exception {

        admin = adminToken();
        var template = repoint(
                adminGet("/admin/realms/" + BROKERED_REALM + "/identity-provider/instances/" + UPSTREAM_REALM));
        createAlias(ALIAS_A, template, true, CONNECTION);
        createAlias(ALIAS_B, template, true, CONNECTION);
        createAlias(ALIAS_B_UNTRUSTED, template, false, CONNECTION);
        createAlias(ALIAS_OTHER_CONNECTION, template, true, OTHER_CONNECTION);
        createSuccessorAlias(template);
        routeTheSuccessorDomain();
        createSamlEntity(SAML_ENTITY_ID, "persistent", List.of(SAML_ALIAS_A, SAML_ALIAS_B));
        createSamlAlias(SAML_ALIAS_A, SAML_ENTITY_ID, PERSISTENT_NAME_ID_FORMAT, SAML_CONNECTION, null);
        createSamlAlias(SAML_ALIAS_B, SAML_ENTITY_ID, PERSISTENT_NAME_ID_FORMAT, SAML_CONNECTION, null);
        createSamlEntity(SAML_EMAIL_ENTITY_ID, "email", List.of(SAML_EMAIL_ALIAS_A, SAML_EMAIL_ALIAS_B));
        createSamlAlias(SAML_EMAIL_ALIAS_A, SAML_EMAIL_ENTITY_ID, PROVISIONED_NAME_ID_FORMAT, SAML_EMAIL_CONNECTION,
                null);
        createSamlAlias(SAML_EMAIL_ALIAS_B, SAML_EMAIL_ENTITY_ID, PROVISIONED_NAME_ID_FORMAT, SAML_EMAIL_CONNECTION,
                null);
        createSamlEntity(SAML_STABLE_ENTITY_ID, "email", List.of(SAML_STABLE_ALIAS_A, SAML_STABLE_ALIAS_B));
        createSamlAlias(SAML_STABLE_ALIAS_A, SAML_STABLE_ENTITY_ID, PROVISIONED_NAME_ID_FORMAT, SAML_STABLE_CONNECTION,
                STABLE_ID_ATTRIBUTE);
        createSamlAlias(SAML_STABLE_ALIAS_B, SAML_STABLE_ENTITY_ID, PROVISIONED_NAME_ID_FORMAT, SAML_STABLE_CONNECTION,
                STABLE_ID_ATTRIBUTE);
        allowBrokerRedirects();
        allowUsernameChanges(true);
    }

    /**
     * A real rename changes the sign-in name as well as the address, and Keycloak refuses that through the admin API
     * unless the realm permits it. The realm outlives this class, so {@link #leaveTheSharedRealmAsItWasFound} puts it
     * back: see {@code docs/dev} on suite order dependence before leaving realm configuration changed.
     */
    private static void allowUsernameChanges(boolean allowed) throws Exception {

        adminPut("/admin/realms/" + UPSTREAM_REALM,
                "{\"realm\":\"%s\",\"editUsernameAllowed\":%s}".formatted(UPSTREAM_REALM, allowed));
    }

    // -------------------------------------------------------------------------
    // The measurements
    // -------------------------------------------------------------------------

    /**
     * The control. Without it a probe that answered "same person" to everything would read exactly the same as a probe
     * that worked, and every drive below would prove nothing. It matters more since the fix, not less: three of those
     * drives now expect one subject where they used to expect a page, so a drive that could no longer tell two people
     * apart would read as the feature working.
     */
    @Test
    void oneAliasTwiceIsOnePerson() throws Exception {

        var person = upstreamUser("probe-control");

        var first = signIn(ALIAS_A, person.username());
        var second = signIn(ALIAS_A, person.username());

        assertThat(second.subject()).as("the same alias twice did not resolve to the same person")
                .isEqualTo(first.subject());
    }

    /**
     * The negative control. Two genuinely different people must come back as two subjects, or every "same person"
     * verdict above and below is an artifact of a drive that cannot tell anybody apart.
     */
    @Test
    void twoPeopleAreTwoPeople() throws Exception {

        var one = signIn(ALIAS_A, upstreamUser("probe-one").username());
        var other = signIn(ALIAS_A, upstreamUser("probe-other").username());

        assertThat(other.subject()).as("two different people resolved to one subject").isNotEqualTo(one.subject());
    }

    /**
     * The alias on its own: same person, same address, second alias of the same connection.
     *
     * <p>
     * <strong>Measured before the fix: not a link at all.</strong> Keycloak did not recognise the arriving person - the
     * brokered link it held was against the first alias, and this was a different one - so first-broker-login fell
     * through to matching on the address and stopped the member at "Account already exists", a screen the built-in flow
     * then made them clear by proving they owned the account. Nothing about their identity had changed; only which of
     * one connection's aliases they came through.
     *
     * <p>
     * <strong>It now signs straight through, as the person they already were.</strong> The sibling-link authenticator
     * runs as the flow's first alternative and finds this upstream subject already federated on {@link #ALIAS_A},
     * because both aliases carry the same {@code axonia.connection}. There is nothing left to disambiguate, so there is
     * nothing left to interrupt: the drive completes and reports a subject rather than a page.
     *
     * <p>
     * This is the mechanism {@link #aRenamedPersonArrivingOnTheOtherAliasIsStillOnePerson} rides on, and the reason it
     * can hold at all. Matching by address used to be the only thing standing between a second alias and a second
     * person, which is exactly why a rename - where the address changes too - had nothing left to catch it.
     */
    @Test
    void aSecondAliasOfTheSameConnectionRecognisesThePerson() throws Exception {

        var person = upstreamUser("probe-alias");
        var first = signIn(ALIAS_A, person.username());

        var second = signIn(ALIAS_B, person.username());

        assertThat(second.identityProvider()).as("the drive did not go through the second alias").isEqualTo(ALIAS_B);
        assertThat(second.subject()).as("the second alias made a new person - 0074 has regressed")
                .isEqualTo(first.subject());
    }

    /**
     * The same drive again with {@code trustEmail} off, the shape provisioning wrote before Keycloak 26.8.2.
     *
     * <p>
     * <strong>Measured before the 0074 fix: the setting changed nothing.</strong> The member was stopped at the
     * identical screen either way. Trusting the upstream's address governs whether Keycloak makes somebody verify an
     * address, not whether it asks them to confirm joining two accounts, and the built-in first-broker-login flow
     * always asked.
     *
     * <p>
     * <strong>It still changes nothing for a sibling.</strong> This alias signs through exactly as {@link #ALIAS_B}
     * does, for exactly the reason {@link #ALIAS_B} does: it is a sibling of the same connection and the arriving
     * upstream subject is already federated on {@link #ALIAS_A}. Provisioning turns {@code trustEmail} on since 26.8.2
     * for a different reason - a brand-new member joining an Organization with domains must otherwise verify their
     * address by mail first - and if this drive ever diverges from the one above, the linking key has moved onto the
     * address.
     */
    @Test
    void distrustingTheAddressChangesNothingForASibling() throws Exception {

        var person = upstreamUser("probe-untrusted");
        var first = signIn(ALIAS_A, person.username());

        var untrusted = signIn(ALIAS_B_UNTRUSTED, person.username());

        assertThat(untrusted.identityProvider()).as("the drive did not go through the untrusted alias")
                .isEqualTo(ALIAS_B_UNTRUSTED);
        assertThat(untrusted.subject()).as("trustEmail is now deciding the linking - it was never what linked siblings")
                .isEqualTo(first.subject());
    }

    /**
     * The scenario 0074 is written on, reproduced exactly: the company renames itself, so the customer's directory
     * rewrites this person's sign-in name and address, and their new domain routes to the connection's other alias. The
     * upstream identity is untouched throughout - the same directory account, the same upstream id, renamed in place -
     * so the identity provider knows perfectly well it is the same human on both drives.
     *
     * <p>
     * <strong>Measured before the fix: two subjects.</strong> Keycloak created a second person, silently, with no
     * interruption and no error, and axonia keys all eighteen of its subject-bearing tables on the value that just
     * changed. It now resolves to one, because first-broker-login links on the upstream subject scoped to this
     * connection rather than on an address the rename changed. Taking the realm's binding to that flow away makes this
     * drive fail, which is the item's success signal.
     *
     * <p>
     * The address assertion is a measurement now, not a formality. Before the fix the arriving member was a brand new
     * user, so of course their token carried the new address. They are now the pre-existing user, so the token only
     * reads as the new address if Keycloak actually refreshed the stored one on this login rather than leaving the
     * member correctly identified and permanently addressed under the name their company no longer has.
     */
    @Test
    void aRenamedPersonArrivingOnTheOtherAliasIsStillOnePerson() throws Exception {

        var person = upstreamUser("probe-rename");
        var beforeTheRename = signIn(ALIAS_A, person.username());
        assertThat(beforeTheRename.email()).isEqualTo(person.username());

        rename(person, RENAMED);

        var afterTheRename = signIn(ALIAS_B, RENAMED);

        assertThat(afterTheRename.identityProvider()).as("the drive did not go through the second alias")
                .isEqualTo(ALIAS_B);
        assertThat(afterTheRename.subject()).as("the rename made a new person again - 0074 has regressed")
                .isEqualTo(beforeTheRename.subject());
        assertThat(afterTheRename.email()).as("the member is one person but still shows their old address")
                .isEqualTo(RENAMED);
    }

    /**
     * The same drive as {@link #aSecondAliasOfTheSameConnectionRecognisesThePerson}, over SAML: the linking key is the
     * upstream subject in both protocols, not an OIDC claim that happens to be called {@code sub}.
     *
     * <p>
     * That is worth measuring rather than assuming, because the authenticator reads
     * {@code BrokeredIdentityContext.getId()} and nothing about that name says which protocol filled it in. Keycloak
     * fills it from the {@code sub} claim for OIDC and from the assertion's NameID for SAML, and the two are different
     * enough that a fix could easily have worked for one and quietly done nothing for the other - axonia provisions
     * both, so half a fix would have shipped as a whole one.
     *
     * <p>
     * The SAML entity here asks for a <strong>persistent</strong> NameID, which is what makes this drive say something
     * the OIDC ones cannot: the subject is an opaque identifier Keycloak minted for this service provider, so it is
     * visibly not the member's address, and the last assertion below reads it back off both federated links to prove
     * it. Two aliases, one opaque subject, one person.
     *
     * <p>
     * <strong>The design's known limit, recorded here because this is where it becomes visible.</strong> A customer
     * whose identity provider asserts an EMAIL-SHAPED NameID defeats subject linking: their upstream subject is their
     * address, so a rename changes the very value the link is keyed on, and the member arrives as somebody Keycloak has
     * never seen. Roadmap 0074 did not introduce that - such a configuration already breaks linking on a single alias
     * today, because Keycloak's own per-alias link is keyed on the same value.
     *
     * <p>
     * <strong>What this javadoc used to add here was wrong, and the correction is the whole of roadmap 0078.</strong>
     * It said the NameID format is a customer-owned setting on a customer-owned identity provider that axonia neither
     * sets nor can override. Axonia sets it: {@code SsoProviderConfigMapper} writes {@code principalType=SUBJECT} and
     * the SAML 1.1 emailAddress {@code nameIDPolicyFormat} into every SAML connection it provisions. So this is not a
     * configuration some customers happen to have, it is the shape axonia ships, and the drive above measures the one
     * shape production never produces. {@link #aSamlMemberWhoseNameIdIsTheirAddressIsRecognisedOnASiblingAlias} and
     * {@link #aRenamedSamlMemberWhoseNameIdIsTheirAddressBecomesTwoPeople} measure the shape it does.
     *
     * <p>
     * Measured rather than assumed, the same way the drives above are: giving the second SAML alias a connection of its
     * own makes this drive, and only this drive, fail - stopped at the "Account already exists" screen the built-in
     * flow has always shown. That is both the behaviour SAML had before roadmap 0074 and the proof that this drive
     * reads the linking rather than agreeing with everything.
     */
    @Test
    void aSamlMemberArrivingOnASiblingAliasIsStillOnePerson() throws Exception {

        var person = upstreamUser("probe-saml");
        var first = signIn(SAML_ALIAS_A, person.username());

        var second = signIn(SAML_ALIAS_B, person.username());

        assertThat(second.identityProvider()).as("the drive did not go through the second SAML alias")
                .isEqualTo(SAML_ALIAS_B);
        assertThat(second.subject()).as("the second SAML alias made a new person - linking is OIDC-only")
                .isEqualTo(first.subject());

        var upstreamIds = upstreamIdsOf(second.subject());
        assertThat(upstreamIds).as("one person, federated on both aliases of the connection")
                .containsOnlyKeys(SAML_ALIAS_A, SAML_ALIAS_B);
        assertThat(upstreamIds.get(SAML_ALIAS_B)).as("the two aliases hold two different upstream subjects")
                .isEqualTo(upstreamIds.get(SAML_ALIAS_A));
        assertThat(upstreamIds.get(SAML_ALIAS_A)).as(
                "the NameID is the member's address, so this drive cannot tell subject linking from address matching")
                .doesNotContain("@").isNotEqualTo(person.username());
    }

    /**
     * The same drive again on the SAML shape axonia provisions, where the NameID is the member's address: nothing about
     * the member has changed, so the value the link is keyed on is the same on both arrivals and they are one person.
     *
     * <p>
     * It is the control for {@link #aRenamedSamlMemberWhoseNameIdIsTheirAddressBecomesTwoPeople} below, and it is what
     * makes that drive readable. Without it, two people coming back from the rename could mean the email-format pair is
     * simply misconfigured; with it, the pair is known to link correctly right up until the rename, so the rename is
     * the only thing left that can have caused the split.
     *
     * <p>
     * The last assertion is the one that makes this pair worth having at all. The persistent-NameID drive above has to
     * assert that the upstream subject is <em>not</em> an address, because that is the fixture it needs to see the
     * mechanism. This one asserts that it <em>is</em> - and specifically that it is this member's address - because
     * that is what production looks like.
     */
    @Test
    void aSamlMemberWhoseNameIdIsTheirAddressIsRecognisedOnASiblingAlias() throws Exception {

        var person = upstreamUser("probe-saml-email");
        var first = signIn(SAML_EMAIL_ALIAS_A, person.username());

        var second = signIn(SAML_EMAIL_ALIAS_B, person.username());

        assertThat(second.identityProvider()).as("the drive did not go through the second email-NameID alias")
                .isEqualTo(SAML_EMAIL_ALIAS_B);
        assertThat(second.subject()).as("an unchanged address did not link across siblings of one connection")
                .isEqualTo(first.subject());

        var upstreamIds = upstreamIdsOf(second.subject());
        assertThat(upstreamIds).as("one person, federated on both aliases of the connection")
                .containsOnlyKeys(SAML_EMAIL_ALIAS_A, SAML_EMAIL_ALIAS_B);
        assertThat(upstreamIds.get(SAML_EMAIL_ALIAS_A))
                .as("this pair is not measuring the provisioned shape unless the NameID really is the address")
                .isEqualTo(person.username());
    }

    /**
     * <strong>The measurement [[docs/roadmap/0078-the-subject-that-was-an-address-all-along]] is written on.</strong>
     * This is {@link #aRenamedPersonArrivingOnTheOtherAliasIsStillOnePerson} again - the same rename, the same
     * untouched upstream account, the same two aliases of one connection - on a SAML connection shaped the way axonia
     * provisions one. It comes back as two people.
     *
     * <p>
     * Roadmap 0074 keys linking on the upstream subject precisely because a rename changes the address and does not
     * change the subject. On this connection the subject <em>is</em> the address: {@code SsoProviderConfigMapper} pins
     * {@code nameIDPolicyFormat} to the SAML 1.1 emailAddress URN and {@code principalType} to {@code SUBJECT}, so
     * {@code BrokeredIdentityContext.getId()} - the value {@code SiblingLinkAuthenticator} looks the sibling link up by
     * - is the address the rename just rewrote. The lookup misses, first-broker-login falls through to matching on the
     * address, that changed too, and Keycloak creates a second person with no interruption and no error.
     *
     * <p>
     * That is the same silence 0074 was written to end, still open for SAML connections, and axonia is the side that
     * asks for this format rather than the customer.
     *
     * <p>
     * <strong>This drive asserts the defect, so it is expected to fail when the defect is fixed.</strong> That is
     * deliberate and it is how the four drives above were written before 0074 landed: whoever fixes this inverts the
     * assertion and the class then measures the fix rather than agreeing with whatever it finds. Until then, an
     * unexplained green here would mean two people had silently become one, which is a different and larger claim
     * needing {@link #anotherConnectionAssertingAnExistingAddressIsStillStopped} re-read before it is believed.
     */
    @Test
    void aRenamedSamlMemberWhoseNameIdIsTheirAddressBecomesTwoPeople() throws Exception {

        var person = upstreamUser("probe-saml-rename");
        var beforeTheRename = signIn(SAML_EMAIL_ALIAS_A, person.username());

        rename(person, SAML_RENAMED);

        var afterTheRename = signIn(SAML_EMAIL_ALIAS_B, SAML_RENAMED);

        assertThat(afterTheRename.identityProvider()).as("the drive did not go through the second email-NameID alias")
                .isEqualTo(SAML_EMAIL_ALIAS_B);
        assertThat(afterTheRename.email()).as("the second person did not even arrive under the new address")
                .isEqualTo(SAML_RENAMED);
        assertThat(afterTheRename.subject()).as(
                "the renamed SAML member is one person now - invert this drive, 0078 is fixed and this class no longer says so")
                .isNotEqualTo(beforeTheRename.subject());

        var arriving = upstreamIdsOf(afterTheRename.subject());
        assertThat(arriving).as("the second person is federated on the arriving alias alone")
                .containsOnlyKeys(SAML_EMAIL_ALIAS_B);
        assertThat(arriving.get(SAML_EMAIL_ALIAS_B)).as("keyed on the address the rename gave them")
                .isEqualTo(SAML_RENAMED);

        var stranded = upstreamIdsOf(beforeTheRename.subject());
        assertThat(stranded).as("the member they used to be is still there, on the alias they arrived through")
                .containsOnlyKeys(SAML_EMAIL_ALIAS_A);
        assertThat(stranded.get(SAML_EMAIL_ALIAS_A)).as("keyed on the address their company no longer has")
                .isEqualTo(person.username());
    }

    /**
     * <strong>The same rename, on a connection whose principal is an attribute instead of the NameID: one
     * person.</strong>
     *
     * <p>
     * This is not a fix, it is a reachability measurement, and the difference matters.
     * {@link #aRenamedSamlMemberWhoseNameIdIsTheirAddressBecomesTwoPeople} establishes that the shape axonia provisions
     * splits a renamed member in two; on its own that leaves open whether anything else was available. This drive
     * answers that, on the narrowest possible difference: the upstream entity is built identically, it still answers
     * with the emailAddress NameID, the alias still asks for the format {@code SsoProviderConfigMapper} writes, and the
     * address in the assertion still changes at the rename. One config key moves. The member stays one person.
     *
     * <p>
     * So the failure is not inherent to brokering SAML, and it is not inherent to the emailAddress NameID either -
     * which is worth having measured, because the obvious reading of roadmap 0078 is that the NameID format has to
     * change and with it every customer's enterprise application configuration. It does not. What has to change is
     * which value Keycloak treats as the principal, and that is a key on axonia's own side of the connection.
     *
     * <p>
     * <strong>What it costs is measured here too, because it is the reason this is not simply the answer.</strong> The
     * last assertion reads the brokered member's username back and finds the opaque id: Keycloak names a SAML arrival
     * after whatever the principal is, so moving the principal off the address moves the username off it as well. That
     * is the name an administrator meets on the account-linking screen and on Review Profile. Two further things this
     * drive deliberately does not settle: whether a customer's provider asserts a stable id at all, which a generic
     * SAML vendor need not, and what happens to members already federated on an address when a live connection changes
     * shape. Both are open questions on the item.
     */
    @Test
    void aRenamedSamlMemberIsOnePersonWhenThePrincipalIsAnAttribute() throws Exception {

        var person = upstreamUser("probe-saml-stable");
        var beforeTheRename = signIn(SAML_STABLE_ALIAS_A, person.username());

        rename(person, SAML_STABLE_RENAMED);

        var afterTheRename = signIn(SAML_STABLE_ALIAS_B, SAML_STABLE_RENAMED);

        assertThat(afterTheRename.identityProvider()).as("the drive did not go through the second stable-id alias")
                .isEqualTo(SAML_STABLE_ALIAS_B);
        assertThat(afterTheRename.subject()).as("the rename split the member even with the principal off the NameID")
                .isEqualTo(beforeTheRename.subject());
        assertThat(afterTheRename.email()).as("the member is one person but still shows their old address")
                .isEqualTo(SAML_STABLE_RENAMED);

        var upstreamIds = upstreamIdsOf(afterTheRename.subject());
        assertThat(upstreamIds).as("one person, federated on both aliases of the connection")
                .containsOnlyKeys(SAML_STABLE_ALIAS_A, SAML_STABLE_ALIAS_B);
        assertThat(upstreamIds.get(SAML_STABLE_ALIAS_A))
                .as("the link is keyed on the asserted id, which is what makes it survive the rename")
                .isEqualTo(person.id());
        assertThat(upstreamIds.get(SAML_STABLE_ALIAS_B)).as("and on the same value after the rename as before it")
                .isEqualTo(upstreamIds.get(SAML_STABLE_ALIAS_A));

        assertThat(usernameOf(afterTheRename.subject()))
                .as("what this shape costs: the member is named by an opaque id wherever Keycloak shows a username")
                .isEqualTo(person.id());
    }

    /**
     * <strong>[[docs/roadmap/0073-the-company-changed-the-person-did-not]], end to end.</strong> A member whose company
     * replaced its identity provider and rewrote every address at the same time arrives through a wholly new
     * connection, and is still themselves.
     *
     * <p>
     * Nothing the sibling rule keys on can be doing this. The arriving alias belongs to {@link #SUCCESSOR_CONNECTION}
     * and the link the member holds is on {@link #ALIAS_OTHER_CONNECTION}, so the two are not siblings, and
     * {@link #theSameUpstreamPersonOnAnotherConnectionsAliasIsNotLinked} is this same drive with the succession taken
     * away, coming back as two people. The declaration is the one difference between them.
     *
     * <p>
     * The address is the only thing that joins them, and it does not match: the customer's directory rewrote it. It is
     * {@code axonia.succeeds.domain} that puts the two back in the same shape, by saying which domain these addresses
     * moved off - which is why the rewritten address, and not the arriving one, is what a returning member is looked
     * for under.
     *
     * <p>
     * The last assertion is the one worth reading twice. One person federated on both connections is what a succession
     * is: the predecessor's link is joined rather than moved or replaced, so nothing keyed on the subject the
     * predecessor established is stranded by the move.
     */
    @Test
    void aMemberArrivingThroughTheSuccessorConnectionIsStillOnePerson() throws Exception {

        var person = upstreamUser(SUCCESSION_MEMBER);
        var before = signIn(ALIAS_OTHER_CONNECTION, person.username());

        rename(person, SUCCESSION_RENAMED);

        var after = signIn(SUCCESSOR_ALIAS, SUCCESSION_RENAMED);

        assertThat(after.identityProvider()).as("the drive did not go through the successor connection")
                .isEqualTo(SUCCESSOR_ALIAS);
        assertThat(after.subject()).as("the succession made a new person - the whole item has regressed")
                .isEqualTo(before.subject());
        assertThat(after.email()).as("the member is one person but still shows their old company's address")
                .isEqualTo(SUCCESSION_RENAMED);
        assertThat(upstreamIdsOf(after.subject())).as("one person, federated on both connections")
                .containsOnlyKeys(ALIAS_OTHER_CONNECTION, SUCCESSOR_ALIAS);
    }

    /**
     * A genuine new hire at the new company. The rule matched nobody, so they are new - which is the safe outcome and
     * the one the roadmap item asks for by name.
     *
     * <p>
     * It is also what stops the drive above from reading as a succession that links whoever turns up. The newcomer
     * arrives on the same alias, inside the same open window, with an address the same rewrite is applied to; the only
     * thing they lack is somebody at the far end of it.
     */
    @Test
    void anArrivalTheRuleDoesNotMatchIsSimplyANewPerson() throws Exception {

        var newcomer = upstreamUser(SUCCESSION_NEWCOMER_MEMBER);
        rename(newcomer, SUCCESSION_NEWCOMER);

        var arrival = signIn(SUCCESSOR_ALIAS, SUCCESSION_NEWCOMER);

        assertThat(arrival.email()).as("the newcomer did not even arrive under the address the rule was applied to")
                .isEqualTo(SUCCESSION_NEWCOMER);
        assertThat(upstreamIdsOf(arrival.subject())).as("a newcomer was linked to somebody")
                .containsOnlyKeys(SUCCESSOR_ALIAS);
    }

    /** What Keycloak calls this member, which for a SAML arrival is whatever the alias treats as the principal. */
    private static String usernameOf(String subject) throws Exception {

        return JSON.readTree(adminGet("/admin/realms/" + BROKERED_REALM + "/users/" + subject)).get("username")
                .asString();
    }

    /**
     * Which upstream subject Keycloak recorded for this member on each alias that vouched for them.
     *
     * <p>
     * Read from the federated links rather than inferred from the token, because the token only says who the member
     * turned out to be. This says what they were joined <em>on</em>, which is the thing under test.
     */
    private static Map<String, String> upstreamIdsOf(String subject) throws Exception {

        var links = JSON
                .readTree(adminGet("/admin/realms/" + BROKERED_REALM + "/users/" + subject + "/federated-identity"));
        var byAlias = new LinkedHashMap<String, String>();
        for (var link : links) {
            byAlias.put(link.get("identityProvider").asString(), link.get("userId").asString());
        }
        return byAlias;
    }

    // -------------------------------------------------------------------------
    // What keeps automatic linking safe
    // -------------------------------------------------------------------------

    /**
     * <strong>What this drive guards: nothing in the flow keys on an email address.</strong> An arrival asserting an
     * address that already belongs to an existing member is stopped at the account-linking screen, exactly as it was
     * before roadmap 0074, to be resolved by proving ownership rather than by being handed the account.
     *
     * <p>
     * It exists because an address is not a credential. Any customer admin can point their own identity provider at
     * whatever directory they like and have it assert whatever address they like, so a flow that auto-linked on a
     * matching address would hand them the account of anybody whose address they guessed. That is one authenticator
     * away at all times: {@code idp-auto-link} ships with Keycloak and does exactly this, and the sibling-link
     * authenticator is one well-meant patch away from falling back on an address when the subject lookup misses. Either
     * change turns this drive red, which is the whole reason it is here.
     *
     * <p>
     * <strong>What this drive does NOT guard: the connection scoping.</strong> Say so plainly, because the two look
     * alike from a distance and only one of them is measured here. The impostor's upstream subject has never been
     * federated on any alias, so the sibling lookup misses every candidate {@code SiblingAliases.of} could hand it,
     * scoped or unscoped - deleting the connection comparison outright leaves this drive green, which was measured.
     * {@link #theSameUpstreamPersonOnAnotherConnectionsAliasIsNotLinked} is the only drive in this class that fails
     * when the scoping goes, and it is not duplicative of this one: neither drive can be deleted on the strength of the
     * other.
     *
     * <p>
     * The address changes hands upstream rather than being duplicated, because a directory holds one account per
     * address: the member's own upstream account is moved aside first, and the impostor - a wholly separate upstream
     * account, with an upstream id of its own - takes the address the brokered member still carries. So the two differ
     * in every way that should matter and agree in the one way that must not.
     *
     * <p>
     * If this ever goes green by signing through, stop. It is not a passing test; it is the vulnerability.
     */
    @Test
    void anotherConnectionAssertingAnExistingAddressIsStillStopped() throws Exception {

        var member = upstreamUser("probe-victim");
        var stolenAddress = member.username();
        signIn(ALIAS_A, stolenAddress);

        var impostor = upstreamUser("probe-impostor");
        rename(member, VICTIM_MOVED);
        rename(impostor, stolenAddress);

        var stopped = stoppedAt(ALIAS_OTHER_CONNECTION, stolenAddress);

        assertThat(stopped).as("a different connection linked into an existing member's account")
                .contains("Account already exists").contains(stolenAddress);
    }

    /**
     * <strong>What this drive guards: linking is scoped to one connection.</strong> It is the only drive in this class
     * that fails when that scoping goes, and it guards a different property from
     * {@link #anotherConnectionAssertingAnExistingAddressIsStillStopped} above rather than the same one from another
     * angle - that drive proves nothing keys on an address, this one proves the subject key is not enough on its own.
     *
     * <p>
     * This is {@link #aRenamedPersonArrivingOnTheOtherAliasIsStillOnePerson} run across a connection boundary instead
     * of inside one: the same upstream account, renamed in place, arriving on an alias that names a different
     * connection. Everything the sibling-link authenticator keys on is present - the upstream subject is already
     * federated, and it is the very same value - and it must still not link, because the arriving provider is not a
     * sibling of the one holding that link.
     *
     * <p>
     * That matters because a customer admin controls what their own identity provider asserts as an upstream id just as
     * much as what it asserts as an address. Connection scoping is the only thing that stops a forged subject from
     * being as good as a stolen one, and this is the only drive that would notice it going: measured by taking the
     * connection comparison out of {@code SiblingAliases.of} so every alias in the realm became a sibling of every
     * other, at which point this drive failed on one subject where it expects two and the other six stayed green. The
     * impersonation drive above is stopped by a subject nobody has ever seen, and the four same-connection drives never
     * leave one connection to begin with.
     *
     * <p>
     * A second person here is the safe outcome, not a defect. Two subjects for two connections is what axonia's model
     * already says a member of two customers is, and it is what the built-in flow has always done. If this ever comes
     * back as one subject, the linking key has stopped being connection-scoped and
     * {@link #anotherConnectionAssertingAnExistingAddressIsStillStopped} is the next thing to fall.
     */
    @Test
    void theSameUpstreamPersonOnAnotherConnectionsAliasIsNotLinked() throws Exception {

        var person = upstreamUser("probe-cross");
        var onOurConnection = signIn(ALIAS_A, person.username());

        rename(person, CROSS_RENAMED);

        var onAnotherConnection = signIn(ALIAS_OTHER_CONNECTION, CROSS_RENAMED);

        assertThat(onAnotherConnection.identityProvider()).as("the drive did not go through the other connection")
                .isEqualTo(ALIAS_OTHER_CONNECTION);
        assertThat(onAnotherConnection.subject())
                .as("another connection was linked into this member's account on the upstream subject alone")
                .isNotEqualTo(onOurConnection.subject());
    }

    /**
     * <strong>What this drive guards: the window.</strong> Matching on an address is a relaxation, and this is what
     * proves it ends. It is {@link #aMemberArrivingThroughTheSuccessorConnectionIsStillOnePerson} step for step - the
     * same predecessor sign-in, the same rename, the same successor arrival - with {@code axonia.succeeds.until} in the
     * past, and that one difference turns one person into two: once the window shuts, the successor alias behaves
     * exactly as any other connection does, and an address nobody holds yet is a new member.
     *
     * <p>
     * Up to Keycloak 26.7 this drive arrived under the address the member already held and was stopped at the
     * account-linking screen. That arrival no longer reaches the authenticator: since the successor routes
     * {@link #SUCCESSOR_DOMAIN}, Keycloak's organization member validator refuses an address on any other domain at the
     * profile review, before either linking authenticator runs. A succession's members arrive under the new domain in
     * production too, so the drive now does the same.
     *
     * <p>
     * The window is put back in a {@code finally} because the provider outlives the drive and every other succession
     * drive reads it. A lapsed window left behind would not fail anything loudly; it would make the drives above agree
     * with a feature that had stopped working.
     */
    @Test
    void aLapsedWindowStopsMatchingOnTheAddress() throws Exception {

        var person = upstreamUser(SUCCESSION_LAPSED_MEMBER);
        var before = signIn(ALIAS_OTHER_CONNECTION, person.username());
        rename(person, SUCCESSION_LAPSED);
        setSuccessionWindow(SUCCESSION_WINDOW_LAPSED);

        try {
            var after = signIn(SUCCESSOR_ALIAS, SUCCESSION_LAPSED);

            assertThat(after.subject()).as("a closed window still linked on an address").isNotEqualTo(before.subject());
            assertThat(upstreamIdsOf(before.subject())).as("the member behind the closed window gained a link")
                    .containsOnlyKeys(ALIAS_OTHER_CONNECTION);
        } finally {
            setSuccessionWindow(SUCCESSION_WINDOW_OPEN);
        }
    }

    /**
     * <strong>What this drive guards: the predecessor clause.</strong> The one thing standing between a succession and
     * {@code idp-auto-link}. This member arrives inside an open window under an address the successor's rewrite maps
     * exactly onto an account in the realm, and is still not linked to it, because that account never came through the
     * connection the succession names - it came through {@link #ALIAS_A}, which belongs to somebody else's connection
     * entirely.
     *
     * <p>
     * That is the whole attack, stated as plainly as it can be. A customer admin controls what their own identity
     * provider asserts, so they can assert any address they like; declaring a succession is something they can do to
     * their own connection whenever they want. What they cannot do is make somebody hold a federated identity on the
     * predecessor's aliases. The set of accounts a succession can reach is therefore exactly the set the predecessor
     * connection already authenticated, and never one account more.
     *
     * <p>
     * Delete the predecessor-link check in {@code SuccessionLinkAuthenticator} and only this drive should go red. If it
     * ever does, stop: a customer admin can then take over any account whose address they can assert.
     *
     * <p>
     * Refused, the arrival is a new member under the address it asserted, which nobody in the realm holds. Up to
     * Keycloak 26.7 this drive asserted the old address itself and was stopped at the account-linking screen; Keycloak
     * 26.8's organization member validator now refuses that address at the profile review, as
     * {@link #aLapsedWindowStopsMatchingOnTheAddress} records. Asserting the new address is the sharper drive anyway:
     * the rewrite then really does land on the victim, and the predecessor clause is the only thing left that can say
     * no.
     */
    @Test
    void aMemberWhoNeverCameThroughThePredecessorIsNotLinked() throws Exception {

        var person = upstreamUser(SUCCESSION_STRANGER_MEMBER);
        var onOurConnection = signIn(ALIAS_A, person.username());
        rename(person, SUCCESSION_STRANGER);

        var arrival = signIn(SUCCESSOR_ALIAS, SUCCESSION_STRANGER);

        assertThat(arrival.subject()).as("a succession reached an account its predecessor never authenticated")
                .isNotEqualTo(onOurConnection.subject());
        assertThat(upstreamIdsOf(onOurConnection.subject())).as("the untouched member gained a link")
                .containsOnlyKeys(ALIAS_A);
    }

    // -------------------------------------------------------------------------
    // What the member does
    // -------------------------------------------------------------------------

    /** Who Keycloak decided the arriving person is, and which alias vouched for them. */
    private record Arrival(String subject, String email, String identityProvider) {
    }

    /** One drive's outcome: either the member arrived, or Keycloak put a page in the way. Never both. */
    private record Drive(Arrival arrival, String stoppedAt) {
    }

    /** A drive that must complete. */
    private static Arrival signIn(String alias, String username) throws Exception {

        var drive = drive(alias, username);
        assertThat(drive.arrival()).as("%s never reached the callback, it stopped at: %s%nKEYCLOAK: %s", alias,
                drive.stoppedAt(), keycloakErrors()).isNotNull();
        return drive.arrival();
    }

    /** A drive that must not complete, reporting what Keycloak put in the way. */
    private static String stoppedAt(String alias, String username) throws Exception {

        var drive = drive(alias, username);
        assertThat(drive.stoppedAt())
                .as("%s completed the sign-in as %s", alias, drive.arrival() == null ? "?" : drive.arrival().subject())
                .isNotNull();
        return drive.stoppedAt();
    }

    /**
     * Signs one upstream person in through one alias and reports who Keycloak decided they are: the {@code sub} of the
     * issued token, which is the value axonia keys every one of its eighteen subject-bearing tables on.
     *
     * <p>
     * A drive that never reaches the callback reports the page it stopped on rather than a subject, and every caller
     * has to say up front which of the two it expects. That distinction is the whole reason this probe is trustworthy:
     * its first green run was two drives both stopping on the same error page, whose identical text compared equal and
     * read as "still one person". A fresh {@link WebClient} per drive is what makes a second drive a real sign-in: a
     * reused one carries the realm's SSO cookie and would answer from the first drive's session.
     */
    private static Drive drive(String alias, String username) throws Exception {

        try (var web = new WebClient()) {
            web.getOptions().setThrowExceptionOnScriptError(false);
            web.getOptions().setThrowExceptionOnFailingStatusCode(false);
            web.getOptions().setCssEnabled(false);

            var captured = new String[1];
            web.setWebConnection(new WebConnectionWrapper(web) {
                @Override
                public WebResponse getResponse(WebRequest request) throws IOException {
                    var url = request.getUrl();
                    if ("localhost".equals(url.getHost()) && url.getPort() == 3000) {
                        captured[0] = url.getQuery();
                        return new WebResponse(new WebResponseData("captured".getBytes(StandardCharsets.UTF_8), 200,
                                "OK", List.of(new NameValuePair("Content-Type", "text/html"))), request, 0);
                    }
                    return super.getResponse(request);
                }
            });

            var verifier = randomUrlSafe();
            var page = authenticateUpstream(web, alias, username, s256(verifier));
            if (captured[0] == null) {
                page = submitReviewProfileIfPresent(page);
            }
            if (captured[0] == null) {
                return new Drive(null, summarise(page));
            }
            return new Drive(arrivalOf(exchangeCode(param(captured[0], "code"), verifier)), null);
        }
    }

    private static HtmlPage authenticateUpstream(WebClient web, String alias, String username, String challenge)
            throws IOException {

        var authUrl = issuer(BROKERED_REALM) + "/protocol/openid-connect/auth?client_id=" + SPA_CLIENT
                + "&response_type=code&scope=openid&redirect_uri=" + enc(APP_REDIRECT) + "&state=probe&nonce=probe"
                + "&code_challenge=" + challenge + "&code_challenge_method=S256&kc_idp_hint=" + alias;

        HtmlPage page = web.getPage(authUrl);
        HtmlForm form = page.getFirstByXPath("//form[@id='kc-form-login']");
        assertThat(form).as("no upstream sign-in form for %s: %s", alias, summarise(page)).isNotNull();
        ((HtmlInput) form.getInputByName("username")).setValue(username);
        ((HtmlInput) form.getInputByName("password")).setValue(PASSWORD);
        HtmlElement submit = form.getFirstByXPath(".//*[@type='submit']");
        return submit.click();
    }

    private static HtmlPage submitReviewProfileIfPresent(HtmlPage page) throws IOException {

        HtmlForm form = page.getFirstByXPath("//form[@id='kc-update-profile-form']");
        if (form == null) {
            return page;
        }
        setIfPresent(form, "firstName", "Probe");
        setIfPresent(form, "lastName", "Person");
        HtmlElement submit = form.getFirstByXPath(".//*[@type='submit']");
        return submit.click();
    }

    private static void setIfPresent(HtmlForm form, String name, String value) {

        var inputs = form.getInputsByName(name);
        if (!inputs.isEmpty()) {
            inputs.get(0).setValue(value);
        }
    }

    /**
     * The {@code identity_provider} claim is read alongside the subject because it is the only thing that proves the
     * drive went through the alias it was asked for. Without it a {@code kc_idp_hint} Keycloak quietly ignored would
     * produce two identical subjects and read exactly like two aliases resolving to one person.
     */
    private static Arrival arrivalOf(JsonNode tokens) {

        var idToken = tokens.get("id_token").asString();
        var payload = new String(Base64.getUrlDecoder().decode(idToken.split("\\.")[1]), StandardCharsets.UTF_8);
        var claims = JSON.readTree(payload);
        return new Arrival(claims.get("sub").asString(), claims.get("email").asString(),
                claims.get("identity_provider").asString());
    }

    private static JsonNode exchangeCode(String code, String verifier) throws Exception {

        var form = "grant_type=authorization_code&client_id=" + SPA_CLIENT + "&client_secret="
                + SharedKeycloak.WEB_CLIENT_SECRET + "&code=" + code + "&redirect_uri=" + enc(APP_REDIRECT)
                + "&code_verifier=" + verifier;
        var response = HTTP
                .send(HttpRequest.newBuilder(URI.create(issuer(BROKERED_REALM) + "/protocol/openid-connect/token"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("token exchange: %s", response.body()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    // -------------------------------------------------------------------------
    // The customer's directory
    // -------------------------------------------------------------------------

    private record UpstreamPerson(String id, String username) {
    }

    /**
     * One person in the customer's directory. Their upstream id is the value that survives a rename, and therefore the
     * value any correct linking would key on.
     */
    private static UpstreamPerson upstreamUser(String name) throws Exception {

        var address = name + "@acme.example";
        var body = """
                {"username":"%s","email":"%s","emailVerified":true,"enabled":true,
                 "firstName":"Probe","lastName":"Person",
                 "credentials":[{"type":"password","value":"%s","temporary":false}]}
                """.formatted(address, address, PASSWORD);
        adminPost("/admin/realms/" + UPSTREAM_REALM + "/users", body);
        var found = JSON.readTree(adminGet("/admin/realms/" + UPSTREAM_REALM + "/users?username=" + enc(address)));
        return new UpstreamPerson(found.get(0).get("id").asString(), address);
    }

    /** What a company rename does to a directory: the address changes, the person does not. */
    private static void rename(UpstreamPerson person, String address) throws Exception {

        adminPut("/admin/realms/" + UPSTREAM_REALM + "/users/" + person.id(), """
                {"username":"%s","email":"%s","emailVerified":true,"enabled":true}
                """.formatted(address, address));
    }

    // -------------------------------------------------------------------------
    // Two aliases of one connection, shaped the way axonia provisions them
    // -------------------------------------------------------------------------

    private static void createAlias(String alias, String template, boolean trustEmail, String connection)
            throws Exception {

        createAlias(alias, template, trustEmail, connection, Map.of());
    }

    private static void createAlias(String alias, String template, boolean trustEmail, String connection,
            Map<String, String> extraConfig) throws Exception {

        var source = JSON.readTree(template);
        var config = (tools.jackson.databind.node.ObjectNode) source.get("config").deepCopy();
        config.remove("syncMode");
        extraConfig.forEach(config::put);
        // The admin API masks secrets, so a cloned config carries "**********" and the back-channel token call comes
        // back 401 invalid_client_credentials. The real value is the checked-in constant from the committed realm.
        config.put("clientSecret", UPSTREAM_CLIENT_SECRET);
        // What the first-broker-login authenticator reads to decide which aliases are siblings. Provisioning writes it
        // on every provider of a connection; the fixture this is cloned from carries none, so it is written here.
        config.put(CONNECTION_CONFIG_KEY, connection);
        var idp = JSON.createObjectNode();
        idp.put("alias", alias);
        idp.put("providerId", source.get("providerId").asString());
        idp.put("displayName", "Probe " + alias);
        idp.put("enabled", true);
        idp.put("hideOnLogin", true);
        idp.put("trustEmail", trustEmail);
        idp.set("config", config);
        adminPost("/admin/realms/" + BROKERED_REALM + "/identity-provider/instances", idp.toString());
        importEmail(alias);
    }

    /**
     * The one mapper provisioning writes that these drives depend on, verbatim from
     * {@code KeycloakBrokerMappers.intendedMappers} - the same name, the same type, the same {@code INHERIT}.
     *
     * <p>
     * A provider carries no mappers unless they are created as resources of their own, so cloning the fixture's
     * representation brings none, and every drive here used to run against a connection that imported no address at
     * all. That is a shape no axonia connection has, and it is why the rename drive's address assertion could not mean
     * anything until this was added.
     *
     * <p>
     * <strong>Why the sync mode is worth reading carefully.</strong> The address assertion in
     * {@link #aRenamedPersonArrivingOnTheOtherAliasIsStillOnePerson} was a formality before roadmap 0074 - the renamed
     * member was a brand new user, so their token trivially carried the new address - and became a real measurement the
     * moment they started resolving to the pre-existing one. Measured three ways against this container: with no email
     * mapper the renamed member keeps their old company's address permanently; with the mapper under {@code INHERIT} it
     * follows the rename; with the mapper under {@code FORCE} it follows the rename too. So {@code INHERIT} is not the
     * dormant setting it looks like. Provisioning writes no sync mode on the provider itself, an inherited mode
     * therefore resolves to Keycloak's {@code LEGACY} default, and legacy is precisely the pre-sync-mode behaviour of
     * running the mapper on every login. {@code FORCE} would only start to matter if a provider were ever given an
     * explicit {@code IMPORT}, which nothing in provisioning does.
     *
     * <p>
     * Held to {@code INHERIT} here for that reason: the probe measures the connection provisioning actually builds. A
     * copy that quietly upgraded the sync mode would report an address behaviour production does not have.
     */
    private static void importEmail(String alias) throws Exception {

        var mapper = """
                {"name":"email-importer","identityProviderAlias":"%s",
                 "identityProviderMapper":"oidc-user-attribute-idp-mapper",
                 "config":{"syncMode":"INHERIT","user.attribute":"email","claim":"email"}}
                """.formatted(alias);
        adminPost("/admin/realms/" + BROKERED_REALM + "/identity-provider/instances/" + alias + "/mappers", mapper);
    }

    // -------------------------------------------------------------------------
    // The connection a customer moved to
    // -------------------------------------------------------------------------

    /**
     * The successor: an ordinary probe alias of a connection of its own, plus the three keys a customer's declaration
     * is carried on.
     *
     * <p>
     * Written at creation rather than added afterwards so that this provider is, byte for byte, the shape
     * {@code KeycloakIdentityBrokerAdapter.completeConfig} writes for a connection with a succession on it. What it
     * says is what a customer says when they declare one: members arriving here used to arrive through
     * {@link #OTHER_CONNECTION}, their addresses moved off {@link #SUCCEEDED_DOMAIN}, and this holds until
     * {@link #SUCCESSION_WINDOW_OPEN}.
     *
     * <p>
     * The route is written too, by {@link #routeTheSuccessorDomain}, and it is load-bearing rather than decorative.
     */
    private static void createSuccessorAlias(String template) throws Exception {

        createAlias(SUCCESSOR_ALIAS, template, true, SUCCESSOR_CONNECTION,
                Map.of(SUCCEEDS_CONFIG_KEY, OTHER_CONNECTION, SUCCEEDS_DOMAIN_CONFIG_KEY, SUCCEEDED_DOMAIN,
                        SUCCEEDS_UNTIL_CONFIG_KEY, SUCCESSION_WINDOW_OPEN.toString()));
    }

    /**
     * Routes {@link #SUCCESSOR_DOMAIN} to {@link #SUCCESSOR_ALIAS} the way provisioning does since Keycloak 26.8: the
     * provider linked to an Organization as a {@code MANAGED} link with auto-membership, and the Organization's domain
     * naming it in {@code identityProviderAlias} with {@code autoRedirect} on. Linked before bound, because Keycloak
     * refuses to bind a domain to a provider its Organization is not linked to.
     *
     * <p>
     * {@code SuccessionLinkAuthenticator} applies a declared rewrite only to an address on a domain its Organization
     * routes to the arriving alias, and reads that from Keycloak's own Organization model. A fixture without the route
     * - as this one was until 2026-09-11, and again when 26.8 moved the route off the provider's {@code kc.org.domain}
     * - takes the unchanged-address arm and matches nobody. Provisioning routes every provider that can carry a rewrite
     * at all, so routing this one is what keeps "byte for byte" true. It changes no selection the drives depend on:
     * they name their alias with {@code kc_idp_hint}.
     */
    private static void routeTheSuccessorDomain() throws Exception {

        adminPost("/admin/realms/" + BROKERED_REALM + "/organizations", """
                {"name":"%s","alias":"%s","domains":[{"name":"%s"}]}
                """.formatted(SUCCESSOR_ORGANIZATION, SUCCESSOR_ORGANIZATION, SUCCESSOR_DOMAIN));
        var found = JSON.readTree(
                adminGet("/admin/realms/" + BROKERED_REALM + "/organizations?q=alias:" + SUCCESSOR_ORGANIZATION));
        assertThat(found.size()).as("expected exactly one organization aliased %s", SUCCESSOR_ORGANIZATION)
                .isEqualTo(1);
        successorOrganizationId = found.get(0).get("id").asString();
        var organization = "/admin/realms/" + BROKERED_REALM + "/organizations/" + successorOrganizationId;

        adminPost(organization + "/identity-providers", "\"" + SUCCESSOR_ALIAS + "\"");
        adminPut(organization + "/identity-providers/" + SUCCESSOR_ALIAS,
                "{\"autoMembership\":true,\"membershipType\":\"MANAGED\"}");

        var representation = (ObjectNode) JSON.readTree(adminGet(organization));
        representation.set("domains", JSON.createArrayNode().add(JSON.createObjectNode().put("name", SUCCESSOR_DOMAIN)
                .put("verified", false).put("identityProviderAlias", SUCCESSOR_ALIAS).put("autoRedirect", true)));
        adminPut(organization, representation.toString());
    }

    /**
     * Moves the successor's window, which is what lets {@link #aLapsedWindowStopsMatchingOnTheAddress} measure a
     * relaxation ending rather than assert that one exists.
     *
     * <p>
     * The whole representation is read back and written again because the admin API has no partial update for an
     * identity provider. Two things go with it, neither of them optional. The client secret is rewritten because a GET
     * masks it, so a plain round trip would store {@code **********} and every later drive through this alias would
     * fail its back-channel token call. And {@code firstBrokerLoginFlowAlias} is removed because a provider naming no
     * flow inherits the realm's, which is the only reason this class measures anything at all - a round trip that
     * introduced the key would quietly put this alias back on Keycloak's built-in flow.
     */
    private static void setSuccessionWindow(Instant until) throws Exception {

        var path = "/admin/realms/" + BROKERED_REALM + "/identity-provider/instances/" + SUCCESSOR_ALIAS;
        var provider = (ObjectNode) JSON.readTree(adminGet(path));
        provider.remove("firstBrokerLoginFlowAlias");
        var config = (ObjectNode) provider.get("config");
        config.put(SUCCEEDS_UNTIL_CONFIG_KEY, until.toString());
        config.put("clientSecret", UPSTREAM_CLIENT_SECRET);
        adminPut(path, provider.toString());
    }

    // -------------------------------------------------------------------------
    // The same two aliases again, speaking SAML
    // -------------------------------------------------------------------------

    /**
     * The upstream SAML client both SAML aliases federate through: one service provider, one entity id.
     *
     * <p>
     * Created here rather than cloned from the realm's {@code customer-acme-saml} fixture, which is pinned to an
     * email-format NameID and shared with {@code BrokerLoginIntegrationTest}. Reconfiguring it would have moved the
     * NameID format under another class's feet in a realm both of them outlive; a client of this probe's own, deleted
     * with everything else it created, changes nothing anybody else reads.
     *
     * <p>
     * Signing is off in all three directions because these are throwaway realms on one container and the subject of the
     * drive is the broker link, not certificate exchange - the same trade the committed fixture makes, for the same
     * reason. {@code saml_force_name_id_format} makes the persistent format the entity's own answer rather than
     * something the arriving request has to be trusted to have asked for.
     */
    private static void createSamlEntity(String entityId, String nameIdFormat, List<String> aliases) throws Exception {

        var attributes = JSON.createObjectNode();
        attributes.put("saml.assertion.signature", "false");
        attributes.put("saml.server.signature", "false");
        attributes.put("saml.client.signature", "false");
        attributes.put("saml_name_id_format", nameIdFormat);
        attributes.put("saml_force_name_id_format", "true");

        // The one attribute the assertion carries. Its idp-mapper counterpart on each alias is what turns it into the
        // member's address, and without an address the realm's user profile refuses to create the member at all.
        var email = JSON.createObjectNode();
        email.put("name", "email");
        email.put("protocol", "saml");
        email.put("protocolMapper", "saml-user-property-mapper");
        var emailConfig = JSON.createObjectNode();
        emailConfig.put("user.attribute", "email");
        emailConfig.put("attribute.name", "email");
        emailConfig.put("attribute.nameformat", "Basic");
        email.set("config", emailConfig);

        // What a rename does not touch. See STABLE_ID_ATTRIBUTE: the upstream account's own id, asserted as an
        // ordinary attribute the way Entra asserts its object id.
        var stableId = JSON.createObjectNode();
        stableId.put("name", STABLE_ID_ATTRIBUTE);
        stableId.put("protocol", "saml");
        stableId.put("protocolMapper", "saml-user-property-mapper");
        var stableIdConfig = JSON.createObjectNode();
        stableIdConfig.put("user.attribute", "id");
        stableIdConfig.put("attribute.name", STABLE_ID_ATTRIBUTE);
        stableIdConfig.put("attribute.nameformat", "Basic");
        stableId.set("config", stableIdConfig);

        var redirects = JSON.createArrayNode();
        for (var alias : aliases) {
            redirects.add(callbackFor(alias));
        }

        var client = JSON.createObjectNode();
        client.put("clientId", entityId);
        client.put("protocol", "saml");
        client.put("enabled", true);
        client.put("fullScopeAllowed", true);
        client.set("redirectUris", redirects);
        client.set("attributes", attributes);
        client.set("protocolMappers", JSON.createArrayNode().add(email).add(stableId));
        adminPost("/admin/realms/" + UPSTREAM_REALM + "/clients", client.toString());

        var found = JSON.readTree(adminGet("/admin/realms/" + UPSTREAM_REALM + "/clients?clientId=" + enc(entityId)));
        SAML_ENTITY_CLIENT_IDS.add(found.get(0).get("id").asString());
    }

    /**
     * One SAML alias of {@link #SAML_CONNECTION}, shaped the way {@code KeycloakIdentityBrokerAdapter} provisions one:
     * the connection key, no explicit sync mode, and no first-broker-login flow of its own so it inherits the realm's.
     */
    private static void createSamlAlias(String alias, String entityId, String nameIdPolicyFormat, String connection,
            String principalAttribute) throws Exception {

        var config = JSON.createObjectNode();
        config.put("entityId", entityId);
        config.put("idpEntityId", issuer(UPSTREAM_REALM));
        config.put("singleSignOnServiceUrl", issuer(UPSTREAM_REALM) + "/protocol/saml");
        config.put("nameIDPolicyFormat", nameIdPolicyFormat);
        if (principalAttribute == null) {
            config.put("principalType", "SUBJECT");
        } else {
            config.put("principalType", "ATTRIBUTE");
            config.put("principalAttribute", principalAttribute);
        }
        config.put("postBindingResponse", "true");
        config.put("postBindingAuthnRequest", "true");
        config.put("wantAssertionsSigned", "false");
        config.put("validateSignature", "false");
        config.put(CONNECTION_CONFIG_KEY, connection);

        var idp = JSON.createObjectNode();
        idp.put("alias", alias);
        idp.put("providerId", "saml");
        idp.put("displayName", "Probe " + alias);
        idp.put("enabled", true);
        idp.put("hideOnLogin", true);
        idp.put("trustEmail", true);
        idp.set("config", config);
        adminPost("/admin/realms/" + BROKERED_REALM + "/identity-provider/instances", idp.toString());
        importSamlEmail(alias);
    }

    /**
     * The SAML half of {@link #importEmail}, verbatim from {@code KeycloakBrokerMappers.intendedMappers} - same name,
     * same {@code INHERIT}, and the {@code attribute.name} key that is SAML's spelling of a claim.
     */
    private static void importSamlEmail(String alias) throws Exception {

        var mapper = """
                {"name":"email-importer","identityProviderAlias":"%s",
                 "identityProviderMapper":"saml-user-attribute-idp-mapper",
                 "config":{"syncMode":"INHERIT","user.attribute":"email","attribute.name":"email"}}
                """.formatted(alias);
        adminPost("/admin/realms/" + BROKERED_REALM + "/identity-provider/instances/" + alias + "/mappers", mapper);
    }

    /**
     * The upstream client only knows the fixture's callback; a new alias brokers to a new endpoint.
     *
     * <p>
     * It walks the whole of {@link #PROBE_ALIASES}, the SAML pair included, even though those two federate through
     * their own entity and declared their endpoints when it was created. One list of probe aliases feeding both this
     * and the teardown is what stops the two from drifting, and two inert entries on a client that is restored anyway
     * cost nothing next to a provider nobody remembered to delete.
     */
    private static void allowBrokerRedirects() throws Exception {

        var found = JSON
                .readTree(adminGet("/admin/realms/" + UPSTREAM_REALM + "/clients?clientId=" + enc(UPSTREAM_CLIENT)));
        upstreamClientId = found.get(0).get("id").asString();
        var client = (tools.jackson.databind.node.ObjectNode) JSON
                .readTree(adminGet("/admin/realms/" + UPSTREAM_REALM + "/clients/" + upstreamClientId));
        originalRedirectUris = client.get("redirectUris").toString();
        var uris = JSON.createArrayNode();
        client.get("redirectUris").forEach(uris::add);
        for (var alias : PROBE_ALIASES) {
            uris.add(callbackFor(alias));
        }
        client.set("redirectUris", uris);
        adminPut("/admin/realms/" + UPSTREAM_REALM + "/clients/" + upstreamClientId, client.toString());
    }

    private static String callbackFor(String alias) {

        return issuer(BROKERED_REALM) + "/broker/" + alias + "/endpoint";
    }

    /**
     * The realm outlives this class and every other Keycloak test shares it, so every probe provider, the upstream
     * people, and the brokered users they created are removed rather than left for the suite to step around.
     *
     * <p>
     * The address list covers both the name a person was created under and every name a drive renamed them to, because
     * a rename moves the account rather than copying it and a search by the original address finds nothing afterwards.
     * A provider left behind is worse still: it carries a connection key, so it would become a sibling of whatever the
     * next class provisions.
     */
    @AfterAll
    static void leaveTheSharedRealmAsItWasFound() throws Exception {

        allowUsernameChanges(false);
        if (successorOrganizationId != null) {
            adminDelete("/admin/realms/" + BROKERED_REALM + "/organizations/" + successorOrganizationId);
        }
        for (var alias : PROBE_ALIASES) {
            adminDelete("/admin/realms/" + BROKERED_REALM + "/identity-provider/instances/" + alias);
        }
        for (var name : List.of("probe-control@acme.example", "probe-alias@acme.example", "probe-rename@acme.example",
                "probe-one@acme.example", "probe-other@acme.example", "probe-untrusted@acme.example",
                "probe-victim@acme.example", "probe-impostor@acme.example", "probe-cross@acme.example",
                "probe-saml@acme.example", "probe-saml-email@acme.example", "probe-saml-rename@acme.example",
                "probe-saml-stable@acme.example", "probe-succession@acme.example",
                "probe-succession-newcomer@acme.example", "probe-succession-lapsed@acme.example",
                "probe-succession-stranger@acme.example", VICTIM_MOVED, CROSS_RENAMED, RENAMED, SAML_RENAMED,
                SAML_STABLE_RENAMED, SUCCESSION_RENAMED, SUCCESSION_NEWCOMER, SUCCESSION_LAPSED, SUCCESSION_STRANGER)) {
            deleteUsersNamed(UPSTREAM_REALM, name);
            deleteUsersNamed(BROKERED_REALM, name);
        }
        for (var clientId : SAML_ENTITY_CLIENT_IDS) {
            adminDelete("/admin/realms/" + UPSTREAM_REALM + "/clients/" + clientId);
        }
        if (upstreamClientId != null) {
            var client = (tools.jackson.databind.node.ObjectNode) JSON
                    .readTree(adminGet("/admin/realms/" + UPSTREAM_REALM + "/clients/" + upstreamClientId));
            client.set("redirectUris", JSON.readTree(originalRedirectUris));
            adminPut("/admin/realms/" + UPSTREAM_REALM + "/clients/" + upstreamClientId, client.toString());
        }
    }

    /**
     * By address, then by sign-in name, because a brokered member is not always signed in under their address.
     *
     * <p>
     * A SAML arrival is named after its NameID, and a persistent NameID is an opaque identifier - so the account the
     * SAML drive creates in {@code axonia-dev} is called something no list of addresses could ever name, and searching
     * by username alone would leave it in the shared realm holding a federated link to a provider that has just been
     * deleted.
     */
    private static void deleteUsersNamed(String realm, String address) throws Exception {

        deleteUsersMatching(realm, "email=" + enc(address) + "&exact=true");
        deleteUsersMatching(realm, "username=" + enc(address));
    }

    private static void deleteUsersMatching(String realm, String query) throws Exception {

        var found = JSON.readTree(adminGet("/admin/realms/" + realm + "/users?" + query));
        for (var user : found) {
            adminDelete("/admin/realms/" + realm + "/users/" + user.get("id").asString());
        }
    }

    // -------------------------------------------------------------------------
    // Admin API
    // -------------------------------------------------------------------------

    /**
     * The committed realms pin their browser-facing URLs to the compose port; the container answers on a random one.
     */
    private static String repoint(String representation) {

        return representation.replace("localhost:8081", SharedKeycloak.host() + ":" + SharedKeycloak.port());
    }

    private static String adminToken() throws Exception {

        var form = "grant_type=password&client_id=admin-cli&username=admin&password=admin";
        var response = HTTP.send(HttpRequest
                .newBuilder(URI.create(SharedKeycloak.baseUrl() + "/realms/master" + "/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("admin token: %s", response.body()).isEqualTo(200);
        return JSON.readTree(response.body()).get("access_token").asString();
    }

    private static String adminGet(String path) throws Exception {

        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                        .header("Authorization", "Bearer " + admin).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s: %s", path, response.body()).isEqualTo(200);
        return response.body();
    }

    private static void adminPost(String path, String json) throws Exception {

        var response = HTTP.send(HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                .header("Authorization", "Bearer " + admin).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("POST %s: %s", path, response.body()).isIn(201, 204, 409);
    }

    private static void adminPut(String path, String json) throws Exception {

        var response = HTTP.send(HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                .header("Authorization", "Bearer " + admin).header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("PUT %s: %s", path, response.body()).isIn(200, 204);
    }

    private static void adminDelete(String path) throws Exception {

        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create(SharedKeycloak.baseUrl() + path))
                        .header("Authorization", "Bearer " + admin).DELETE().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("DELETE %s: %s", path, response.body()).isIn(200, 204, 404);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static String keycloakErrors() {

        return KEYCLOAK.getLogs().lines().filter(line -> line.contains("ERROR") || line.contains("WARN")).reduce("",
                (all, line) -> all + "\n" + line);
    }

    private static String summarise(HtmlPage page) {

        var body = page.asNormalizedText().replaceAll("\\s+", " ").trim();
        return body.length() > 200 ? body.substring(0, 200) : body;
    }

    private static String param(String query, String key) {

        for (var pair : query.split("&")) {
            var kv = pair.split("=", 2);
            if (kv[0].equals(key)) {
                return kv[1];
            }
        }
        throw new IllegalStateException("no %s in %s".formatted(key, query));
    }

    private static String randomUrlSafe() {

        var bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String s256(String verifier) throws Exception {

        var digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private static String enc(String value) {

        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String issuer(String realm) {

        return SharedKeycloak.issuer(realm);
    }
}
