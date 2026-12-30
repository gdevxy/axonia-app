package dev.axonia.community.adapter.in.web;

import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;

import dev.axonia.ControllerTestSupport;
import dev.axonia.CoreWebMvcTest;
import dev.axonia.community.api.CommunityRhythm;
import dev.axonia.community.api.CommunityRhythm.HeldMonth;
import dev.axonia.community.application.CommunityRhythmService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@CoreWebMvcTest(controllers = CommunityRhythmController.class)
class CommunityRhythmControllerTest extends ControllerTestSupport {

    @MockitoBean
    private CommunityRhythmService communityRhythmService;

    @Test
    void rhythm() {

        // given
        when(communityRhythmService.rhythm()).thenReturn(
                List.of(new CommunityRhythm(1, "backend", "Backend", List.of(new HeldMonth(YearMonth.of(2026, 1), 3))),
                        new CommunityRhythm(2, "quiet", "Quiet", List.of())));

        // when
        var actual = mvc.get().uri("/axonia/lobby/rhythm").exchange();

        // then
        assertThat(actual).hasStatusOk().bodyJson().isEqualTo("""
                [
                  {"communityId": 1, "slug": "backend", "name": "Backend",
                   "months": [{"month": "2026-01", "sessions": 3}]},
                  {"communityId": 2, "slug": "quiet", "name": "Quiet", "months": []}
                ]
                """, JsonCompareMode.STRICT);
    }
}
