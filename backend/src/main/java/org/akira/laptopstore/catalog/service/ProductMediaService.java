package org.akira.laptopstore.catalog.service;

import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.List;

public interface ProductMediaService {

    record MediaBinary(String contentType, byte[] content, URI redirect, boolean draft) {
        public MediaBinary(String contentType, byte[] content) {
            this(contentType, content, null, false);
        }
    }

    List<UploadedProductMediaResponse> uploadImages(List<MultipartFile> files);

    String attachProductImage(Long productId, String url);

    String attachBrandLogo(Long brandId, String url);

    MediaBinary getMedia(Long mediaId);
}
