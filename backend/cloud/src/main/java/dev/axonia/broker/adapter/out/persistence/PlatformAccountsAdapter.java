package dev.axonia.broker.adapter.out.persistence;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import dev.axonia.broker.api.PlatformAccount;
import dev.axonia.broker.api.PlatformAccounts;
import dev.axonia.identity.api.IdentityClaims;
import dev.axonia.shared.api.tenancy.SubjectScope;
import lombok.RequiredArgsConstructor;

/**
 * {@code platform_account} over JDBC, one statement per person.
 *
 * <p>
 * Each statement runs inside the person's own {@link SubjectScope}, entered here rather than by callers, because V109's
 * write policy admits a row only under a matching {@code app.current_subject} and no caller has one of its own: the
 * sign-in filter runs under the caller's token and the backfill under nothing at all. That is sound only because no
 * transaction is open around these calls, so each statement acquires its connection inside the scope.
 */
@Component
@RequiredArgsConstructor
class PlatformAccountsAdapter implements PlatformAccounts {

    private static final String UPSERT_SIGN_IN = """
            INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at)
            VALUES (:subject, :email, :displayName, :seenAt, :seenAt)
            ON CONFLICT (subject) DO UPDATE SET email = EXCLUDED.email, display_name = EXCLUDED.display_name,
                                                last_seen_at = EXCLUDED.last_seen_at
            """;

    private static final String INSERT_OR_DATE_EARLIER = """
            INSERT INTO platform_account (subject, email, display_name, first_seen_at, last_seen_at)
            VALUES (:subject, :email, :displayName, :seenAt, :seenAt)
            ON CONFLICT (subject) DO UPDATE SET first_seen_at = EXCLUDED.first_seen_at
            WHERE EXCLUDED.first_seen_at < platform_account.first_seen_at
            RETURNING (xmax = 0) AS inserted
            """;

    private static final String ERASE = "DELETE FROM platform_account WHERE subject = :subject";

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;
    private final EnterpriseOnlyMemberships enterpriseOnlyMemberships;

    @Override
    public void recordSignIn(IdentityClaims claims) {

        var params = params(claims.userId(), claims.email(), claims.displayName(), clock.instant());
        SubjectScope.runAs(claims.userId(), () -> jdbc.update(UPSERT_SIGN_IN, params));
    }

    @Override
    public boolean recordIfAbsent(PlatformAccount account) {

        var params = params(account.subject(), account.email(), account.displayName(), account.firstSeenAt());
        var inserted = SubjectScope.runAs(account.subject(),
                () -> jdbc.queryForList(INSERT_OR_DATE_EARLIER, params, Boolean.class));
        return inserted.contains(Boolean.TRUE);
    }

    @Override
    public boolean eraseIfEnterpriseWorkforceOnly(String subject) {

        return enterpriseOnlyMemberships.includes(subject)
                && SubjectScope.runAs(subject, () -> jdbc.update(ERASE, subject(subject))) > 0;
    }

    private static MapSqlParameterSource subject(String subject) {

        return new MapSqlParameterSource("subject", subject);
    }

    private static MapSqlParameterSource params(String subject, String email, String displayName, Instant seenAt) {

        return new MapSqlParameterSource().addValue("subject", subject).addValue("email", email)
                .addValue("displayName", displayName).addValue("seenAt", Timestamp.from(seenAt));
    }
}
