package dev.axonia.privacy.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.axonia.privacy.api.spi.PersonRights;

/** The rights a test writes down, with a record of every Organization it was asked about. */
final class StubbedPersonRights implements PersonRights {

    final Set<String> exercised = new HashSet<>();
    final Set<String> ended = new HashSet<>();
    final Set<String> unreadable = new HashSet<>();
    final List<String> asked = new ArrayList<>();

    static StubbedPersonRights exercisedOnlyIn(String organizationId) {

        var rights = new StubbedPersonRights();
        rights.exercised.add(organizationId);
        return rights;
    }

    @Override
    public boolean ownsAccount() {

        return true;
    }

    @Override
    public boolean exercisedIn(String organizationId) {

        return answer(organizationId);
    }

    @Override
    public boolean membershipEndedIn(String organizationId) {

        return ended.contains(organizationId);
    }

    @Override
    public boolean erasedAfterLeaving(String organizationId) {

        return answer(organizationId);
    }

    private boolean answer(String organizationId) {

        asked.add(organizationId);
        if (unreadable.contains(organizationId)) {
            throw new IllegalStateException("identity provider down");
        }
        return exercised.contains(organizationId);
    }
}
