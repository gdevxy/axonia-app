package dev.axonia.community.adapter.out.persistence;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.axonia.CoreJdbcTestSupport;
import dev.axonia.community.domain.CommunityKindRecord;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdbcCommunityKindStoreIntegrationTest extends CoreJdbcTestSupport {

    @Autowired
    private CommunityKindRepository communityKindRepository;

    @Autowired
    private NamedParameterJdbcTemplate jdbc;

    private JdbcCommunityKindStore sut;

    private CommunityKindRecord kind;

    @BeforeEach
    void aKind() {

        sut = new JdbcCommunityKindStore(communityKindRepository);
        kind = sut.save(CommunityKindRecord.builder().organizationId("default").label("Kind store guild").build());
    }

    @Test
    void finds_no_kind_once_it_is_deleted() {

        // given
        communityKindRepository.deleteById(kind.getId());

        // then
        assertThatThrownBy(() -> sut.delete(kind)).isInstanceOf(NotFoundException.class)
                .hasMessage("Kind not found: " + kind.getId());
        assertThatThrownBy(() -> sut.save(kind.toBuilder().label("Late").build()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void says_so_when_somebody_else_changed_the_kind() {

        // given
        sut.save(kind.toBuilder().label("Theirs").build());

        // then
        assertThatThrownBy(() -> sut.save(kind.toBuilder().label("Mine").build())).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "CONCURRENT_UPDATE");
        assertThatThrownBy(() -> sut.delete(kind)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "CONCURRENT_UPDATE");
        assertThat(sut.find("default", kind.getId())).map(CommunityKindRecord::getLabel).contains("Theirs");
    }

    @Test
    void keeps_a_kind_that_a_community_took_meanwhile() {

        // given
        jdbc.update("INSERT INTO communities (organization_id, slug, name, kind_id, description, status, created_at,"
                + " updated_at, version) VALUES ('default', 'kind-store', 'Kind Store', :kind, '', 'ACTIVE', now(), now(), 0)",
                Map.of("kind", kind.getId()));

        // then
        assertThatThrownBy(() -> sut.delete(kind)).isInstanceOf(ConflictException.class)
                .hasFieldOrPropertyWithValue("code", "KIND_IN_USE");
    }
}
