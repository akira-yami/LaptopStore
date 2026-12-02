package org.akira.laptopstore.catalog.service;

import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ProductMediaService {

    record MediaBinary(String contentType, byte[] content) {
    }

    List<UploadedProductMediaResponse> uploadImages(List<MultipartFile> files);

    MediaBinary getMedia(Long mediaId);
}
