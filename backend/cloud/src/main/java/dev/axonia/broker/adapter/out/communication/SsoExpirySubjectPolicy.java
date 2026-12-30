package dev.axonia.broker.adapter.out.communication;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.axonia.broker.application.BrokerMessages;
import dev.axonia.communication.api.MessageType;
import dev.axonia.communication.api.spi.MessageSubjectPolicy;
import dev.axonia.identity.api.UserDirectory;
import lombok.RequiredArgsConstructor;

/**
 * The credential warning's answers to the delivery gate's second and fourth checks.
 *
 * <p>
 * Layer two always says yes, and that is the decision rather than an omission. Like {@code SESSION_AWAITING_CLOSE} this
 * message is load bearing rather than a courtesy: an organization that could switch it off would be choosing to not be
 * told that every person in it is about to lose access, and the cost of that choice lands on people who never made it.
 * A recipient can still turn it off individually through {@code DeliveryGate}'s own per-member preference check, which
 * keys on {@link MessageType#code()} and so reaches this message the same way it reaches every other one - only the
 * organization-wide switch above is refused, not the individual one.
 *
 * <p>
 * Layer four asks the directory rather than a roster: a recipient was selected by holding a permission, and somebody
 * who has left the organization holds nothing.
 */
@Component
@RequiredArgsConstructor
class SsoExpirySubjectPolicy implements MessageSubjectPolicy {

    private final UserDirectory directory;

    @Override
    public Set<MessageType> handles() {
        return Set.of(BrokerMessages.SSO_CREDENTIAL_EXPIRING);
    }

    @Override
    public boolean isEnabledFor(String organizationId, MessageType type, String subjectRef) {
        return true;
    }

    @Override
    public boolean isStillAMember(String organizationId, String subjectRef, String userId) {
        return directory.presentOf(organizationId, List.of(userId)).contains(userId);
    }
}
