package dev.axonia.broker.adapter.out.keycloak;

import java.nio.file.Files;
import java.time.Duration;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.axonia.RepositoryRoot;
import dev.axonia.SharedKeycloak;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * How long a signed-in member stays signed in is realm configuration, and Keycloak's defaults are far shorter than the
 * product wants: 30 minutes idle, 10 hours maximum. Left alone they force a fresh login roughly once a day.
 *
 * <p>
 * The two fields do different jobs. {@code ssoSessionIdleTimeout} slides: every renewal issues a refresh token stamped
 * that far ahead again, so it only ever expires somebody who stayed away. {@code ssoSessionMaxLifespan} is an absolute
 * ceiling from the moment the session began and nothing extends it, so the two must not carry the same number.
 *
 * <p>
 * These are the plain timeouts, deliberately, rather than Keycloak's remember-me pair. Remember-me only ever applies to
 * a session created by the username+password form, which is the one authenticator that reads its checkbox: a member
 * arriving through Google, GitHub or a customer's own identity provider never passes through it and so was left on the
 * stock 30 minutes however the remember-me fields were set. Staying signed in is what the product promises everybody,
 * not a box some members are offered, so it is the plain timeouts that carry it and the checkbox is off.
 *
 * <p>
 * Nothing else in the build reads these fields, and a realm import is skip-if-exists, so losing one of them would go
 * unnoticed until someone reported being logged out again. These tests pin them in both realm files. The half they
 * cannot see - whether a real login actually comes back with a session that long - is {@code SessionLifetimeTest}.
 */
class RealmSessionPolicyTest {

    /**
     * Both realms carry the same policy: the dev realm is only representative if it expires the way production does.
     */
    private static final Duration STAYS_SIGNED_IN = Duration.ofDays(60);

    /**
     * The absolute ceiling, which is deliberately much larger than the idle timeout. Keycloak measures it from the
     * moment the session was created and no amount of activity extends it, so a ceiling equal to the idle timeout would
     * silently undo the sliding window: somebody who opened axonia every single day would still be signed out on day
     * 60.
     */
    private static final Duration REAUTHENTICATE_AFTER = Duration.ofDays(365);

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    static Stream<String> realms() {
        return Stream.of("backend/keycloak/axonia-dev-realm.json", "backend/keycloak/axonia-realm.json");
    }

    @ParameterizedTest
    @MethodSource("realms")
    void slidesSixtyDaysForwardOnEveryVisit(String realm) {

        // given - the idle timeout is what the app's refresh token is stamped with, and every renewal restamps it

        // then
        assertThat(realm(realm).path("ssoSessionIdleTimeout").asLong()).isEqualTo(STAYS_SIGNED_IN.toSeconds());
    }

    @ParameterizedTest
    @MethodSource("realms")
    void putsTheCeilingFarAboveTheIdleTimeoutSoItDoesNotUndoIt(String realm) {

        // given
        var declared = realm(realm);

        // then - a ceiling at the idle timeout is the trap here: it reads like agreement and cancels the sliding
        // window, throwing out a member who has been visiting daily the whole time
        assertThat(declared.path("ssoSessionMaxLifespan").asLong()).isEqualTo(REAUTHENTICATE_AFTER.toSeconds());
        assertThat(declared.path("ssoSessionMaxLifespan").asLong())
                .isGreaterThan(declared.path("ssoSessionIdleTimeout").asLong());
    }

    /**
     * The realm's idle timeout is only half of the session's length: the other half is the edge Worker's session
     * cookie, and a cookie outliving the session strands a member on a refresh that can only fail while a cookie
     * expiring first signs out somebody Keycloak still considers present. The number is written down three times - here
     * in the realm, in {@code edge/wrangler.toml} where the Worker reads it, and in {@code frontend/dev-auth.ts} where
     * the dev server stands in for the Worker - and until now only the first had a guard. A dropped zero in either of
     * the other two signs every member out every six days with all five gates green, because nothing else in the build
     * reads either file. It derives the expected value from the realm rather than restating it, so raising the realm's
     * timeout fails here by name instead of passing against a stale literal.
     */
    @Test
    void pinsTheEdgeSessionCookieAndTheDevServersCopyToTheRealmsIdleTimeout() {

        // given
        var idleTimeout = realm("backend/keycloak/axonia-realm.json").path("ssoSessionIdleTimeout").asLong();

        // then
        assertThat(read("edge/wrangler.toml")).as("edge/wrangler.toml")
                .contains("SESSION_MAX_AGE_SECONDS = \"" + idleTimeout + "\"");
        assertThat(read("frontend/dev-auth.ts")).as("frontend/dev-auth.ts")
                .contains("SESSION_MAX_AGE_SECONDS: \"" + idleTimeout + "\"");
    }

    /**
     * Keycloak's own sign-in cookie is the other half of staying signed in: the extension keeps it across a browser
     * restart only for the realms its option names, and an empty list loads the extension and changes nothing, with
     * every gate green. Left out, a member still signed in to axonia after a restart meets a login form on entering
     * another organization. The realm names are read from the realm files, so a renamed realm fails here by name.
     */
    @Test
    void keepsKeycloaksSignInAcrossABrowserRestartInTheMemberRealms() {

        // given
        var option = "KC_SPI_COOKIE__AXONIA_IDENTITY_COOKIE__REALMS";
        var production = realm("backend/keycloak/axonia-realm.json").path("realm").asString();
        var dev = realm("backend/keycloak/axonia-dev-realm.json").path("realm").asString();

        // then
        assertThat(read("backend/keycloak/Dockerfile")).as("backend/keycloak/Dockerfile")
                .contains("ENV " + option + "=" + production + "\n");
        assertThat(read("backend/compose.yaml")).as("backend/compose.yaml").contains(option + ": " + dev + "\n");
    }

