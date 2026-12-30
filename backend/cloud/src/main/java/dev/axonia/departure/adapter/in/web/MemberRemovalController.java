package dev.axonia.departure.adapter.in.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.departure.application.MemberRemovals;
import dev.axonia.departure.domain.MembershipStanding;
import lombok.RequiredArgsConstructor;

/** Memberships of the current Organization: an Owner ends or restores one, and anybody ends their own. */
@RestController
@RequestMapping("/${spring.application.name}")
@RequiredArgsConstructor
public class MemberRemovalController {

    private final MemberRemovals removals;

    @GetMapping("/members/{userId}/membership")
    MembershipStanding membership(@PathVariable String userId) {

        return removals.standingOf(userId);
    }

    @PostMapping("/members/{userId}/removal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable String userId, @Valid @RequestBody RemovalRequest request) {

        removals.remove(userId, request.resetInvites());
    }

    @DeleteMapping("/members/{userId}/removal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void letBackIn(@PathVariable String userId) {

        removals.letBackIn(userId);
    }

    @DeleteMapping("/me/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave() {

        removals.leave();
    }

    record RemovalRequest(@NotNull Boolean resetInvites) {
    }
}
