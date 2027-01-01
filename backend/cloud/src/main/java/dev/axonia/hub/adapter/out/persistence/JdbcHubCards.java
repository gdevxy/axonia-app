package dev.axonia.hub.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.hub.application.port.out.HubCards;
import dev.axonia.hub.domain.HubCard;
import dev.axonia.hub.domain.HubVisibility;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class JdbcHubCards implements HubCards {

    private static final String SELECT = """
            SELECT o.id, o.name, c.visibility, c.tagline, c.member_count, c.badge_key, c.accent_color, c.public_address
            FROM hub_card c JOIN organization o ON o.id = c.organization_id
            """;

    private static final String SELECT_PUBLIC = SELECT + """
            WHERE c.visibility = 'PUBLIC' AND o.lifecycle_state = 'ACTIVE'
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final HubCardRepository repository;

    @Override
    @Transactional(readOnly = true)
    public Optional<HubCard> card(String organizationId) {
        return one(SELECT + "WHERE c.organization_id = :id", Map.of("id", organizationId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<HubCard> cards(Collection<String> organizationIds) {
        if (organizationIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query(SELECT + "WHERE c.organization_id IN (:ids)", Map.of("ids", organizationIds),
                JdbcHubCards::toCard);
    }

    @Override
    @Transactional(readOnly = true)
    public List<HubCard> publicCards(String query) {
        return jdbc.query(SELECT_PUBLIC + """
                AND strpos(upper(o.name), upper(:query)) > 0
                ORDER BY c.member_count DESC, o.name ASC
                """, Map.of("query", query == null ? "" : query), JdbcHubCards::toCard);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<HubCard> publicCard(String organizationId) {
        return one(SELECT_PUBLIC + "AND c.organization_id = :id", Map.of("id", organizationId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<HubCard> publicCardByAddress(String address) {
        return one(SELECT_PUBLIC + "AND c.public_address = :address", Map.of("address", address));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean publicAddressTaken(String address) {
        return repository.existsByPublicAddress(address);
    }

    @Override
    public void add(HubCard card) {
        repository.save(HubCardEntity.builder().organizationId(card.id()).visibility(card.visibility())
                .tagline(card.tagline()).publicAddress(card.publicAddress()).memberCount(card.memberCount())
                .badgeKey(card.badgeKey()).accentColor(card.accentColor()).isNew(true).build());
    }

    @Override
    public void updateTagline(String organizationId, String tagline) {
        var card = repository.findById(organizationId)
                .orElseThrow(() -> new IllegalStateException("Hub card vanished from the registry: " + organizationId));
        repository.save(card.toBuilder().tagline(tagline).build());
    }

    @Override
    public void updateLook(String organizationId, String badgeKey, String accentColor, Instant at) {
        repository.updateLook(organizationId, badgeKey, accentColor, at);
    }

    @Override
    public void remove(String organizationId) {
        repository.deleteById(organizationId);
    }

    @Override
    public void incrementMemberCount(String organizationId, Instant at) {
        repository.incrementMemberCount(organizationId, at);
    }

    @Override
    public void decrementMemberCount(String organizationId, Instant at) {
        repository.decrementMemberCount(organizationId, at);
    }

    private Optional<HubCard> one(String sql, Map<String, ?> params) {
        return jdbc.query(sql, params, JdbcHubCards::toCard).stream().findFirst();
    }

    private static HubCard toCard(ResultSet row, int rowNumber) throws SQLException {
        return HubCard.builder().id(row.getString("id")).name(row.getString("name"))
                .visibility(HubVisibility.valueOf(row.getString("visibility"))).tagline(row.getString("tagline"))
                .memberCount(row.getLong("member_count")).badgeKey(row.getString("badge_key"))
                .accentColor(row.getString("accent_color")).publicAddress(row.getString("public_address")).build();
    }
}
