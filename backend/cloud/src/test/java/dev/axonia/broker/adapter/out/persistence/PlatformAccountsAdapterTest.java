package dev.axonia.broker.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import dev.axonia.JdbcTestSupport;
import dev.axonia.broker.api.PlatformAccount;
import dev.axonia.identity.api.IdentityClaims;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link PlatformAccountsAdapter}'s writes against real Postgres: what a sign-in refreshes and what it keeps, and why a
 * backfill can be repeated. This slice connects as the table owner, so it says nothing about row-level security;
 * {@code PlatformAccountRlsTest} proves the same writes pass V109's policy as {@code axonia_app}.
 */
public class PlatformAccountsAdapterTest extends JdbcTestSupport {

    private static final String SUBJECT = "account-ada";

    private static final Instant FIRST_SIGN_IN = Instant.parse("2026-09-01T08:00:00Z");

    private static final Instant LATER_SIGN_IN = Instant.parse("2026-09-20T17:30:00Z");

    private static final Instant KEYCLOAK_CREATED = Instant.parse("2025-03-14T10:15:00Z");

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    @Test
    void aFirstSignInCreatesTheAccountSeenOnceAtThatInstant() {

        // given
        var sut = adapterAt(FIRST_SIGN_IN);

        // when
        sut.recordSignIn(claims("ada@example.test", "Ada Lovelace"));

        // then
        assertThat(account()).containsEntry("email", "ada@example.test").containsEntry("display_name", "Ada Lovelace")
                .containsEntry("first_seen_at", Timestamp.from(FIRST_SIGN_IN))
                .containsEntry("last_seen_at", Timestamp.from(FIRST_SIGN_IN));
    }

    @Test
    void aLaterSignInRefreshesEmailNameAndLastSeenButKeepsFirstSeen() {

        // given
        adapterAt(FIRST_SIGN_IN).recordSignIn(claims("ada@example.test", "Ada Lovelace"));

        // when
        adapterAt(LATER_SIGN_IN).recordSignIn(claims("ada@analytical.example", "Ada King"));

        // then
        assertThat(account()).containsEntry("email", "ada@analytical.example").containsEntry("display_name", "Ada King")
                .containsEntry("first_seen_at", Timestamp.from(FIRST_SIGN_IN))
                .containsEntry("last_seen_at", Timestamp.from(LATER_SIGN_IN));
    }

    @Test
    void recordingAnAbsentPersonCreatesTheirAccountSeenAtTheGivenInstant() {

        // given
        var sut = adapterAt(LATER_SIGN_IN);

        // when
        var recorded = sut.recordIfAbsent(known("ada@example.test", "Ada Lovelace"));

        // then
        assertThat(recorded).isTrue();
        assertThat(account()).containsEntry("email", "ada@example.test").containsEntry("display_name", "Ada Lovelace")
                .containsEntry("first_seen_at", Timestamp.from(KEYCLOAK_CREATED))
                .containsEntry("last_seen_at", Timestamp.from(KEYCLOAK_CREATED));
    }

    /**
     * A backfill that lands after the person's first sign-in, because it failed on the first deploy or ran on another
     * replica, still dates them from when Keycloak created them, and leaves everything their sign-in wrote.
     */
    @Test
    void aBackfillAfterTheFirstSignInMovesFirstSeenEarlierAndNothingElse() {

        // given an account their own sign-in wrote
        var sut = adapterAt(FIRST_SIGN_IN);
        sut.recordSignIn(claims("ada@example.test", "Ada Lovelace"));

        // when Keycloak's older, staler picture of them arrives
        var recorded = sut.recordIfAbsent(known("stale@example.test", "Stale Name"));

        // then
        assertThat(recorded).isFalse();
        assertThat(account()).containsEntry("email", "ada@example.test").containsEntry("display_name", "Ada Lovelace")
                .containsEntry("first_seen_at", Timestamp.from(KEYCLOAK_CREATED))
                .containsEntry("last_seen_at", Timestamp.from(FIRST_SIGN_IN));
    }

    @Test
    void aBackfillNeverMovesFirstSeenLater() {

        // given
        var sut = adapterAt(FIRST_SIGN_IN);
        sut.recordSignIn(claims("ada@example.test", "Ada Lovelace"));

        // when
        var recorded = sut
                .recordIfAbsent(new PlatformAccount(SUBJECT, "late@example.test", "Late Name", LATER_SIGN_IN));

        // then
        assertThat(recorded).isFalse();
        assertThat(account()).containsEntry("email", "ada@example.test").containsEntry("display_name", "Ada Lovelace")
                .containsEntry("first_seen_at", Timestamp.from(FIRST_SIGN_IN))
                .containsEntry("last_seen_at", Timestamp.from(FIRST_SIGN_IN));
    }

    @Test
    void aSignInAfterABackfillKeepsTheKeycloakCreationTimeAsFirstSeen() {

        // given
        adapterAt(FIRST_SIGN_IN).recordIfAbsent(known("ada@example.test", "Ada Lovelace"));

        // when
        adapterAt(LATER_SIGN_IN).recordSignIn(claims("ada@example.test", "Ada Lovelace"));

        // then
        assertThat(account()).containsEntry("first_seen_at", Timestamp.from(KEYCLOAK_CREATED))
                .containsEntry("last_seen_at", Timestamp.from(LATER_SIGN_IN));
    }

    private PlatformAccountsAdapter adapterAt(Instant now) {

        return new PlatformAccountsAdapter(jdbc, Clock.fixed(now, ZoneOffset.UTC),
                new EnterpriseOnlyMemberships(JdbcClient.create(jdbc)));
    }

    private static IdentityClaims claims(String email, String displayName) {

        return IdentityClaims.builder().userId(SUBJECT).email(email).displayName(displayName).build();
    }

    private static PlatformAccount known(String email, String displayName) {

        return new PlatformAccount(SUBJECT, email, displayName, KEYCLOAK_CREATED);
    }

    private Map<String, Object> account() {

        return jdbc.queryForMap("SELECT email, display_name, first_seen_at, last_seen_at FROM platform_account "
                + "WHERE subject = :subject", Map.of("subject", SUBJECT));
    }
}
