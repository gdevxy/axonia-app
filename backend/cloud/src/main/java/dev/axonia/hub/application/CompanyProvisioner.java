package dev.axonia.hub.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.access.api.OwnerBinding;
import dev.axonia.community.api.CommunityProvisioning;
import dev.axonia.community.api.ProvisionCommunityRequest;
import dev.axonia.founding.api.FoundingRequest;
import dev.axonia.founding.api.OrganizationFounder;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.hub.domain.CompanySpace;
import dev.axonia.shared.api.metrics.UsageCounters;
import dev.axonia.shared.api.text.Slugs;
import lombok.Builder;
import lombok.RequiredArgsConstructor;

/** The local half of opening a company, in one transaction under the RLS scope of the company. */
@Component
@RequiredArgsConstructor
public class CompanyProvisioner {

    private final OrganizationFounder founder;
    private final CommunityProvisioning communityProvisioning;
    private final CompanySpaces companySpaces;
    private final UsageCounters usageCounters;

    @Transactional
    public OpenedCompany provision(ProvisionCompanyRequest request) {

        var id = request.organizationId();
        founder.found(
                new FoundingRequest(id, request.name(), new OwnerBinding.User(request.owner(), request.ownerLabel())));
        var community = communityProvisioning.provisionInitial(ProvisionCommunityRequest.builder().organizationId(id)
                .slug(Slugs.slugify(request.communityName(), "community")).name(request.communityName())
                .creatorUserId(request.owner()).build());
        companySpaces.add(id, CompanySpace.OPENED_BY_A_PERSON);
        usageCounters.recordAfterCommit(UsageCounters.Event.ORGANIZATION_PROVISIONED);
        return new OpenedCompany(id, request.name(), community.slug());
    }

    @Builder
    public record ProvisionCompanyRequest(String organizationId, String name, String communityName, String owner,
            String ownerLabel) {
    }
}
