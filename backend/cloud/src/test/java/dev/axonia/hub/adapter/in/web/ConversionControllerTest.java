package dev.axonia.hub.adapter.in.web;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.CommunityConversion;
import dev.axonia.hub.application.CommunityMember;
import dev.axonia.hub.application.ConversionPreview;
import dev.axonia.hub.application.ConversionRequest;
import dev.axonia.hub.application.MembersChangedException;
import dev.axonia.hub.application.OpenedCompany;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.ValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@WebMvcTest(controllers = ConversionController.class)
class ConversionControllerTest extends ControllerTestSupport {

    private static final String URI = "/axonia/hubs/01hzco/conversion";

    private static final CommunityMember ALICE = CommunityMember.builder().userId("alice").displayName("Alice")
            .joinedAt(Instant.parse("2027-01-01T09:00:00Z")).build();

    @MockitoBean
    private CommunityConversion conversion;

    @Test
    void theListIsAnsweredWithTheCommunity() {

        // given
        when(conversion.preview("01hzco"))
                .thenReturn(new ConversionPreview("Platform Guild", HubVisibility.PUBLIC, List.of(ALICE)));

        // when
        var actual = mvc.get().uri(URI).exchange();

        // then
        assertThat(actual).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"communityName":"Platform Guild","visibility":"PUBLIC","members":[{"userId":"alice",
                "displayName":"Alice","avatarUrl":null,"joinedAt":"2027-01-01T09:00:00Z","owner":false}]}
                """);
    }

    @Test
    void theCompanyIsAnswered() {

        // given
        when(conversion.convert("01hzco", new ConversionRequest("Northwind", Set.of("alice", "bob"), Set.of("bob"))))
                .thenReturn(new OpenedCompany("01hzco", "Northwind", "01hzco"));

        // when
        var actual = posted("{\"companyName\":\"Northwind\",\"seen\":[\"alice\",\"bob\"],\"removed\":[\"bob\"]}");

        // then
        assertThat(actual).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"id":"01hzco","name":"Northwind","communitySlug":"01hzco"}
                """);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"companyName\":\" \",\"seen\":[],\"removed\":[]}", "{\"seen\":[],\"removed\":[]}",
            "{\"companyName\":\"Northwind\",\"removed\":[]}", "{\"companyName\":\"Northwind\",\"seen\":[]}",
            "{\"companyName\":\"Northwind\",\"seen\":[null],\"removed\":[]}"})
    void aNameAndBothListsAreNeeded(String body) {

        // when / then
        assertThat(posted(body)).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(conversion);
    }

    @Test
    void aNameHasAtMostEightyCharactersAsWhenOpeningACompany() {

        // given
        var body = "{\"companyName\":\"%s\",\"seen\":[],\"removed\":[]}";

        // when / then
        assertThat(posted(body.formatted("n".repeat(81)))).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(conversion);
        assertThat(posted(body.formatted("n".repeat(80)))).hasStatusOk();
    }

    @Test
    void membersWhoChangedAreAnsweredBesideTheCode() {

        // given
        when(conversion.convert(eq("01hzco"), any())).thenThrow(new MembersChangedException(List.of(ALICE)));

        // when
        var actual = posted("{\"companyName\":\"Northwind\",\"seen\":[],\"removed\":[]}");

        // then
        assertThat(actual).hasStatus(HttpStatus.CONFLICT).bodyJson().isLenientlyEqualTo("""
                {"status":409,"code":"members_changed","members":[{"userId":"alice","displayName":"Alice",
                "avatarUrl":null,"joinedAt":"2027-01-01T09:00:00Z","owner":false}]}
                """);
    }

    @Test
    void refusalsKeepTheirStatus() {

        // given
        when(conversion.convert(eq("01hzco"), any())).thenThrow(new ForbiddenException("Only an Owner"))
                .thenThrow(new ValidationException("removed_not_seen", "Only members who were seen"));
        var body = "{\"companyName\":\"Northwind\",\"seen\":[],\"removed\":[]}";

        // when / then
        assertThat(posted(body)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(posted(body)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    private MvcTestResult posted(String body) {

        return mvc.post().uri(URI).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }
}
