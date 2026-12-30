package dev.axonia.departure.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.MemberDataEraser;
import dev.axonia.shared.api.personaldata.MemberErasure;
import lombok.RequiredArgsConstructor;

/** An erasure leaves the hub's community first, which records a departure, and this takes that away with the rest. */
@Component
@RequiredArgsConstructor
public class DepartureMemberDataEraser implements MemberDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(MemberErasure erasure) {

        var deleted = jdbc.update(
                "DELETE FROM organization_departure WHERE organization_id = :org AND subject = :subject",
                Map.of("org", erasure.organizationId(), "subject", erasure.userId()));
        return new ErasureCounts(deleted, 0, 0, 0);
    }
}
