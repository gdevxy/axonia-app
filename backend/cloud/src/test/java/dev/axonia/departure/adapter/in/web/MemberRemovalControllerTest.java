package dev.axonia.departure.adapter.in.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.departure.domain.MembershipStanding;
import dev.axonia.departure.domain.MembershipState;
import dev.axonia.shared.adapter.in.web.GlobalExceptionHandler;
import dev.axonia.shared.api.error.ConflictException;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@MockitoSettings
class MemberRemovalControllerTest {

    @Mock
    private MemberRemovals removals;

    private MockMvcTester mvc;

    @BeforeEach
    void setUp() {

        mvc = MockMvcTester.create(MockMvcBuilders.standaloneSetup(new MemberRemovalController(removals))
                .addPlaceholderValue("spring.application.name", "axonia")
                .setControllerAdvice(new GlobalExceptionHandler()).build());
    }

    @Test
    void aMembershipSaysWhatRemovingWouldMeet() {

        // given
        when(removals.standingOf("alice")).thenReturn(
                MembershipStanding.builder().state(MembershipState.PRESENT).resettableInvites(true).build());

        // when / then
        mvc.get().uri("/axonia/members/alice/membership").assertThat().hasStatus(200).bodyJson().isStrictlyEqualTo("""
                {"state":"PRESENT","directoryManaged":false,"lastOwner":false,"resettableInvites":true}
                """);
    }

    @Test
    void removingAnswersWithoutContent() {

        // when
        mvc.post().uri("/axonia/members/alice/removal").contentType(MediaType.APPLICATION_JSON)
                .content("{\"resetInvites\":true}").assertThat().hasStatus(204);

        // then
        verify(removals).remove("alice", true);
    }

    @Test
    void removingWithoutSayingWhetherToResetTheLinksIsRefused() {

        // when
        mvc.post().uri("/axonia/members/alice/removal").contentType(MediaType.APPLICATION_JSON).content("{}")
                .assertThat().hasStatus(400);

        // then
        verifyNoInteractions(removals);
    }

    @Test
    void aRefusalCarriesItsCode() {

        // given
        doThrow(new ConflictException("last_owner", "At least one person must keep the Owner role.")).when(removals)
                .remove("olivia", false);

        // when / then
        mvc.post().uri("/axonia/members/olivia/removal").contentType(MediaType.APPLICATION_JSON)
                .content("{\"resetInvites\":false}").assertThat().hasStatus(409).bodyText().contains("last_owner");
    }

    @Test
    void lettingBackInAnswersWithoutContent() {

        // when
        mvc.delete().uri("/axonia/members/alice/removal").assertThat().hasStatus(204);

        // then
        verify(removals).letBackIn("alice");
    }

    @Test
    void leavingAnswersWithoutContent() {

        // when
        mvc.delete().uri("/axonia/me/membership").assertThat().hasStatus(204);

        // then
        verify(removals).leave();
    }
}
