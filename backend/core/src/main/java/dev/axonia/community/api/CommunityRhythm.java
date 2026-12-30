package dev.axonia.community.api;

import java.time.YearMonth;
import java.util.List;

/** How often a community met: the sessions it held per UTC month, earliest first, without the months it held none. */
public record CommunityRhythm(long communityId, String slug, String name, List<HeldMonth> months) {

    public CommunityRhythm {

        months = List.copyOf(months);
    }

    public record HeldMonth(YearMonth month, long sessions) {
    }
}
