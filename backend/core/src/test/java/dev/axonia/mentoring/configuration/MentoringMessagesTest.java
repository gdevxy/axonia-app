package dev.axonia.mentoring.configuration;

import org.junit.jupiter.api.Test;

import dev.axonia.communication.api.InAppEntryShape;
import dev.axonia.communication.api.MessageType;

import static org.assertj.core.api.Assertions.assertThat;

class MentoringMessagesTest {

    @Test
    void everyPanelEntryReadsTheLineAndTheMentoringLinkAndIsPrivateToTheMember() {

        // given
        var messages = new MentoringMessages();

        // when / then
        assertThat(messages.mentoringProposalEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_PROPOSAL, "line", "mentoringUrl"));
        assertThat(messages.mentoringDeclinedEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_DECLINED, "line", "mentoringUrl"));
        assertThat(messages.mentoringEndedEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_ENDED, "line", "mentoringUrl"));
        assertThat(messages.mentoringWordsAskedEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_WORDS_ASKED, "line", "mentoringUrl"));
        assertThat(messages.mentoringWordsReceivedEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_WORDS_RECEIVED, "line", "mentoringUrl"));
        assertThat(messages.mentoringMeetingSetEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_MEETING_SET, "line", "mentoringUrl"));
        assertThat(messages.mentoringMeetingReminderEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_MEETING_REMINDER, "line", "mentoringUrl"));
        assertThat(messages.mentoringProposalReopenedEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_PROPOSAL_REOPENED, "line", "mentoringUrl"));
        assertThat(messages.mentoringListingAskEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_LISTING_ASK, "line", "mentoringUrl"));
        assertThat(messages.mentoringListedEntry())
                .isEqualTo(new InAppEntryShape(MessageType.MENTORING_LISTED, "line", "mentoringUrl"));
    }
}
