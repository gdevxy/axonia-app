package dev.axonia.ring.adapter.in.web;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.axonia.ring.application.Rings;
import dev.axonia.ring.domain.Ring;
import dev.axonia.shared.api.error.ValidationException;
import dev.axonia.shared.api.security.CurrentToken;
import lombok.RequiredArgsConstructor;

/**
 * Everybody's rings, and the caller's own. Authorized on {@link CurrentToken#subject()} alone, so a person acting in no
 * Organization reaches it too.
 */
@RestController
@RequestMapping("/${spring.application.name}")
@RequiredArgsConstructor
public class RingController {

    /** The ceiling {@code GET /users} sets, because both calls resolve the same page's worth of people. */
    private static final int MAX_IDS = 100;

    private final Rings rings;

    @GetMapping("/rings")
    List<WornRing> rings(@RequestParam List<String> ids) {

        if (ids.size() > MAX_IDS) {
            throw new ValidationException("too_many_ids", "At most " + MAX_IDS + " ids can be resolved per request");
        }
        return rings.among(ids).entrySet().stream().map(worn -> new WornRing(worn.getKey(), worn.getValue())).toList();
    }

    @GetMapping("/me/ring")
    OwnRing own() {

        return new OwnRing(rings.wornBy(CurrentToken.subject()).orElse(null));
    }

    @PutMapping("/me/ring")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void choose(@Valid @RequestBody RingChoice choice) {

        rings.choose(CurrentToken.subject(), choice.ring());
    }

    @DeleteMapping("/me/ring")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void takeOff() {

        rings.takeOff(CurrentToken.subject());
    }

    /** {@code null} says the caller wears no ring. */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    record OwnRing(Ring ring) {
    }

    record RingChoice(@NotNull Ring ring) {
    }
}
