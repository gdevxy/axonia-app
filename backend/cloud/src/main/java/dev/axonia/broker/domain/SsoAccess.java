package dev.axonia.broker.domain;

import dev.axonia.access.api.Permission;

/**
 * The two permissions single sign-on is gated by: who may see, and who may manage, an Organization's connections, its
 * claimed email domains and its credential succession.
 */
public final class SsoAccess {

    public static final Permission READ = new Permission("sso:read");
    public static final Permission WRITE = new Permission("sso:write");

    private SsoAccess() {
    }
}
