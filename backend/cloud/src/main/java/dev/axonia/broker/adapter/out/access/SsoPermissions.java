package dev.axonia.broker.adapter.out.access;

import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.access.api.Permission;
import dev.axonia.access.api.spi.PermissionContribution;
import dev.axonia.broker.domain.SsoAccess;

/**
 * Who may see and who may manage an Organization's single sign-on: its connections, its claimed email domains and its
 * credential succession, as {@link SsoAccess} names them. Contributed here, beside the code that checks them, so an
 * edition without single sign-on knows neither. Independently grantable from directory sync ({@code scim:read},
 * {@code scim:write}).
 */
@Component
public class SsoPermissions implements PermissionContribution {

    public static final Permission READ = SsoAccess.READ;
    public static final Permission WRITE = SsoAccess.WRITE;

    @Override
    public Set<Permission> permissions() {
        return Set.of(READ, WRITE);
    }
}
