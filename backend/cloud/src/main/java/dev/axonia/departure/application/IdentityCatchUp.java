package dev.axonia.departure.application;

import java.util.List;

/** One kind of change that was missed, here or at the identity provider, and how it is made good. */
interface IdentityCatchUp {

    List<String> overdueIn(String organizationId);

    /** Does nothing where the change is no longer due, so that the latest decision about somebody stands. */
    void catchUp(String organizationId, String subject);
}
