package dev.axonia.broker.application.port.out;

import java.util.Set;

/** The people whose place on axonia is, or was, inside an enterprise. */
public interface EnterpriseWorkforce {

    /** Every person with an enterprise identity, active or not, and no active hub one. */
    Set<String> subjectsWithAnyEnterpriseIdentity();
}
