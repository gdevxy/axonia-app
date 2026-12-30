package dev.axonia.expertise.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;

import dev.axonia.expertise.application.port.out.CommunityAccess;
import dev.axonia.expertise.application.port.out.CommunitySessions;
import dev.axonia.expertise.application.port.out.NamedAreaRepository;
import dev.axonia.expertise.application.port.out.TagAliasRepository;
import dev.axonia.expertise.domain.CommunitySession;
import dev.axonia.expertise.domain.CommunityStrands;
import dev.axonia.expertise.domain.CommunityStrands.Matching;
import dev.axonia.expertise.domain.CommunityStrands.State;
import dev.axonia.expertise.domain.CommunityStrands.Strand;
import dev.axonia.expertise.domain.CommunityStrands.StrandTalks;
import dev.axonia.expertise.domain.CommunityStrands.ThreadedSession;
import dev.axonia.expertise.domain.NamedArea;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@MockitoSettings
class CommunityStrandsServiceTest {

    private static final String ORG = "acme";
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    @Mock
    private CommunityAccess communityAccess;
    @Mock
    private CommunitySessions communitySessions;
    @Mock
    private NamedAreaRepository namedAreaRepository;
    @Mock
    private TagAliasRepository tagAliasRepository;

    @Test
    void strands() {

        // given
        var sut = new CommunityStrandsService(() -> ORG, communityAccess, communitySessions, namedAreaRepository,
                tagAliasRepository, Clock.fixed(NOW, ZoneOffset.UTC));
        when(communityAccess.communityIdForSlug("eng")).thenReturn(5L);
        when(communitySessions.of(ORG, 5L, NOW)).thenReturn(List.of(new CommunitySession(1, "Kickoff", NOW,
                "Europe/Zurich", false, false, List.of(Set.of("apache-kafka")))));
        when(namedAreaRepository.findAll(ORG, 5L)).thenReturn(List.of(new NamedArea(8, "Data", List.of("kafka"))));
        when(tagAliasRepository.aliasMap(ORG, 5L)).thenReturn(Map.of("apache-kafka", "kafka"));

        // when
        var actual = sut.strands("eng");

        // then
        assertThat(actual).isEqualTo(new CommunityStrands(true, List.of(new Strand("area:8", "Data", 0, null)),
                List.of(new ThreadedSession(1, "Kickoff", NOW, "Europe/Zurich", State.PLANNED,
                        List.of(new StrandTalks(0, 1)))),
                new Matching(List.of(List.of("kafka")), Map.of("apache-kafka", "kafka"))));
    }
}
