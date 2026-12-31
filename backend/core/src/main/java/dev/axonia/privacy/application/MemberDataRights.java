package dev.axonia.privacy.application;

import java.util.List;

import org.springframework.stereotype.Component;

import dev.axonia.privacy.api.spi.MemberDataRightsPolicy;
import dev.axonia.privacy.api.spi.PersonRights;
import dev.axonia.shared.api.policy.PolicyOpinions;
import lombok.RequiredArgsConstructor;

/**
 * Asks the contributed {@link MemberDataRightsPolicy}s, and falls back to the Enterprise answer: the Organization, not
 * its members, exercises the rights, and no account is a person's own.
 */
@Component
@RequiredArgsConstructor
public class MemberDataRights {

    private final List<MemberDataRightsPolicy> policies;

    public PersonRights of(String subject) {

        return PolicyOpinions.sole(policies, policy -> policy.rightsOf(subject)).orElse(PersonRights.NONE);
    }

    public boolean exportedByTheOrganization(String organizationId) {

        return PolicyOpinions.sole(policies, policy -> policy.exportedByTheOrganization(organizationId)).orElse(true);
    }
}
