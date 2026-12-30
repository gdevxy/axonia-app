package dev.axonia.hub.adapter.in.web;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.CreateHubRequest;
import dev.axonia.hub.application.HubService;
import dev.axonia.hub.domain.Hub;
import lombok.RequiredArgsConstructor;

/**
 * Hub lifecycle endpoints. Create and join are org-agnostic — any authenticated identity, no org claim required. Delete
 * requires standing in the hub with an org-scoped token; the service enforces the permission.
 */
@RestController
@RequestMapping("/${spring.application.name}/hubs")
@RequiredArgsConstructor
public class HubController {

    private final HubService hubService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Hub create(@Valid @RequestBody CreateHubRequest request) {
        return hubService.create(request);
    }

    @PostMapping("/{id}/join")
    Hub join(@PathVariable String id) {
        return hubService.join(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        hubService.delete(id);
    }
}
