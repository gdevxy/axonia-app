package dev.axonia;

import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import io.micrometer.core.instrument.MeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The hosted edition registers, before anything has happened, every series its dashboards read: the open vocabulary and
 * what its own modules contribute. A contribution that stopped being a bean would leave its panel empty in exactly the
 * way "nothing happened" looks.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class CloudMeterVocabularyTest {

    @Autowired
    private MeterRegistry registry;

    @Test
    void registersEverySweepTheHostedEditionRuns() {

        assertThat(tags("axonia.sweep.runs", "sweep")).containsExactly("agent-connection-retention",
                "communication-drain", "communication-produce", "communication-retention", "email-domain-release",
                "identity-organization-removal", "identity-removal", "mentoring-listing", "mentoring-meeting-reminder",
                "sso-watch", "stored-media-removal", "succession-retention");
    }

    @Test
    void registersEveryIntegrationTheHostedEditionCalls() {

        assertThat(tags("axonia.integration.calls", "integration")).containsExactly("avatar", "azure-blob", "chat",
                "client-metadata", "entra", "keycloak", "s3", "smtp", "sso-discovery");
    }

    @Test
    void registersEveryEventTheHostedEditionCounts() {

        assertThat(tags("axonia.usage.events", "event")).containsExactly("community-created", "email-sent",
                "organization-provisioned", "session-held", "sign-up");
    }

    private Set<String> tags(String meter, String tag) {

        return registry.find(meter).meters().stream().map(registered -> registered.getId().getTag(tag))
                .collect(Collectors.toCollection(TreeSet::new));
    }
}
