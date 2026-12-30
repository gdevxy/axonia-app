package dev.axonia.expertise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.expertise.application.CommunityStrandsService;
import dev.axonia.expertise.domain.CommunityStrands;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/${spring.application.name}/communities/{slug}/strands")
@RequiredArgsConstructor
class CommunityStrandsController {

    private final CommunityStrandsService communityStrandsService;

    @GetMapping
    CommunityStrands strands(@PathVariable String slug) {

        return communityStrandsService.strands(slug);
    }
}
