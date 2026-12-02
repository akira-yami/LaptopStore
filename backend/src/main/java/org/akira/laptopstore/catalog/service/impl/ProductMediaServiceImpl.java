package org.akira.laptopstore.catalog.service.impl;

import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.akira.laptopstore.catalog.entity.ProductMedia;
import org.akira.laptopstore.catalog.repository.ProductMediaRepository;
import org.akira.laptopstore.catalog.service.ProductMediaService;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class ProductMediaServiceImpl implements ProductMediaService {

    static final int MAX_FILES_PER_REQUEST = 10;
    static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;
    private static final long MAX_IMAGE_PIXELS = 25_000_000L;
    private static final String MEDIA_PUBLIC_PREFIX = "/api/v1/products/media/";

    private final ProductMediaRepository productMediaRepository;
    private final Optional<R2CatalogMediaStorage> r2;
    private final String mediaBaseUrl;

    public ProductMediaServiceImpl(ProductMediaRepository productMediaRepository,
            Optional<R2CatalogMediaStorage> r2, @Value("${app.media-base-url}") String mediaBaseUrl) {
        this.productMediaRepository = productMediaRepository;
        this.r2 = r2;
        this.mediaBaseUrl = mediaBaseUrl.replaceAll("/+$", "");
    }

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
                    .stagedForR2(r2.isPresent())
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
        URI redirect = media.getStorageKey() == null ? null : URI.create(mediaBaseUrl + "/" + media.getStorageKey());
        return new MediaBinary(media.getContentType(), media.getContent(), redirect, media.isStagedForR2());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public String attachProductImage(Long productId, String url) {
        return attach(url, "uploads/products/" + productId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public String attachBrandLogo(Long brandId, String url) {
        return attach(url, "images/brands/" + brandId);
    }

    private String attach(String url, String destination) {
        if (r2.isEmpty() || url == null || !url.startsWith(MEDIA_PUBLIC_PREFIX)) return url;
        long mediaId;
        try {
            mediaId = Long.parseLong(URI.create(url).getPath().substring(MEDIA_PUBLIC_PREFIX.length()));
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("Đường dẫn ảnh tải lên không hợp lệ");
        }
        ProductMedia media = productMediaRepository.findByIdForUpdate(mediaId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh tải lên với ID: " + mediaId));
        if (media.getStorageKey() != null) return "/" + media.getStorageKey();
        if (!media.isStagedForR2()) return url;

        R2CatalogMediaStorage storage = r2.orElseThrow();
        String extension = switch (media.getContentType()) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw new ValidationException("Định dạng ảnh không được hỗ trợ");
        };
        String key = destination + "/" + UUID.randomUUID() + "." + extension;
        // Register before PUT to cover a timeout whose write already reached R2.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) storage.deleteAfterRollback(key);
            }
        });
        storage.put(key, media.getContentType(), media.getContent());
        media.setStorageKey(key);
        media.setContent(null);
        media.setStagedForR2(false);
        return "/" + key;
    }

    @Scheduled(cron = "0 20 * * * *", zone = "UTC")
    @Transactional
    public void expireR2Drafts() {
        if (r2.isPresent()) productMediaRepository.deleteExpiredR2Drafts(Instant.now().minus(Duration.ofDays(7)));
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
