package dev.axonia.hub.adapter.in.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.PublicHubSummary;
import dev.axonia.hub.application.PublicHubs;
import lombok.RequiredArgsConstructor;

/**
 * The anonymous public-hub directory. Lives OUTSIDE /axonia on purpose: the existing security chain permits everything
 * outside the app prefix (SCIM precedent), and an anonymous connection sets no app.current_org - row visibility comes
 * solely from the public-hub RLS SELECT policies, so this can never leak org-scoped content.
 */
@RestController
@RequestMapping("/public/hubs")
@RequiredArgsConstructor
public class PublicHubController {

    private final PublicHubs publicHubs;

    @GetMapping
    List<PublicHubSummary> directory(@RequestParam(defaultValue = "") String q) {
        return publicHubs.directory(q);
    }

    @GetMapping("/{address}")
    PublicHubSummary preview(@PathVariable String address) {
        return publicHubs.preview(address);
    }
}
