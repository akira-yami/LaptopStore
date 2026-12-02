package org.akira.laptopstore.catalog.controller;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.akira.laptopstore.catalog.service.ProductMediaService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class ProductMediaController {

    private final ProductMediaService productMediaService;

    @PostMapping(value = "/api/v1/admin/products/images/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<UploadedProductMediaResponse>> uploadImages(
            @RequestPart("files") List<MultipartFile> files
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(productMediaService.uploadImages(files));
    }

    @GetMapping("/api/v1/products/media/{mediaId}")
    public ResponseEntity<byte[]> getMedia(@PathVariable Long mediaId) {
        ProductMediaService.MediaBinary binary = productMediaService.getMedia(mediaId);
        if (binary.redirect() != null) {
            return ResponseEntity.status(HttpStatus.TEMPORARY_REDIRECT)
                    .location(binary.redirect())
                    .cacheControl(CacheControl.noStore())
                    .build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(binary.contentType()))
                .cacheControl(binary.draft() ? CacheControl.noStore() : CacheControl.maxAge(Duration.ofDays(365)).cachePublic())
                .body(binary.content());
    }
}
