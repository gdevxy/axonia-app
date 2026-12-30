package dev.axonia.hub.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.axonia.ControllerTestSupport;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.domain.Hub;
import dev.axonia.hub.domain.HubVisibility;
import dev.axonia.shared.api.error.ConflictException;
import dev.axonia.shared.api.error.ForbiddenException;
import dev.axonia.shared.api.error.NotFoundException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@WebMvcTest(controllers = HubController.class)
class HubControllerTest extends ControllerTestSupport {

    @MockitoBean
    private HubService hubService;

    @Test
    void create_returnsCreatedHub() throws tools.jackson.core.JacksonException {

        // given
        var hub = new Hub("rust-practitioners", "rust-practitioners", "Rust Practitioners", HubVisibility.PUBLIC,
                "For Rustaceans", 1L);
        when(hubService.create(any())).thenReturn(hub);

        // when
        var actual = mvc.post().uri("/axonia/hubs").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Rust Practitioners\",\"tagline\":\"For Rustaceans\",\"visibility\":\"PUBLIC\"}");

        // then
        actual.assertThat().hasStatus(HttpStatus.CREATED).bodyJson().isEqualTo(jsonMapper.writeValueAsString(hub));
    }

    @Test
    void create_rejectsBlankName() {

        // when
        var actual = mvc.post().uri("/axonia/hubs").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\",\"visibility\":\"PUBLIC\"}");

        // then
        actual.assertThat().hasStatus(400);
    }

    @Test
    void join_returnsJoinedHub() throws tools.jackson.core.JacksonException {

        // given
        var hub = new Hub("rust-practitioners", "rust-practitioners", "Rust Practitioners", HubVisibility.PUBLIC,
                "For Rustaceans", 2L);
        when(hubService.join("rust-practitioners")).thenReturn(hub);

        // when
        var actual = mvc.post().uri("/axonia/hubs/{id}/join", "rust-practitioners");

        // then
        actual.assertThat().hasStatus(HttpStatus.OK).bodyJson().isEqualTo(jsonMapper.writeValueAsString(hub));
        actual.assertThat().bodyJson().extractingPath("$.id").isEqualTo("rust-practitioners");
        actual.assertThat().bodyJson().extractingPath("$.address").isEqualTo("rust-practitioners");
    }

    @Test
    void create_reportsTakenAddressAsConflict() {

        // given
        when(hubService.create(any())).thenThrow(
                new ConflictException("HUB_ADDRESS_TAKEN", "A community with the address 'default' already exists"));

        // when
        var actual = mvc.post().uri("/axonia/hubs").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Default\",\"visibility\":\"PUBLIC\"}");

        // then
        actual.assertThat().hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("HUB_ADDRESS_TAKEN");
    }

    @Test
    void join_reportsRepeatJoinAsConflict() {

        // given
        when(hubService.join("rust-practitioners"))
                .thenThrow(new ConflictException("ALREADY_MEMBER", "Already a member of this hub"));

        // when
        var actual = mvc.post().uri("/axonia/hubs/{id}/join", "rust-practitioners");

        // then
        actual.assertThat().hasStatus(409).bodyJson().extractingPath("$.code").isEqualTo("ALREADY_MEMBER");
    }

    @Test
    void join_reportsUnknownHubAsNotFound() {

        // given
        when(hubService.join("secret-hub")).thenThrow(new NotFoundException("Hub not found: secret-hub"));

        // when
        var actual = mvc.post().uri("/axonia/hubs/{id}/join", "secret-hub");

        // then
        actual.assertThat().hasStatus(404);
    }

    @Test
    void delete_delegatesToHubServiceAndReturnsNoContent() {

        // when
        var actual = mvc.delete().uri("/axonia/hubs/{id}", "rust-practitioners");

        // then
        actual.assertThat().hasStatus(HttpStatus.NO_CONTENT);
        verify(hubService).delete("rust-practitioners");
    }

    @Test
    void delete_reportsMissingPermissionAsForbidden() {

        // given
        doThrow(new ForbiddenException("Missing permission: organization:delete")).when(hubService)
                .delete("rust-practitioners");

        // when
        var actual = mvc.delete().uri("/axonia/hubs/{id}", "rust-practitioners");

        // then
        actual.assertThat().hasStatus(403);
    }
}
