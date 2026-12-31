package dev.axonia.broker.application.port.out;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** The email domains whose place at the identity provider is still to be brought in line with what is stored here. */
public interface DomainSettlementStore {

    void due(String organizationId, Collection<String> domains);

    /**
     * The domains a write to a connection touches and the providers it creates, standing whatever becomes of the
     * caller's own transaction. Answers what was written.
     */
    List<UUID> dueAfterAConnectionWrite(String organizationId, Collection<String> domains, Collection<String> aliases);

    List<Due> dueIn(String organizationId);

    void settled(Collection<UUID> ids);

    /** Either a domain, or the alias of a provider that a write to a connection creates. */
    record Due(UUID id, String domain, String providerAlias) {

        public boolean afterAConnectionWrite() {
            return providerAlias != null;
        }
    }
}
