package dev.axonia.expertise.adapter.in.web;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;

import dev.axonia.ControllerTestSupport;
import dev.axonia.CoreWebMvcTest;
import dev.axonia.expertise.application.CommunityStrandsService;
import dev.axonia.expertise.domain.CommunityStrands;
import dev.axonia.expertise.domain.CommunityStrands.Matching;
import dev.axonia.expertise.domain.CommunityStrands.State;
import dev.axonia.expertise.domain.CommunityStrands.Strand;
import dev.axonia.expertise.domain.CommunityStrands.StrandTalks;
import dev.axonia.expertise.domain.CommunityStrands.ThreadedSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@CoreWebMvcTest(controllers = CommunityStrandsController.class)
class CommunityStrandsControllerTest extends ControllerTestSupport {

    @MockitoBean
    private CommunityStrandsService communityStrandsService;

    @Test
    void strands() {

        // given
        var at = Instant.parse("2026-03-01T12:00:00Z");
        when(communityStrandsService.strands("eng")).thenReturn(new CommunityStrands(true,
                List.of(new Strand("area:8", "Data", 2, at), new Strand("rest", "Everything else", 0, null)),
                List.of(new ThreadedSession(1, null, at, "Europe/Zurich", State.HELD, List.of(new StrandTalks(0, 2))),
                        new ThreadedSession(2, null, at, null, State.PLANNED, List.of())),
                new Matching(List.of(List.of("kafka")), Map.of("apache-kafka", "kafka"))));

        // when
        var actual = mvc.get().uri("/axonia/communities/{slug}/strands", "eng").exchange();

        // then
        assertThat(actual).hasStatusOk().bodyJson().isEqualTo("""
                {
                  "named": true,
                  "strands": [
                    {"key": "area:8", "name": "Data", "talks": 2, "lastAt": "2026-03-01T12:00:00Z"},
                    {"key": "rest", "name": "Everything else", "talks": 0, "lastAt": null}
                  ],
                  "sessions": [
                    {"id": 1, "title": null, "at": "2026-03-01T12:00:00Z",
                     "seriesTimeZone": "Europe/Zurich", "state": "HELD", "talks": [{"strand": 0, "count": 2}]},
                    {"id": 2, "title": null, "at": "2026-03-01T12:00:00Z",
                     "seriesTimeZone": null, "state": "PLANNED", "talks": []}
                  ],
                  "matching": {"subjects": [["kafka"]], "aliases": {"apache-kafka": "kafka"}}
                }
                """, JsonCompareMode.STRICT);
    }
}
