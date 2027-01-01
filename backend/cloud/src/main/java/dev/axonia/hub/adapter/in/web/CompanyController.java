package dev.axonia.hub.adapter.in.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.CompanyDeletion;
import dev.axonia.hub.application.CompanyInvites;
import dev.axonia.hub.application.CompanyRenaming;
import dev.axonia.hub.application.CompanyService;
import dev.axonia.hub.application.CompanyState;
import dev.axonia.hub.application.InviteLink;
import dev.axonia.hub.application.OpenCompanyRequest;
import dev.axonia.hub.application.OpenedCompany;
import dev.axonia.hub.application.RenameCompanyRequest;
import lombok.RequiredArgsConstructor;

/**
 * Opening a company needs nothing but a signed-in person. Everything else is about the company the caller stands in,
 * and the services decide who may.
 */
@RestController
@RequestMapping("/${spring.application.name}/companies")
@RequiredArgsConstructor
public class CompanyController {

    private final CompanyService companies;
    private final CompanyInvites invites;
    private final CompanyDeletion deletion;
    private final CompanyRenaming renaming;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OpenedCompany open(@Valid @RequestBody OpenCompanyRequest request) {
        return companies.open(request);
    }

    @GetMapping("/current")
    CompanyState current() {
        return companies.current();
    }

    @PutMapping("/current/name")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rename(@Valid @RequestBody RenameCompanyRequest request) {
        renaming.rename(request);
    }

    @PutMapping("/current/invite-links")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void switchInviteLinks(@Valid @RequestBody SwitchRequest request) {
        invites.switchLinks(request.enabled());
    }

    @GetMapping("/current/invite-link")
    LinkResponse link() {
        return new LinkResponse(invites.link().orElse(null));
    }

    @PostMapping("/current/invite-link")
    LinkResponse linkOrNew() {
        return new LinkResponse(invites.linkOrNew());
    }

    @PostMapping("/current/invite-link/reset")
    LinkResponse reset() {
        return new LinkResponse(invites.reset());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id, @Valid @RequestBody DeleteRequest request) {
        deletion.delete(id, request.name());
    }

    record SwitchRequest(@NotNull Boolean enabled) {
    }

    record LinkResponse(InviteLink link) {
    }

    record DeleteRequest(@NotNull String name) {
    }
}
