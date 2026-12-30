package dev.axonia.retired.adapter.out.privacy;

import java.sql.Timestamp;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.PersonDataEraser;
import dev.axonia.shared.api.personaldata.PersonErasure;
import lombok.RequiredArgsConstructor;

/**
 * Deletes what a person held and keeps the money, unnamed.
 *
 * <p>
 * The idempotency key is the subject and the term start run together, so it is rebuilt around the surrogate too. The
 * surrogate is declared to the database first: these tables are readable by their own subject alone, and Postgres
 * refuses an update whose new row nobody may read, so V66 and V72 let this transaction read the row it anonymises.
 */
@Component
@RequiredArgsConstructor
public class RetiredPaymentPersonDataEraser implements PersonDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(PersonErasure erasure) {

        var params = Map.of("subject", erasure.subject(), "surrogate", erasure.surrogateId(), "erasedAt",
                Timestamp.from(erasure.erasedAt()));

        var deleted = jdbc.update("DELETE FROM standing WHERE subject = :subject", params)
                + jdbc.update("DELETE FROM standing_card WHERE subject = :subject", params)
                + jdbc.update("DELETE FROM standing_rate WHERE subject = :subject", params);

        jdbc.queryForObject("SELECT set_config('app.erasure_surrogate', :surrogate, true)", params, String.class);
        var anonymised = jdbc.update("""
                UPDATE standing_charge
                   SET subject = :surrogate,
                       idempotency_key = :surrogate || '-' || term_start,
                       updated_at = :erasedAt
                 WHERE subject = :subject
                """, params) + jdbc.update("""
                UPDATE standing_adjustment
                   SET subject = :surrogate,
                       updated_at = :erasedAt
                 WHERE subject = :subject
                """, params);

        return new ErasureCounts(deleted, 0, anonymised, 0);
    }
}
