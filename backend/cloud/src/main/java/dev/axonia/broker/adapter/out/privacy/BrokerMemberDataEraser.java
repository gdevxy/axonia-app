package dev.axonia.broker.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.MemberDataEraser;
import dev.axonia.shared.api.personaldata.MemberErasure;
import lombok.RequiredArgsConstructor;

/**
 * The succession links that joined this member's account to an earlier arrival go with them; the succession itself is
 * the customer's declaration and stays. {@code sso_succession_link} carries no foreign key to or from any identity
 * table, so this eraser has no ordering dependency on {@code IdentityMemberDataEraser}.
 */
@Component
@RequiredArgsConstructor
public class BrokerMemberDataEraser implements MemberDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(MemberErasure erasure) {

        var deleted = jdbc.update("DELETE FROM sso_succession_link WHERE organization_id = :org AND user_id = :user",
                Map.of("org", erasure.organizationId(), "user", erasure.userId()));
        return new ErasureCounts(deleted, 0, 0, 0);
    }
}
