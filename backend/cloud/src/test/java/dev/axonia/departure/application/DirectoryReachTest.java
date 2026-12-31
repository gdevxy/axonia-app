package dev.axonia.departure.application;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import dev.axonia.communication.application.OutgoingMail;
import dev.axonia.communication.application.SweepUnit;
import dev.axonia.communication.application.port.out.MailBatch;
import dev.axonia.communication.application.port.out.MailDelivery;
import dev.axonia.events.application.CalendarSubscriptionService;
import dev.axonia.identity.api.pat.MintPersonalAccessToken;
import dev.axonia.identity.api.pat.PersonalAccessTokens;
import dev.axonia.shared.api.tenancy.OrganizationScope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** What still finds somebody without their signing in: messages, their calendar and an agent acting for them. */
class DirectoryReachTest extends DirectoryTestSupport {

    @Autowired
    private SweepUnit sweepUnit;

    @Autowired
    private CalendarSubscriptionService calendarSubscriptions;

    @Autowired
    private PersonalAccessTokens personalAccessTokens;

    @MockitoBean
    private MailDelivery mailDelivery;

    private final List<String> mailedTo = new CopyOnWriteArrayList<>();

    @BeforeEach
    void everybodyHasSignedInAndMailIsCollected() throws SQLException {

        asOwner("UPDATE identity_user SET signed_in = true WHERE organization_id = '%s'".formatted(company));
        when(mailDelivery.open()).thenReturn(new MailBatch() {

            @Override
            public void send(OutgoingMail mail) {

                mailedTo.add(mail.to());
            }

            @Override
            public void close() {
            }
        });
    }

    @Test
    void anUpcomingSessionIsAnnouncedToNobodyWhoIsSwitchedOff() throws SQLException {

        // given
        switched(ALICE, false);

        // when
        announceASession();

        // then
        assertThat(mailedTo).containsExactly(OLIVIA + "@example.test");
        assertThat(sentTo(OLIVIA)).isEqualTo(2);
        assertThat(sentTo(ALICE)).isZero();
    }

    @Test
    void theNextSessionIsAnnouncedToThemOnceTheyAreSwitchedOn() throws SQLException {

        // given
        switched(ALICE, false);
        announceASession();
        switched(ALICE, true);
        mailedTo.clear();

        // when
        announceASession();

        // then
        assertThat(mailedTo).containsExactlyInAnyOrder(OLIVIA + "@example.test", ALICE + "@example.test");
        assertThat(sentTo(ALICE)).isEqualTo(2);
    }

    @Test
    void theirCalendarFeedAnswersOnlyWhileTheyAreIn() throws SQLException {

        // given
        signInTo(company, ALICE);
        var feed = calendarSubscriptions.subscribe(company).url().replaceFirst("https?://[^/]+", "");
        assertThat(fetched(feed)).hasStatus(200);

        // when / then
        switched(ALICE, false);
        assertThat(fetched(feed)).hasStatus(404);
        switched(ALICE, true);
        assertThat(fetched(feed)).hasStatus(200);
    }

    @Test
    void anAgentActingForThemIsRefusedUntilTheyAreSwitchedOn() throws SQLException {

        // given
        var token = OrganizationScope.runAs(company, () -> personalAccessTokens
                .mint(new MintPersonalAccessToken(ALICE, company, "agent", Set.of("read"), null)));

        // when / then
        switched(ALICE, false);
        assertThat(calledBy(token)).hasStatus(401);
        switched(ALICE, true);
        assertThat(calledBy(token).getResponse().getStatus()).isNotIn(401, 403);
    }

    private void announceASession() throws SQLException {

        asOwner("INSERT INTO community_session (organization_id, community_id, status, scheduled_at, notes, "
                + "recording_url, created_at, updated_at, version, title, upcoming_release_at, has_time) "
                + "SELECT organization_id, id, 'SCHEDULED', now() + interval '3 days', '', '', now(), now(), 0, "
                + "'Guild evening', '%s', true FROM communities WHERE organization_id = '%s'".formatted(Instant.now(),
                        company));
        OrganizationScope.runAs(company, () -> {
            sweepUnit.produce(company);
            sweepUnit.drain(company, Instant.now().plusSeconds(60));
        });
    }

    private MvcTestResult fetched(String feed) {

        SecurityContextHolder.clearContext();
        return mvc.get().uri(feed).exchange();
    }

    private MvcTestResult calledBy(String token) {

        SecurityContextHolder.clearContext();
        return mvc.post().uri("/mcp").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content("{}").exchange();
    }

    /** By mail and on their panel, so one message is two. */
    private long sentTo(String subject) throws SQLException {

        return countAsOwner(
                "SELECT count(*) FROM communication_delivery WHERE organization_id = '%s' ".formatted(company)
                        + "AND user_id = '%s' AND status = 'SENT'".formatted(subject));
    }
}
