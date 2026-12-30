package dev.axonia.identity.api.spi;

import java.util.List;

/**
 * The Organizations a person no longer belongs to although the identity provider may still list them. An edition
 * without a way out of an Organization contributes none.
 */
@FunctionalInterface
public interface PastMemberships {

    List<String> of(String subject);
}
