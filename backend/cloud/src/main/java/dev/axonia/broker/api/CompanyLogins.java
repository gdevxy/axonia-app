package dev.axonia.broker.api;

/** Whether an Organization signs its people in through a login of its own. */
public interface CompanyLogins {

    /** True for a connection of any status. Asked under the scope of that Organization. */
    boolean existsIn(String organizationId);

    /** Keeps connections from being added until the caller's transaction ends. */
    void hold(String organizationId);
}
