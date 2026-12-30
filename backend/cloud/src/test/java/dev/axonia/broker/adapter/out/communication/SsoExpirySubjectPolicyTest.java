package dev.axonia.broker.adapter.out.communication;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.axonia.broker.application.BrokerMessages;
import dev.axonia.identity.api.UserDirectory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class SsoExpirySubjectPolicyTest {

    private final UserDirectory directory = mock(UserDirectory.class);
    private final SsoExpirySubjectPolicy policy = new SsoExpirySubjectPolicy(directory);

    @Test
    void handlesOnlyTheCredentialExpiryWarning() {

        assertThat(policy.handles()).containsExactly(BrokerMessages.SSO_CREDENTIAL_EXPIRING);
    }

    @Test
    void layerTwoIsAlwaysOnBecauseThisMessageIsLoadBearing() {

        assertThat(policy.isEnabledFor("acme", BrokerMessages.SSO_CREDENTIAL_EXPIRING, "1")).isTrue();
        assertThat(policy.isEnabledFor("globex", BrokerMessages.SSO_CREDENTIAL_EXPIRING, "1")).isTrue();
    }

    @Test
    void layerFourAsksWhetherTheRecipientIsStillInTheDirectory() {

        given(directory.presentOf("acme", List.of("present-user"))).willReturn(Set.of("present-user"));
        given(directory.presentOf("acme", List.of("departed-user"))).willReturn(Set.of());

        assertThat(policy.isStillAMember("acme", "1", "present-user")).isTrue();
        assertThat(policy.isStillAMember("acme", "1", "departed-user")).isFalse();
    }
}
