package org.akira.laptopstore.catalog.service.impl;

import lombok.RequiredArgsConstructor;
import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.akira.laptopstore.catalog.entity.ProductMedia;
import org.akira.laptopstore.catalog.repository.ProductMediaRepository;
import org.akira.laptopstore.catalog.service.ProductMediaService;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ProductMediaServiceImpl implements ProductMediaService {

    static final int MAX_FILES_PER_REQUEST = 10;
    static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    private static final long MAX_IMAGE_PIXELS = 25_000_000L;
    private static final String MEDIA_PUBLIC_PREFIX = "/api/v1/products/media/";

    private final ProductMediaRepository productMediaRepository;

    @Override
    @Transactional
    public List<UploadedProductMediaResponse> uploadImages(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new ValidationException("Vui lòng chọn ít nhất một tệp ảnh sản phẩm");
        }
        if (files.size() > MAX_FILES_PER_REQUEST) {
            throw new ValidationException("Chỉ có thể tải lên tối đa " + MAX_FILES_PER_REQUEST + " ảnh mỗi lần");
        }

        List<ProductMedia> entities = new ArrayList<>(files.size());
        Instant now = Instant.now();
        for (MultipartFile file : files) {
            ValidatedImage validated = validateImage(file);
            entities.add(ProductMedia.builder()
                    .contentType(validated.contentType())
                    .originalFilename(sanitizeFilename(file.getOriginalFilename(), validated.extension()))
                    .fileSize((long) validated.content().length)
                    .content(validated.content())
                    .createdAt(now)
                    .build());
        }

        List<ProductMedia> saved = productMediaRepository.saveAll(entities);
        return saved.stream()
                .map(media -> new UploadedProductMediaResponse(
                        media.getId(),
                        MEDIA_PUBLIC_PREFIX + media.getId(),
                        media.getOriginalFilename(),
                        media.getContentType(),
                        media.getFileSize()
                ))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MediaBinary getMedia(Long mediaId) {
        ProductMedia media = productMediaRepository.findById(mediaId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh sản phẩm với ID: " + mediaId));
        return new MediaBinary(media.getContentType(), media.getContent());
    }

    private ValidatedImage validateImage(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_IMAGE_BYTES) {
            throw new ValidationException("Mỗi ảnh sản phẩm phải là tệp JPEG, PNG hoặc WebP tối đa 5 MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ValidationException("Không đọc được tệp ảnh sản phẩm");
        }

        if (isWebp(bytes)) {
            return new ValidatedImage("image/webp", "webp", bytes);
        }

        try (var stream = new ByteArrayInputStream(bytes);
             var input = new MemoryCacheImageInputStream(stream)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new ValidationException("Ảnh sản phẩm phải có định dạng JPEG, PNG hoặc WebP hợp lệ");
            }
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                String contentType;
                String extension;
                switch (format) {
                    case "jpeg" -> {
                        contentType = "image/jpeg";
                        extension = "jpg";
                    }
                    case "png" -> {
                        contentType = "image/png";
                        extension = "png";
                    }
                    case "webp" -> {
                        contentType = "image/webp";
                        extension = "webp";
                    }
                    default -> throw new ValidationException("Ảnh sản phẩm phải có định dạng JPEG, PNG hoặc WebP hợp lệ");
                }
                reader.setInput(input, true, true);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_IMAGE_PIXELS) {
                    throw new ValidationException("Kích thước ảnh vượt quá giới hạn cho phép");
                }
                reader.read(0);
                return new ValidatedImage(contentType, extension, bytes);
            } finally {
                reader.dispose();
            }
        } catch (IOException ex) {
            throw new ValidationException("Tệp ảnh sản phẩm không hợp lệ hoặc bị hỏng");
        }
    }

    private boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
    }

    private String sanitizeFilename(String original, String fallbackExt) {
        if (!StringUtils.hasText(original)) {
            return "product-image." + fallbackExt;
        }
        String cleaned = original.replace('\\', '/');
        int slash = cleaned.lastIndexOf('/');
        String base = slash >= 0 ? cleaned.substring(slash + 1) : cleaned;
        base = base.trim();
        if (base.isEmpty()) {
            return "product-image." + fallbackExt;
        }
        return base.length() > 255 ? base.substring(base.length() - 255) : base;
    }

    private record ValidatedImage(String contentType, String extension, byte[] content) {
    }
}
