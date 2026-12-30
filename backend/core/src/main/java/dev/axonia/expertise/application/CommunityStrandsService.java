package dev.axonia.expertise.application;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.expertise.application.port.out.CommunityAccess;
import dev.axonia.expertise.application.port.out.CommunitySessions;
import dev.axonia.expertise.application.port.out.NamedAreaRepository;
import dev.axonia.expertise.application.port.out.OrganizationContext;
import dev.axonia.expertise.application.port.out.TagAliasRepository;
import dev.axonia.expertise.domain.CommunityStrands;
import dev.axonia.expertise.domain.StrandWeaver;
import lombok.RequiredArgsConstructor;

/** A community's subjects over its sessions, open to whoever may read its schedule. It names no person. */
@Service
@RequiredArgsConstructor
public class CommunityStrandsService {

    private final OrganizationContext organizationContext;
    private final CommunityAccess communityAccess;
    private final CommunitySessions communitySessions;
    private final NamedAreaRepository namedAreaRepository;
    private final TagAliasRepository tagAliasRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CommunityStrands strands(String slug) {

        var org = organizationContext.organizationId();
        var community = communityAccess.communityIdForSlug(slug);
        return StrandWeaver.weave(communitySessions.of(org, community, clock.instant()),
                namedAreaRepository.findAll(org, community), tagAliasRepository.aliasMap(org, community));
    }
}
