package dev.axonia.community.application;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.community.api.CommunityRhythm;
import dev.axonia.community.api.CommunityRhythm.HeldMonth;
import dev.axonia.community.api.CommunityStatus;
import dev.axonia.community.api.spi.SessionShowcase;
import dev.axonia.community.application.port.out.CommunityStore;
import dev.axonia.community.application.port.out.OrganizationContext;
import dev.axonia.community.domain.CommunityRecord;
import lombok.RequiredArgsConstructor;

/** The rhythm of every community the lobby shows: the active ones of the caller's organization, joined or not. */
@Service
@RequiredArgsConstructor
public class CommunityRhythmService {

    private static final Comparator<CommunityRecord> BY_NAME = Comparator
            .comparing(CommunityRecord::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(CommunityRecord::getId);

    private final CommunityStore communityStore;
    private final OrganizationContext organizationContext;
    private final List<SessionShowcase> sessionShowcases;

    @Transactional(readOnly = true)
    public List<CommunityRhythm> rhythm() {

        var communities = communityStore
                .searchByName(organizationContext.organizationId(), CommunityStatus.ACTIVE, "", Pageable.unpaged())
                .stream().sorted(BY_NAME).toList();
        var months = heldMonths(
                communities.stream().map(CommunityRecord::getId).collect(Collectors.toUnmodifiableSet()));
        return communities.stream().map(community -> new CommunityRhythm(community.getId(), community.getSlug(),
                community.getName(), months.getOrDefault(community.getId(), List.of()))).toList();
    }

    private Map<Long, List<HeldMonth>> heldMonths(Set<Long> ids) {

        var months = new HashMap<Long, List<HeldMonth>>();
        if (!ids.isEmpty()) {
            sessionShowcases.forEach(showcase -> months.putAll(showcase.heldMonths(ids)));
        }
        return months;
    }
}
