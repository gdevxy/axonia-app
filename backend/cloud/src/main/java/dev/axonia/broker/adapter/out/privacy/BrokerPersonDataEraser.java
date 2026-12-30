package dev.axonia.broker.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.PersonDataEraser;
import dev.axonia.shared.api.personaldata.PersonErasure;
import lombok.RequiredArgsConstructor;

/**
 * Drops a person's {@code platform_account} outright.
 *
 * <p>
 * A {@link PersonDataEraser} beside {@link BrokerMemberDataEraser} rather than a step inside it, because the account is
 * rooted at the person and not at any Organization (V109). A member eraser runs once per hub under an Organization's
 * scope, which names no subject, so V109's policy would match zero rows there silently; and it never runs at all for a
 * person who belongs to no hub, who is exactly the person this table exists to record. {@code PersonPurge} runs this
 * one exactly once, inside {@code SubjectScope.runAs}, which wraps the {@code @Transactional} boundary below.
 */
@Component
@RequiredArgsConstructor
public class BrokerPersonDataEraser implements PersonDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(PersonErasure erasure) {

        var deleted = jdbc.update("DELETE FROM platform_account WHERE subject = :subject",
                Map.of("subject", erasure.subject()));
        return new ErasureCounts(deleted, 0, 0, 0);
    }
}
