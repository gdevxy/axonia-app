package dev.axonia.departure.api.spi;

/**
 * Whether an Organization has an invite link that still works, so that removing somebody can offer to reset it. A
 * module that hands out links answers for its own; an Organization nobody answers for has none.
 */
@FunctionalInterface
public interface ResettableInvites {

    boolean existIn(String organizationId);
}
