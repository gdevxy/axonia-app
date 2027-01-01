package dev.axonia.broker.application;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.api.CompanyLogins;
import dev.axonia.broker.application.port.out.OrganizationRoutingLock;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class CompanyLoginsAdapter implements CompanyLogins {

    private final SsoConnectionStore connections;
    private final OrganizationRoutingLock routingLock;

    @Override
    @Transactional(readOnly = true)
    public boolean existsIn(String organizationId) {
        return !connections.findByOrganizationId(organizationId).isEmpty();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void hold(String organizationId) {
        routingLock.lock(organizationId);
    }
}
