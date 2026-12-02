package org.akira.laptopstore.catalog.service.impl;

import org.akira.laptopstore.catalog.dto.response.UploadedProductMediaResponse;
import org.akira.laptopstore.catalog.entity.ProductMedia;
import org.akira.laptopstore.catalog.repository.ProductMediaRepository;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductMediaServiceImplTest {

    @Mock
    private ProductMediaRepository productMediaRepository;

    private ProductMediaServiceImpl productMediaService;

    @BeforeEach
    void setUp() {
        productMediaService = new ProductMediaServiceImpl(productMediaRepository, Optional.empty(), "https://media.example.test");
    }

    private static byte[] samplePngBytes() throws Exception {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    @Test
    @DisplayName("uploadImages: Lưu danh sách ảnh PNG hợp lệ và trả về đường dẫn /api/v1/products/media/{id}")
    void uploadImages_validPngFiles_savesAndReturnsPublicUrls() throws Exception {
        byte[] png = samplePngBytes();
        MockMultipartFile file1 = new MockMultipartFile("files", "front-view.png", "image/png", png);
        MockMultipartFile file2 = new MockMultipartFile("files", "side-view.png", "image/png", png);

        AtomicLong seq = new AtomicLong(100L);
        when(productMediaRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<ProductMedia> list = inv.getArgument(0);
            for (ProductMedia item : list) {
                item.setId(seq.incrementAndGet());
            }
            return list;
        });

        List<UploadedProductMediaResponse> uploaded = productMediaService.uploadImages(List.of(file1, file2));

        assertEquals(2, uploaded.size());
        assertEquals(101L, uploaded.get(0).id());
        assertEquals("/api/v1/products/media/101", uploaded.get(0).url());
        assertEquals("front-view.png", uploaded.get(0).fileName());
        assertEquals("image/png", uploaded.get(0).contentType());
        assertEquals("/api/v1/products/media/102", uploaded.get(1).url());
        verify(productMediaRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("uploadImages: Từ chối tệp không phải ảnh hợp lệ hoặc danh sách rỗng")
    void uploadImages_invalidOrEmpty_throwsValidationException() {
        assertThrows(ValidationException.class, () -> productMediaService.uploadImages(List.of()));

        MockMultipartFile textFile = new MockMultipartFile(
                "files", "malware.png", "image/png", "not-an-image".getBytes(StandardCharsets.UTF_8)
        );
        List<MultipartFile> invalidList = List.of(textFile);
        assertThrows(ValidationException.class, () -> productMediaService.uploadImages(invalidList));
        verifyNoInteractions(productMediaRepository);
    }

    @Test
    @DisplayName("getMedia: Không tìm thấy ảnh -> ném ResourceNotFoundException")
    void getMedia_missingId_throwsNotFound() {
        when(productMediaRepository.findById(404L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> productMediaService.getMedia(404L));
    }
}
