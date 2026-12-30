package dev.axonia.communication.application;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import dev.axonia.communication.api.MessageType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every message type the hosted edition sends has an entry on a member's panel, since the in-app channel is
 * unconditional. Core cannot see the contributed types, so the hosted edition's whole context is what proves it.
 */
@SpringBootTest
@ActiveProfiles("DEV")
class EveryMessageTypeReachesThePanelTest {

    @Autowired
    private MessageSubjectPolicies policies;

    @Autowired
    private NotificationEntryBuilders builders;

    @Test
    void everyDeclaredTypeBuildsAnEntry() {

        assertThat(policies.types())
                .contains(MessageType.MENTORING_PROPOSAL, MessageType.MENTORING_DECLINED, MessageType.MENTORING_ENDED,
                        MessageType.MENTORING_WORDS_ASKED, MessageType.MENTORING_WORDS_RECEIVED,
                        MessageType.MENTORING_MEETING_SET, MessageType.MENTORING_MEETING_REMINDER,
                        MessageType.MENTORING_PROPOSAL_REOPENED, MessageType.MENTORING_LISTING_ASK,
                        MessageType.MENTORING_LISTED)
                .hasSizeGreaterThan(10)
                .allSatisfy(type -> assertThat(builders.build(type, Map.of())).as(type.code()).isPresent());
    }

    @Test
    void theSsoCredentialEntryReadsTheExpiryAndTheConnection() {

        var actual = builders.build(MessageType.of("sso_credential_expiring"),
                Map.of("expiresOn", "in 14 days", "connectionUrl", "https://acme.example/settings/sso"));

        assertThat(actual).get()
                .extracting(NotificationEntryBuilders.PartialEntry::line,
                        NotificationEntryBuilders.PartialEntry::actionUrl)
                .containsExactly("in 14 days", "https://acme.example/settings/sso");
    }
}
