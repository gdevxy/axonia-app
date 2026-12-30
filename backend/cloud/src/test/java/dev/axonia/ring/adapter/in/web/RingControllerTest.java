package dev.axonia.ring.adapter.in.web;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import dev.axonia.ControllerTestSupport;
import dev.axonia.ring.application.Rings;
import dev.axonia.ring.domain.Ring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

@WebMvcTest(controllers = RingController.class)
class RingControllerTest extends ControllerTestSupport {

    @MockitoBean
    private Rings rings;

    @Test
    void resolvesEverybodysRingInOneCallAndLeavesOutWhoeverWearsNone() {

        // given
        when(rings.among(List.of("alice", "nobody"))).thenReturn(Map.of("alice", Ring.TEAL));

        // when
        var actual = mvc.get().uri("/axonia/rings").param("ids", "alice,nobody").with(inAnOrganization());

        // then
        actual.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("""
                [{"subject":"alice","ring":"TEAL"}]
                """);
    }

    @Test
    void refusesMoreThanAHundredIds() {

        // given
        var tooMany = IntStream.range(0, 101).mapToObj(index -> "member-" + index).collect(Collectors.joining(","));

        // when
        var actual = mvc.get().uri("/axonia/rings").param("ids", tooMany).with(inAnOrganization());

        // then
        actual.assertThat().hasStatus(400).bodyJson().extractingPath("$.code").isEqualTo("too_many_ids");
        verifyNoInteractions(rings);
    }

    @Test
    void ringsAreReadableWithNoOrganization() {

        // given
        when(rings.among(List.of("alice"))).thenReturn(Map.of("alice", Ring.FERN));

        // when
        var actual = mvc.get().uri("/axonia/rings").param("ids", "alice").with(inNoOrganization());

        // then
        actual.assertThat().hasStatusOk().bodyJson().extractingPath("$[0].ring").isEqualTo("FERN");
    }

    @Test
    void showsTheCallersOwnRing() {

        // given
        when(rings.wornBy("alice")).thenReturn(Optional.of(Ring.GOLD));

        // when
        var actual = mvc.get().uri("/axonia/me/ring").with(inNoOrganization());

        // then
        actual.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"ring":"GOLD"}
                """);
    }

    @Test
    void wearingNoRingIsAnExplicitNull() {

        // given
        when(rings.wornBy("alice")).thenReturn(Optional.empty());

        // when
        var actual = mvc.get().uri("/axonia/me/ring").with(inNoOrganization());

        // then
        actual.assertThat().hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"ring":null}
                """);
    }

    @Test
    void aChosenRingIsStoredForTheCaller() {

        // when
        var actual = mvc.put().uri("/axonia/me/ring").with(inNoOrganization()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ring\":\"TEAL\"}").exchange();

        // then
        assertThat(actual).hasStatus(204);
        verify(rings).choose("alice", Ring.TEAL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"ring\":\"PLATINUM\"}", "{\"ring\":null}", "{}"})
    void anUnknownOrMissingRingIsRefused(String body) {

        // when
        var actual = mvc.put().uri("/axonia/me/ring").with(inNoOrganization()).contentType(MediaType.APPLICATION_JSON)
                .content(body);

        // then
        actual.assertThat().hasStatus(400);
        verifyNoInteractions(rings);
    }

    @Test
    void aRingIsTakenOff() {

        // when
        var actual = mvc.delete().uri("/axonia/me/ring").with(inNoOrganization()).exchange();

        // then
        assertThat(actual).hasStatus(204);
        verify(rings).takeOff("alice");
    }

    private static RequestPostProcessor inAnOrganization() {

        return jwt().jwt(token -> token.subject("alice").claim("org", "guild"));
    }

    private static RequestPostProcessor inNoOrganization() {

        return jwt().jwt(token -> token.subject("alice"));
    }
}
