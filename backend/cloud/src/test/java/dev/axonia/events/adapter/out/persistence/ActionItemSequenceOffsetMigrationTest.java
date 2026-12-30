package dev.axonia.events.adapter.out.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import dev.axonia.JdbcTestSupport;
import dev.axonia.events.api.ActionItemOutcome;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V105 advances {@code action_item_id_seq} past the highest {@code topic} id, so a freshly raised action item never
 * takes an id the V106 backfill carries over. Both tables are empty when Flyway runs V105 at container start, so this
 * seeds a topic far above the sequence and replays the real script off the classpath.
 */
class ActionItemSequenceOffsetMigrationTest extends JdbcTestSupport {

    private static final String MIGRATION = "db/cloud_history/V105__action_item_seq_offset.sql";

    private static final long HIGH_TOPIC_ID = 9_000_000L;

    @Autowired
    private ActionItemRepository actionItemRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void aNewlyRaisedItemsIdExceedsTheHighestExistingTopicId() throws IOException {

        // given
        jdbc.update("INSERT INTO community_kind (organization_id, label, created_at, updated_at, version) "
                + "VALUES ('default', 'Guild', now(), now(), 0) ON CONFLICT DO NOTHING");
        jdbc.update("INSERT INTO communities (id, organization_id, slug, name, kind_id, description, status, "
                + "created_at, updated_at, version) SELECT 1,'default','c1','C1', k.id,'','ACTIVE', now(), now(), 0 "
                + "FROM community_kind k WHERE k.organization_id='default' AND k.label='Guild' ON CONFLICT DO NOTHING");
        jdbc.update(
                "INSERT INTO topic (id, organization_id, community_id, title, description, "
                        + "proposer_user_id, status, created_at, updated_at, version) "
                        + "VALUES (?, 'default', 1, 'Pre-existing action topic', '', 'alice', 'DONE', now(), now(), 0)",
                HIGH_TOPIC_ID);

        // when
        jdbc.execute(new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8));
        var saved = actionItemRepository.save(ActionItemEntity.builder().organizationId("default").communityId(1L)
                .title("Follow up").description("").raisedByUserId("alice").outcome(ActionItemOutcome.OPEN).build());

        // then
        assertThat(saved.getId()).isGreaterThan(HIGH_TOPIC_ID);
    }
}
