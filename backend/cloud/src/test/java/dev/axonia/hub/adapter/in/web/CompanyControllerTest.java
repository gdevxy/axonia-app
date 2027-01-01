package dev.axonia.hub.adapter.in.web;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.CompanyDeletion;
import dev.axonia.hub.application.CompanyInvites;
import dev.axonia.hub.application.CompanyRenaming;
import dev.axonia.hub.application.CompanyService;
import dev.axonia.hub.application.CompanyState;
import dev.axonia.hub.application.InviteLink;
import dev.axonia.hub.application.OpenCompanyRequest;
import dev.axonia.hub.application.OpenedCompany;
import dev.axonia.hub.application.RenameCompanyRequest;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ValidationException;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@WebMvcTest(controllers = CompanyController.class)
class CompanyControllerTest extends ControllerTestSupport {

    private static final String LINK = """
            {"link":{"code":"aB3xK9pQ2fZ","expiresAt":"2027-01-07T09:00:00Z"}}
            """;

    private static final InviteLink THE_LINK = new InviteLink("aB3xK9pQ2fZ", Instant.parse("2027-01-07T09:00:00Z"));

    @MockitoBean
    private CompanyService companies;

    @MockitoBean
    private CompanyInvites invites;

    @MockitoBean
    private CompanyDeletion deletion;

    @MockitoBean
    private CompanyRenaming renaming;

    @Test
    void openingAnswersTheCompanyAndItsFirstCommunity() {

        // given
        when(companies.open(new OpenCompanyRequest("Northwind", "Platform Guild")))
                .thenReturn(new OpenedCompany("01hzco", "Northwind", "platform-guild"));

        // when
        var actual = mvc.post().uri("/axonia/companies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Northwind\",\"communityName\":\"Platform Guild\"}");

        // then
        actual.assertThat().hasStatus(HttpStatus.CREATED).bodyJson().isStrictlyEqualTo("""
                {"id":"01hzco","name":"Northwind","communitySlug":"platform-guild"}
                """);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\" \",\"communityName\":\"Guild\"}", "{\"name\":\"Northwind\"}",
            "{\"name\":\"Northwind\",\"communityName\":\"\"}", "{\"communityName\":\"Guild\"}"})
    void bothNamesAreNeeded(String body) {

        // when
        var actual = mvc.post().uri("/axonia/companies").contentType(MediaType.APPLICATION_JSON).content(body);

        // then
        actual.assertThat().hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(companies);
    }

    @Test
    void aNameHasAtMostEightyCharacters() {

        // when
        var actual = mvc.post().uri("/axonia/companies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"%s\",\"communityName\":\"Guild\"}".formatted("n".repeat(81)));

        // then
        actual.assertThat().hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theLimitIsAConflict() {

        // given
        when(companies.open(new OpenCompanyRequest("Northwind", "Guild")))
                .thenThrow(new ConflictException("owned_spaces_limit", "At most 10"));

        // when
        var actual = mvc.post().uri("/axonia/companies").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Northwind\",\"communityName\":\"Guild\"}");

        // then
        actual.assertThat().hasStatus(HttpStatus.CONFLICT).bodyJson().extractingPath("$.code")
                .isEqualTo("owned_spaces_limit");
    }

    @Test
    void theCurrentCompanySaysHowItStands() {

        // given
        when(companies.current()).thenReturn(new CompanyState(true, true, true, false));

        // when
        var actual = mvc.get().uri("/axonia/companies/current");

        // then
        actual.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"openedByPerson":true,"inviteLinks":true,"companyLogin":true,"loginConnected":false}
                """);
    }

    @Test
    void theNameIsChanged() {

        // when
        var actual = mvc.put().uri("/axonia/companies/current/name").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Southwind\"}");

        // then
        actual.assertThat().hasStatus(HttpStatus.NO_CONTENT);
        verify(renaming).rename(new RenameCompanyRequest("Southwind"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ",
            "a name of more than eighty characters, which is longer than any company may have here"})
    void aNameThatIsNoneIsRefused(String name) {

        // when
        var actual = mvc.put().uri("/axonia/companies/current/name").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"%s\"}".formatted(name));

        // then
        actual.assertThat().hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(renaming);
    }

    @Test
    void theLinksAreSwitched() {

        // when
        var actual = mvc.put().uri("/axonia/companies/current/invite-links").contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false}");

        // then
        actual.assertThat().hasStatus(HttpStatus.NO_CONTENT);
        verify(invites).switchLinks(false);
    }

    @Test
    void aSwitchWithoutAPositionIsRefused() {

        // when
        var actual = mvc.put().uri("/axonia/companies/current/invite-links").contentType(MediaType.APPLICATION_JSON)
                .content("{}");

        // then
        actual.assertThat().hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(invites);
    }

    @Test
    void theLinkIsNullWhenThereIsNone() {

        // given
        when(invites.link()).thenReturn(Optional.empty());

        // when
        var actual = mvc.get().uri("/axonia/companies/current/invite-link");

        // then
        actual.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("{\"link\":null}");
    }

    @Test
    void readingMakingAndResettingAnswerTheSameEnvelope() {

        // given
        when(invites.link()).thenReturn(Optional.of(THE_LINK));
        when(invites.linkOrNew()).thenReturn(THE_LINK);
        when(invites.reset()).thenReturn(THE_LINK);

        // when
        var read = mvc.get().uri("/axonia/companies/current/invite-link");
        var made = mvc.post().uri("/axonia/companies/current/invite-link");
        var reset = mvc.post().uri("/axonia/companies/current/invite-link/reset");

        // then
        read.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo(LINK);
        made.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo(LINK);
        reset.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo(LINK);
    }

    @Test
    void deletingHandsOverTheNameTyped() {

        // when
        var actual = mvc.delete().uri("/axonia/companies/01hzco").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Northwind\"}");

        // then
        actual.assertThat().hasStatus(HttpStatus.NO_CONTENT);
        verify(deletion).delete("01hzco", "Northwind");
    }

    @Test
    void aWrongNameIsABadRequest() {

        // given
        doThrow(new ValidationException("company_name_mismatch", "The name does not match.")).when(deletion)
                .delete("01hzco", "Southwind");

        // when
        var actual = mvc.delete().uri("/axonia/companies/01hzco").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Southwind\"}");

        // then
        actual.assertThat().hasStatus(HttpStatus.BAD_REQUEST);
    }
}
