package dev.axonia.hub.adapter.out.privacy;

import java.sql.Timestamp;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.MemberDataEraser;
import dev.axonia.shared.api.personaldata.MemberErasure;
import lombok.RequiredArgsConstructor;

/**
 * An invite link outlives whoever created it: it stays live and usable for whoever redeems it long after the author is
 * gone. {@code community_invite.created_by} is anonymised in place rather than taking the invite down with its author.
 * A notice is for the person alone and goes with them.
 *
 * <p>
 * Each UPDATE bumps {@code version} and stamps {@code updated_at} from the erasure's own instant. Without that, a
 * request that loaded the row just before the erasure still matches its own optimistic-lock predicate afterwards and
 * writes the whole entity back - including the pre-erasure subject - silently resurrecting an identifier a legal
 * erasure just removed. The instant is a plain named parameter from the caller's Clock, never SQL {@code now()}.
 */
@Component
@RequiredArgsConstructor
public class HubMemberDataEraser implements MemberDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(MemberErasure erasure) {

        var params = Map.of("org", erasure.organizationId(), "user", erasure.userId(), "surrogate",
                erasure.surrogateId(), "erasedAt", Timestamp.from(erasure.erasedAt()));
        var anonymised = jdbc.update("UPDATE community_invite SET created_by = :surrogate, version = version + 1, "
                + "updated_at = :erasedAt WHERE organization_id = :org AND created_by = :user", params);
        var deleted = jdbc.update("DELETE FROM company_space_notice WHERE organization_id = :org AND subject = :user",
                params);
        return new ErasureCounts(deleted, 0, anonymised, 0);
    }
}
