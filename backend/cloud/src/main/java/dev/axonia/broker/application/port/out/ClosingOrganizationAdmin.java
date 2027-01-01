package dev.axonia.broker.application.port.out;

import java.util.List;

/** What of an Organization has to be settled at the identity provider before it can go. */
public interface ClosingOrganizationAdmin {

    /** Removes the providers that connections of this Organization left behind, and with them every link to them. */
    void removeConnections(String organizationId);

    /**
     * The people whose account the identity provider would delete along with the Organization. Empty when it does not
     * know the Organization.
     */
    List<String> managedMembersOf(String organizationId);
}
