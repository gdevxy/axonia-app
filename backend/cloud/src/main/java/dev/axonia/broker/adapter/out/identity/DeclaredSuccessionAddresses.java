package dev.axonia.broker.adapter.out.identity;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import dev.axonia.broker.application.DeclaredSuccession;
import dev.axonia.broker.application.EmailDomainClaims;
import dev.axonia.broker.application.SuccessionRewrite;
import dev.axonia.broker.application.port.out.SsoConnectionDomainStore;
import dev.axonia.broker.application.port.out.SsoConnectionStore;
import dev.axonia.broker.domain.SsoConnectionRecord;
import dev.axonia.identity.api.spi.SuccessionAddresses;
import lombok.RequiredArgsConstructor;

/**
 * Answers {@link SuccessionAddresses} from the successions this Organization's connections declare.
 *
 * <p>
 * It refuses everything the sign-in door refuses, by asking {@link DeclaredSuccession} rather than the row: a window an
 * administrator closed, a window that has lapsed, a connection naming a predecessor this Organization no longer has,
 * and a connection naming itself all answer nothing. What it does not check is the clause about already holding a
 * federated identity on an alias of the predecessor, because there is no arriving assertion here to check it against: a
 * SCIM push is the customer's own credentialled directory acting on their own roster, not a stranger asserting an
 * address.
 *
 * <p>
 * Reads the window only through {@link DeclaredSuccession}, the one place a succession may be resolved from a row.
 * Reading the window a second way is exactly the duplication that lets the two doors drift apart.
 */
@Component
@RequiredArgsConstructor
public class DeclaredSuccessionAddresses implements SuccessionAddresses {

    private final SsoConnectionStore connections;
    private final SsoConnectionDomainStore domains;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Optional<String> formerAddressOf(String organizationId, String arrivingAddress) {

        var open = openSuccessorsOf(organizationId);
        if (open.isEmpty()) {
            return Optional.empty();
        }
        return SuccessionRewrite.candidateAddress(arrivingAddress, rewritesOf(organizationId, open));
    }

    /** The Organization's connections whose succession is running right now, by id. */
    private Set<Long> openSuccessorsOf(String organizationId) {

        var now = Instant.now(clock);
        return connections.findByOrganizationId(organizationId).stream()
                .filter(connection -> DeclaredSuccession.on(connection, organizationId, connections).isOpenAt(now))
                .map(SsoConnectionRecord::getId).collect(Collectors.toSet());
    }

    /**
     * Every domain those connections currently rewrite, mapped to the predecessor domain its addresses came from.
     *
     * <p>
     * Read under the open connections rather than off the rows alone: closing a succession leaves the customer's
     * declaration where it is, so a {@code succeeded_domain} on a shut connection is a fact about a migration that has
     * ended, and applying it would go on renaming people after the window they authorised.
     */
    private Map<String, String> rewritesOf(String organizationId, Set<Long> openSuccessorIds) {

        var rewrites = new HashMap<String, String>();
        for (var row : domains.findByOrganizationId(organizationId)) {
            if (openSuccessorIds.contains(row.getSsoConnectionId()) && row.getSucceededDomain() != null) {
                // putIfAbsent for the reason SuccessionService.rewritesOf states about its own: two rows whose domains
                // normalise to one value keep the first rather than throwing.
                rewrites.putIfAbsent(EmailDomainClaims.normalised(row.getDomain()), row.getSucceededDomain());
            }
        }
        return rewrites;
    }
}
