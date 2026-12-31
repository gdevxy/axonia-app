package dev.axonia.departure.adapter.out.privacy;

import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.application.MembershipErased;
import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.MemberDataEraser;
import dev.axonia.shared.api.personaldata.MemberErasure;
import lombok.RequiredArgsConstructor;

/**
 * An erasure leaves the hub's community first, which records a departure, and this takes that away with the rest. No
 * record is left for the identity provider to be told by, so the erasure says it itself.
 */
@Component
@RequiredArgsConstructor
public class DepartureMemberDataEraser implements MemberDataEraser {

    private final NamedParameterJdbcTemplate jdbc;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public ErasureCounts erase(MemberErasure erasure) {

        var person = Map.of("org", erasure.organizationId(), "subject", erasure.userId());
        var departures = jdbc.update(
                "DELETE FROM organization_departure WHERE organization_id = :org AND subject = :subject", person);
        var returns = jdbc.update("DELETE FROM organization_return WHERE organization_id = :org AND subject = :subject",
                person);
        eventPublisher.publishEvent(new MembershipErased(erasure.organizationId(), erasure.userId()));
        return new ErasureCounts(departures + returns, 0, 0, 0);
    }
}
