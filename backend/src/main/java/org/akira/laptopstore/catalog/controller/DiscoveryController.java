package org.akira.laptopstore.catalog.controller;

import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.catalog.dto.response.DiscoverySuggestionResponse;
import org.akira.laptopstore.catalog.service.DiscoveryService;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/discovery")
@RequiredArgsConstructor
@Validated
public class DiscoveryController {

    private final DiscoveryService discoveryService;

    @GetMapping("/suggestions")
    public ResponseEntity<DiscoverySuggestionResponse> suggestions(
            @RequestParam(value = "q", required = false)
            @Size(max = 120, message = "Từ khóa tối đa 120 ký tự") String q
    ) {
        return ResponseEntity.ok(discoveryService.suggest(q));
    }
}