    @ParameterizedTest
    @MethodSource("realms")
    void offersNoRememberMeCheckbox(String realm) {

        // given - Keycloak renders the box from this field alone

        // then - a box that governs only password logins, on a product whose members increasingly arrive through an
        // identity provider, sorts them into two session lengths for a reason none of them chose
        assertThat(realm(realm).path("rememberMe").asBoolean()).isFalse();
    }

    @ParameterizedTest
    @MethodSource("realms")
    void carriesNoRememberMeTimeoutsToBeReadInstead(String realm) {

        // given
        var declared = realm(realm);

        // then - Keycloak reads these only for a session the checkbox created, so with the box off they are dead
        // fields that would read like the ones in force and answer a question about session length wrongly
        assertThat(declared.has("ssoSessionIdleTimeoutRememberMe")).isFalse();
        assertThat(declared.has("ssoSessionMaxLifespanRememberMe")).isFalse();
    }

    @ParameterizedTest
    @MethodSource("realms")
    void rotatesRefreshTokensSoASpentOneCannotBeReplayed(String realm) {

        // given - off is Keycloak's default, and it means a refresh token stays valid after use: a stolen copy keeps
        // working alongside the legitimate one and nothing anywhere notices

        // then
        assertThat(realm(realm).path("revokeRefreshToken").asBoolean()).isTrue();
    }

    @ParameterizedTest
    @MethodSource("realms")
    void permitsOneReuseAsTheMarginForTwoTabsRenewingInTheSameInstant(String realm) {

        // given - the browser elects a single renewer across tabs with a lock, and the shared cookie means the loser
        // reads the rotated token rather than re-spending the old one, so a real race is already rare

        // then - zero would end the session for both tabs when one does happen; one still detects a token replayed a
        // second time, which is what theft looks like
        assertThat(realm(realm).path("refreshTokenMaxReuse").asInt()).isEqualTo(1);
    }

    @ParameterizedTest
    @MethodSource("realms")
    void keepsTheWebClientConfidential(String realm) {

        // given - the edge Worker performs the code exchange, so there is a place to hold a secret that the browser
        // never sees

        // then - this is what makes a refresh token lifted out of a cookie useless on its own: the token endpoint
        // refuses it without client authentication
        assertThat(webClient(realm).path("publicClient").asBoolean()).isFalse();
    }

    @Test
    void commitsNoProductionClientSecret() {

        // given - the production realm's client secret is the one credential that would let somebody else complete a
        // token exchange as axonia

        // then - no value at all, rather than a placeholder. Keycloak generates a random secret for a confidential
        // client that declares none, so the window between first boot and configure-web-client.sh holds something
        // unknown rather than something committed to this repository and readable by anyone.
        assertThat(webClient("backend/keycloak/axonia-realm.json").has("secret")).isFalse();
    }

    @Test
    void keepsTheDevClientSecretCheckedInSoLocalSignInNeedsNoSetup() {

        // given - the dev realm is reachable only from a developer's own machine, and frontend/dev-auth.ts has to
        // authenticate to it with a value it can know without being configured. Pinned to the exact SharedKeycloak
        // constant rather than isNotBlank(): editing the JSON without editing the constant (or the reverse) should
        // fail here by name, not surface later as an opaque 401 from Keycloak in an unrelated password-grant test.

        // then - the same spirit as the checked-in local edge-gate secret: it protects nothing, it keeps the local
        // request path the same shape as production's
        assertThat(webClient("backend/keycloak/axonia-dev-realm.json").path("secret").asString())
                .isEqualTo(SharedKeycloak.WEB_CLIENT_SECRET);
    }

    @ParameterizedTest
    @MethodSource("realms")
    void admitsExactPathsRatherThanEveryUrlOnTheOrigin(String realm) {

        // given - a wildcard over the whole origin was tolerable when any path could complete a login. Exactly one
        // route does now, and every other path is somewhere a stolen authorization code must not be deliverable.
        var permitted = webClient(realm).path("redirectUris").valueStream().map(JsonNode::asString).toList();

        // then - no wildcard anywhere, and the callback is registered
        assertThat(permitted).isNotEmpty().noneMatch(uri -> uri.contains("*"));
        assertThat(permitted).anyMatch(uri -> uri.endsWith("/auth/callback"));
    }

    @ParameterizedTest
    @MethodSource("realms")
    void asksForNoBrowserOriginBecauseTheBrowserNoLongerCallsKeycloak(String realm) {

        // given - webOrigins exists to permit cross-origin XHR from the SPA to Keycloak, and the SPA makes none: it
        // navigates to the edge, and the edge calls Keycloak from a server

        // then
        assertThat(webClient(realm).path("webOrigins").valueStream()).isEmpty();
    }

    private static JsonNode webClient(String realm) {

        return realm(realm).path("clients").valueStream()
                .filter(client -> "axonia-frontend".equals(client.path("clientId").asString())).findFirst()
                .orElseThrow(() -> new AssertionError("no axonia-frontend client in " + realm));
    }

    private static JsonNode realm(String realm) {

        return MAPPER.readTree(read(realm));
    }

    private static String read(String path) {

        try {
            return Files.readString(RepositoryRoot.file(path));
        } catch (Exception e) {
            throw new AssertionError("cannot read " + path, e);
        }
    }
}
