package dev.axonia.hub.adapter.in.web;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.HubService;
import dev.axonia.hub.domain.Hub;
import lombok.RequiredArgsConstructor;

/** Accepting an invite is org-agnostic, like join: any authenticated identity, no org claim required. */
@RestController
@RequestMapping("/${spring.application.name}/invites")
@RequiredArgsConstructor
public class InviteAcceptController {

    private final HubService hubService;

    @PostMapping("/{code}/accept")
    Hub accept(@PathVariable String code) {
        return hubService.acceptInvite(code);
    }
}
