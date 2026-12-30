package dev.axonia.community.application;

import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import dev.axonia.community.api.CommunityRhythm;
import dev.axonia.community.api.CommunityRhythm.HeldMonth;
import dev.axonia.community.api.CommunityStatus;
import dev.axonia.community.api.spi.SessionShowcase;
import dev.axonia.community.application.port.out.CommunityStore;
import dev.axonia.community.domain.CommunityRecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class CommunityRhythmServiceTest {

    private static final String ORG = "acme";

    @Mock
    private CommunityStore communityStore;
    @Mock
    private SessionShowcase sessionShowcase;

    @Test
    void rhythm_listsEveryActiveCommunityByName() {

        // given
        var months = List.of(new HeldMonth(YearMonth.of(2026, 1), 2), new HeldMonth(YearMonth.of(2026, 3), 1));
        activeCommunities(community(1, "Zebra"), community(2, "atlas"), community(3, "Borealis"));
        when(sessionShowcase.heldMonths(Set.of(1L, 2L, 3L))).thenReturn(Map.of(1L, months));

        // when
        var actual = sut().rhythm();

        // then
        assertThat(actual).containsExactly(new CommunityRhythm(2, "atlas", "atlas", List.of()),
                new CommunityRhythm(3, "borealis", "Borealis", List.of()),
                new CommunityRhythm(1, "zebra", "Zebra", months));
    }

    @Test
    void rhythm_withoutACommunityAsksForNoSession() {

        // given
        activeCommunities();

        // when
        var actual = sut().rhythm();

        // then
        assertThat(actual).isEmpty();
        verifyNoInteractions(sessionShowcase);
    }

    private CommunityRhythmService sut() {

        return new CommunityRhythmService(communityStore, () -> ORG, List.of(sessionShowcase));
    }

    private void activeCommunities(CommunityRecord... communities) {

        when(communityStore.searchByName(ORG, CommunityStatus.ACTIVE, "", Pageable.unpaged()))
                .thenReturn(new PageImpl<>(List.of(communities)));
    }

    private static CommunityRecord community(long id, String name) {

        return CommunityRecord.builder().id(id).organizationId(ORG).slug(name.toLowerCase(Locale.ROOT)).name(name)
                .status(CommunityStatus.ACTIVE).build();
    }
}
