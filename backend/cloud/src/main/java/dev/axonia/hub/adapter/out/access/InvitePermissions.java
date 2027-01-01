package dev.axonia.hub.adapter.out.access;

import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.access.api.Permission;
import dev.axonia.access.api.spi.PermissionContribution;
import dev.axonia.hub.domain.InviteAccess;

/** Who may invite people into a company: its Owners, and every role they grant it to. */
@Component
public class InvitePermissions implements PermissionContribution {

    public static final Permission WRITE = InviteAccess.WRITE;

    @Override
    public Set<Permission> permissions() {
        return Set.of(WRITE);
    }
}
