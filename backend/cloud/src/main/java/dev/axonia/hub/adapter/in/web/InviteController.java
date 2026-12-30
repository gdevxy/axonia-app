package dev.axonia.hub.adapter.in.web;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.CreateInviteRequest;
import dev.axonia.hub.application.InviteService;
import dev.axonia.hub.domain.Invite;
import lombok.RequiredArgsConstructor;

/**
 * Invite-link management, exercised from inside the hub (org-scoped token). The service enforces the hub-only rule, the
 * canInviteMembers capability, and creator-or-organizer revocation.
 */
@RestController
@RequestMapping("/${spring.application.name}/hubs/{slug}/invites")
@RequiredArgsConstructor
public class InviteController {

    private final InviteService inviteService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Invite create(@PathVariable String slug, @Valid @RequestBody CreateInviteRequest request) {
        return inviteService.create(slug, request);
    }

    @GetMapping
    List<Invite> list(@PathVariable String slug) {
        return inviteService.list(slug);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@PathVariable String slug, @PathVariable Long id) {
        inviteService.revoke(slug, id);
    }
}
