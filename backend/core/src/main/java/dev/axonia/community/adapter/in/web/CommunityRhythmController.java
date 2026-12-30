package dev.axonia.community.adapter.in.web;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.community.api.CommunityRhythm;
import dev.axonia.community.application.CommunityRhythmService;
import lombok.RequiredArgsConstructor;

/** Beside the lobby, so its literal path cannot shadow a community slug. */
@RestController
@RequestMapping("/${spring.application.name}/lobby/rhythm")
@RequiredArgsConstructor
class CommunityRhythmController {

    private final CommunityRhythmService communityRhythmService;

    @GetMapping
    List<CommunityRhythm> rhythm() {

        return communityRhythmService.rhythm();
    }
}
