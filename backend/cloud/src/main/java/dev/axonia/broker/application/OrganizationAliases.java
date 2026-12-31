package dev.axonia.broker.application;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionDomainRecord;
import dev.axonia.broker.domain.SsoConnectionRecord;
import lombok.RequiredArgsConstructor;

/** Every identity provider alias an Organization's connections sign people in through. */
@Component
@RequiredArgsConstructor
public class OrganizationAliases {

    private final SsoConnectionStore connections;
    private final SsoConnectionDomainStore routes;

    @Transactional(readOnly = true)
    public Set<String> of(String organizationId) {

        return Stream.concat(
                connections.findByOrganizationId(organizationId).stream().map(SsoConnectionRecord::getKeycloakIdpAlias),
                routes.findByOrganizationId(organizationId).stream()
                        .map(SsoConnectionDomainRecord::getKeycloakIdpAlias))
                .collect(Collectors.toSet());
    }
}
