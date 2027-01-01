package dev.axonia.hub.adapter.in.web;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import dev.axonia.hub.application.CommunityConversion;
import dev.axonia.hub.application.ConversionPreview;
import dev.axonia.hub.application.ConversionRequest;
import dev.axonia.hub.application.OpenedCompany;
import lombok.RequiredArgsConstructor;

/** A community becomes a company. The service decides who may ask. */
@RestController
@RequestMapping("/${spring.application.name}/hubs/{id}/conversion")
@RequiredArgsConstructor
public class ConversionController {

    private final CommunityConversion conversion;

    @GetMapping
    ConversionPreview preview(@PathVariable String id) {
        return conversion.preview(id);
    }

    @PostMapping
    OpenedCompany convert(@PathVariable String id, @Valid @RequestBody ConversionRequest request) {
        return conversion.convert(id, request);
    }
}
