package org.akira.laptopstore.catalog.dto.response;

public record UploadedProductMediaResponse(
        Long id,
        String url,
        String fileName,
        String contentType,
        long size
) {
}
