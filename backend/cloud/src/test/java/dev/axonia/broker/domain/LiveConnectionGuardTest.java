package dev.axonia.broker.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.api.SsoConnectionStatus;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The refusal read on its own, with no write around it.
 *
 * <p>
 * {@code SsoConnectionServiceTest} already proves what the refusal does to a write - that nothing is saved and the
 * broker is never called - and could not be made to prove what this file proves, because the service reaches this rule
 * only along one path and only for one protocol. What is pinned here is the predicate itself: which stored status is
 * refused, and that every other one is let through. Widening it to "not DRAFT" or narrowing it to "holds a
 * {@code samlSsoUrl}" fails here first, and says which case broke rather than which write did.
 */
class LiveConnectionGuardTest {

    private static SsoConnectionRecord storedWith(SsoConnectionStatus status) {

        return SsoConnectionRecord.builder().id(11L).organizationId("default").protocol(SsoProtocol.SAML)
                .displayName("Acme SAML").status(status).emailDomains(List.of("acme.example"))
                .keycloakIdpAlias("acme-saml").samlSsoUrl("https://idp.acme/saml/sso").build();
    }

    /**
     * The whole rule. The message is asserted on rather than only the type, because it is the one part an administrator
     * ever sees and it makes three claims about what the refused write would have done.
     */
    @Test
    void aConnectionThatIsSigningPeopleIn_isRefused() {

        assertThatThrownBy(
                () -> LiveConnectionGuard.requireSomethingToBrokerFrom(storedWith(SsoConnectionStatus.ENABLED)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("signing people in")
                .hasMessageContaining("drop the connection back to a draft");
    }

    /**
     * The case the Connect step's re-check is, and the reason the predicate is the stored status rather than anything
     * about the body: this body is refused one status over and has to pass here, because on a draft it takes nothing
     * away.
     */
    @Test
    void aDraft_passesThrough() {

        assertThatCode(() -> LiveConnectionGuard.requireSomethingToBrokerFrom(storedWith(SsoConnectionStatus.DRAFT)))
                .doesNotThrowAnyException();
    }

    /**
     * Pins the narrowness, and records a hole rather than approving of one. Nothing in {@code src/main/java} writes
     * DISABLED to any row, so this is inert today; whoever ships a disable action inherits a previously brokered row
     * that this body can still demote and strand while Keycloak's copy keeps serving it, and has to widen the predicate
     * in the same slice. Written as a test so that widening it is a green line rather than a silent choice.
     */
    @Test
    void aStatusNothingWritesYet_passesThroughAndIsTheHoleADisableActionInherits() {

        assertThatCode(() -> LiveConnectionGuard.requireSomethingToBrokerFrom(storedWith(SsoConnectionStatus.DISABLED)))
                .doesNotThrowAnyException();
    }
}
