package dev.axonia.hub.domain;

import dev.axonia.access.api.Permission;

/** The permission to invite people into a company with its link. A community's own members decide that for it. */
public final class InviteAccess {

    public static final Permission WRITE = new Permission("invite:write");

    private InviteAccess() {
    }
}
