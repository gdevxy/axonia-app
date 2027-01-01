package dev.axonia.hub.application;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import dev.axonia.departure.api.IdentityMembership;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.NotFoundException;
import lombok.RequiredArgsConstructor;

/**
 * Joins here first and tells the identity provider after, so that somebody refused never becomes a member there. Should
 * that second step fail, joining again repeats it, although the first then answers {@code ALREADY_MEMBER}, and the
 * sweep of the departure module does for whoever does not come back. Must not be called inside a transaction.
 */
@Component
@RequiredArgsConstructor
class JoiningInTwoSteps {

    static final String ALREADY_MEMBER = "ALREADY_MEMBER";

    private final IdentityMembership identityMembership;

    /** Runs under the RLS scope of the Organization. {@code gone} answers when that is deleted. */
    <T> T join(String organizationId, String subject, Supplier<T> here, Supplier<NotFoundException> gone) {

        T joined;
        try {
            joined = here.get();
        } catch (ConflictException refusal) {
            if (ALREADY_MEMBER.equals(refusal.getCode())) {
                confirm(organizationId, subject, gone);
            }
            throw refusal;
        }
        confirm(organizationId, subject, gone);
        return joined;
    }

    private void confirm(String organizationId, String subject, Supplier<NotFoundException> gone) {

        if (!identityMembership.confirm(organizationId, subject)) {
            throw gone.get();
        }
    }
}
