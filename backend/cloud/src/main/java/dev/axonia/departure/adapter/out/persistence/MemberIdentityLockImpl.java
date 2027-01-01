package dev.axonia.departure.adapter.out.persistence;

import java.util.Map;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.departure.application.port.out.MemberIdentityLock;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class MemberIdentityLockImpl implements MemberIdentityLock {

    private final NamedParameterJdbcTemplate jdbc;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(String organizationId, String subject) {

        jdbc.queryForList(
                "SELECT pg_advisory_xact_lock(hashtextextended('member_identity:' || :org || ':' || :subject, 0))",
                Map.of("org", organizationId, "subject", subject));
    }
}
