package dev.axonia.broker.adapter.out.identity;

import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.axonia.identity.api.spi.DirectorySubjects;

/**
 * A Cloud subject is the id of the broker's own account, minted at a person's first sign-in, so no customer directory
 * files anybody under it: a pushed person holds no subject until that sign-in reconciles them by address.
 */
@Component
class BrokeredSubjects implements DirectorySubjects {

    @Override
    public Optional<String> subjectOf(String externalId) {
        return Optional.empty();
    }
}
