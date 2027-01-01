package dev.axonia.hub.application;

import org.springframework.stereotype.Service;

import dev.axonia.broker.api.IdentityOrganizationRemovals;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Deletes the current company when a person opened it and no company login is left. It is gone here once this returns.
 * What the identity provider holds goes right after, and a sweep finishes it when that fails.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CompanyDeletion {

    private final CurrentCompany currentCompany;
    private final CompanyPurge purge;
    private final IdentityOrganizationRemovals removals;

    public void delete(String id, String typedName) {

        if (!currentCompany.require().id().equals(id)) {
            throw new NotFoundException("Company not found");
        }
        purge.purge(id, typedName);
        try {
            removals.carryOut(id);
        } catch (RuntimeException e) {
            log.warn("Company {} is deleted and still to be removed at the identity provider", id, e);
        }
    }
}
