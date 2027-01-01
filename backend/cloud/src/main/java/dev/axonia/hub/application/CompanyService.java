package dev.axonia.hub.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.CompanyLogins;
import dev.axonia.hub.application.CompanyProvisioner.ProvisionCompanyRequest;
import dev.axonia.hub.application.SpaceOpening.NewSpace;
import dev.axonia.hub.application.port.out.CompanySpaces;
import dev.axonia.identity.api.ClaimsReader;
import dev.axonia.identity.api.MemberActivation;
import dev.axonia.organization.api.OrganizationIdGenerator;
import lombok.RequiredArgsConstructor;

/** Opens a company for whoever is signed in, and says how the one they stand in is set up. */
@Service
@RequiredArgsConstructor
public class CompanyService {

    private final CurrentCompany currentCompany;
    private final CompanySpaces companySpaces;
    private final CompanyLogins companyLogins;
    private final MemberActivation members;
    private final SpaceOpening opening;
    private final CompanyProvisioner provisioner;
    private final ClaimsReader claimsReader;
    private final OrganizationIdGenerator idGenerator;

    @Transactional(readOnly = true)
    public CompanyState current() {

        var company = currentCompany.require().id();
        var space = companySpaces.of(company);
        var loginConnected = companyLogins.existsIn(company);
        return new CompanyState(space.openedByPerson(), space.inviteLinks(),
                loginConnected || members.isDirectoryConnected(company), loginConnected);
    }

    public OpenedCompany open(OpenCompanyRequest request) {

        var claims = claimsReader.read();
        var name = request.name().strip();
        var company = new NewSpace(idGenerator.newId(), name, claims.userId());
        var provision = ProvisionCompanyRequest.builder().organizationId(company.organizationId()).name(name)
                .communityName(request.communityName().strip()).owner(claims.userId()).ownerLabel(claims.displayName())
                .build();
        return opening.open(company, () -> provisioner.provision(provision));
    }
}
