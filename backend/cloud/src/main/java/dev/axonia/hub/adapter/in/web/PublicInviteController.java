package dev.axonia.hub.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.InvitePreview;
import dev.axonia.hub.application.InviteService;
import lombok.RequiredArgsConstructor;

/**
 * The anonymous invite preview. Lives OUTSIDE /axonia like /public/hubs: the security chain permits everything outside
 * the app prefix, and holding a valid code is what authorizes the scoped read of the hub's card. Anything short of a
 * valid code is a uniform 404, so dead links leak nothing.
 */
@RestController
@RequestMapping("/public/invites")
@RequiredArgsConstructor
public class PublicInviteController {

    private final InviteService inviteService;

    @GetMapping("/{code}")
    InvitePreview preview(@PathVariable String code) {
        return inviteService.preview(code);
    }
}
