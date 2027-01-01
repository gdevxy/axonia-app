package dev.axonia.hub.adapter.in.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.CompanyNotice;
import dev.axonia.hub.application.CompanyNotices;
import lombok.RequiredArgsConstructor;

/** The caller's own notice, and never anybody else's. */
@RestController
@RequestMapping("/${spring.application.name}/companies/current/notice")
@RequiredArgsConstructor
public class CompanyNoticeController {

    private final CompanyNotices notices;

    @GetMapping
    NoticeResponse mine() {
        return new NoticeResponse(notices.mine().orElse(null));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void seen() {
        notices.seen();
    }

    record NoticeResponse(CompanyNotice notice) {
    }
}
