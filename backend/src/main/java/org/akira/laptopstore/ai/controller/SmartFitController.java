package org.akira.laptopstore.ai.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.ai.dto.SmartFitRequest;
import org.akira.laptopstore.ai.dto.SmartFitResponse;
import org.akira.laptopstore.ai.service.SmartFitService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/smartfit")
@RequiredArgsConstructor
public class SmartFitController {

    private final SmartFitService smartFitService;

    @PostMapping("/recommend")
    public SmartFitResponse recommend(@Valid @RequestBody SmartFitRequest request) {
        return smartFitService.recommend(request);
    }
}
