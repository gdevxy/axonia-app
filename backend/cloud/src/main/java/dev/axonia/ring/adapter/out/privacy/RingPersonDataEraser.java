package dev.axonia.ring.adapter.out.privacy;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.shared.api.personaldata.ErasureCounts;
import dev.axonia.shared.api.personaldata.PersonDataEraser;
import dev.axonia.shared.api.personaldata.PersonErasure;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RingPersonDataEraser implements PersonDataEraser {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional
    public ErasureCounts erase(PersonErasure erasure) {

        var deleted = jdbc.update("DELETE FROM person_ring WHERE subject = :subject",
                Map.of("subject", erasure.subject()));
        return new ErasureCounts(deleted, 0, 0, 0);
    }
}
