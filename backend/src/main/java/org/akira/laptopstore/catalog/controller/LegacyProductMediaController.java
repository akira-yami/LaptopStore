package org.akira.laptopstore.catalog.controller;

import java.net.URI;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LegacyProductMediaController {

    private final String baseUrl;

    LegacyProductMediaController(@Value("${app.media-base-url}") String baseUrl) {
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
    }

    @RequestMapping(path = "/uploads/**", method = {RequestMethod.GET, RequestMethod.HEAD})
    ResponseEntity<Void> redirect(HttpServletRequest request) {
        String uploadPath = request.getRequestURI().substring(request.getContextPath().length());
        return ResponseEntity.status(HttpStatus.TEMPORARY_REDIRECT)
                .location(URI.create(baseUrl + uploadPath))
                .build();
    }
}
