package dev.axonia.hub.adapter.in.web;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.AcceptedInvite;
import dev.axonia.hub.application.InviteAcceptance;
import lombok.RequiredArgsConstructor;

/** Accepting an invite is org-agnostic, like join: any authenticated identity, no org claim required. */
@RestController
@RequestMapping("/${spring.application.name}/invites")
@RequiredArgsConstructor
public class InviteAcceptController {

    private final InviteAcceptance acceptance;

    @PostMapping("/{code}/accept")
    AcceptedInvite accept(@PathVariable String code, @RequestParam(required = false) String community) {
        return acceptance.accept(code, community);
    }
}
