package dev.axonia.identity.api.spi;

import java.util.List;

/**
 * The addresses an Organization vouches for about somebody who arrives, for a person whose token does not carry the one
 * their directory pushed them under. An edition where the token says it all contributes none.
 */
@FunctionalInterface
public interface ArrivingAddresses {

    /**
     * May ask a remote identity provider. Throws when it cannot answer, and the request then ends without anybody being
     * let in.
     */
    List<String> of(String organizationId, String subject);
}
