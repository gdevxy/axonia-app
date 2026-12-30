package dev.axonia.broker.adapter.out.identity;

import java.util.Comparator;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.EntraTenantProof;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.identity.api.OrganizationIdp;
import dev.axonia.identity.api.spi.OrganizationIdpResolver;
import lombok.RequiredArgsConstructor;

/**
 * Answers {@link OrganizationIdpResolver} from the Organization's SSO connection.
 *
 * <p>
 * The answer is a database fact carried on {@code sso_connection}, never deployment configuration: a customer's IT
 * admin connects their IdP through the console and it must work without an ops config change or a redeploy.
 *
 * <p>
 * An empty result is normal rather than an error. A HUB Organization has no SSO connection at all, and callers are
 * expected to fall back to the default provider.
 */
@Component
@RequiredArgsConstructor
class SsoConnectionIdpResolver implements OrganizationIdpResolver {

    private final SsoConnectionStore repository;
    private final EntraTenantProof tenantProof;

    @Override
    @Transactional(readOnly = true)
    public Optional<OrganizationIdp> resolve(String organizationId) {

        return repository.findByOrganizationId(organizationId).stream()
                .min(Comparator.comparing(SsoConnectionRecord::getId))
                .map(e -> new OrganizationIdp(e.getProvider(), e.getAadTenantId(), tenantProof.graphReadsAllowed(e)));
    }
}
