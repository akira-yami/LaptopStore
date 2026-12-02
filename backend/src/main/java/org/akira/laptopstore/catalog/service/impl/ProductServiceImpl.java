package org.akira.laptopstore.catalog.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.akira.laptopstore.catalog.dto.request.CreateProductRequest;
import org.akira.laptopstore.catalog.dto.request.ProductSearchCriteria;
import org.akira.laptopstore.catalog.dto.request.UpdateProductImageRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateProductRequest;
import org.akira.laptopstore.catalog.dto.request.UpdateProductSpecificationRequest;
import org.akira.laptopstore.catalog.dto.response.ProductImageDto;
import org.akira.laptopstore.catalog.dto.response.ProductResponse;
import org.akira.laptopstore.catalog.dto.response.ProductSpecificationDto;
import org.akira.laptopstore.catalog.dto.response.ProductSummaryResponse;
import org.akira.laptopstore.catalog.dto.response.PublicProductResponse;
import org.akira.laptopstore.catalog.entity.Brand;
import org.akira.laptopstore.catalog.entity.Category;
import org.akira.laptopstore.catalog.entity.Product;
import org.akira.laptopstore.catalog.entity.ProductImage;
import org.akira.laptopstore.catalog.entity.ProductSpecification;
import org.akira.laptopstore.catalog.event.CatalogProductChangedEvent;
import org.akira.laptopstore.catalog.mapper.ProductMapper;
import org.akira.laptopstore.catalog.repository.BrandRepository;
import org.akira.laptopstore.catalog.repository.CategoryRepository;
import org.akira.laptopstore.catalog.repository.ProductDiscoveryRepository;
import org.akira.laptopstore.catalog.repository.ProductImageRepository;
import org.akira.laptopstore.catalog.repository.ProductRepository;
import org.akira.laptopstore.catalog.repository.ProductSpecificationRepository;
import org.akira.laptopstore.catalog.repository.ProductSpecs;
import org.akira.laptopstore.catalog.repository.ProductVariantRepository;
import org.akira.laptopstore.catalog.service.ProductMediaService;
import org.akira.laptopstore.catalog.service.ProductService;
import org.akira.laptopstore.exception.BusinessException;
import org.akira.laptopstore.exception.ResourceNotFoundException;
import org.akira.laptopstore.exception.ValidationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
// import org.springframework.data.domain.PageRequest;
// import org.springframework.data.domain.Sort;
import org.springframework.util.StringUtils;

@Service
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;

    // Thêm dòng này để "tiêm" ProductVariantRepository vào
    private final ProductVariantRepository productVariantRepository;
    private final ProductMapper productMapper;

    private final ProductImageRepository productImageRepository;
    private final ProductSpecificationRepository productSpecificationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ProductDiscoveryRepository productDiscoveryRepository;

    private final ProductMediaService productMediaService;

    public ProductServiceImpl(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository,
            ProductVariantRepository productVariantRepository,
            ProductMapper productMapper,
            ProductImageRepository productImageRepository,
            ProductSpecificationRepository productSpecificationRepository,
            ApplicationEventPublisher eventPublisher,
            ProductDiscoveryRepository productDiscoveryRepository,
            ProductMediaService productMediaService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
        this.productVariantRepository = productVariantRepository;
        this.productMapper = productMapper;
        this.productImageRepository = productImageRepository;
        this.productSpecificationRepository = productSpecificationRepository;
        this.eventPublisher = eventPublisher;
        this.productDiscoveryRepository = productDiscoveryRepository;
        this.productMediaService = productMediaService;
    }

    @Override
    @Transactional
    public Product createProduct(CreateProductRequest request) {
        if (StringUtils.hasText(request.getSku())) {
            String normalizedSku = request.getSku().trim().toUpperCase(java.util.Locale.ROOT);
            if (productVariantRepository.existsBySku(normalizedSku)) {
                throw new BusinessException(
                        org.springframework.http.HttpStatus.BAD_REQUEST,
                        "SKU_ALREADY_EXISTS",
                        "Mã SKU '" + normalizedSku + "' đã tồn tại trong hệ thống. Vui lòng nhập mã khác!");
            }
        }

        // 1. Chặn đứng lỗi Foreign Key ngay tại đây!
        validateBrandAndCategoryExists(request.getBrandId(), request.getCategoryId());

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy Category với ID: " + request.getCategoryId()));

        Brand brand = brandRepository.findById(request.getBrandId())
                .orElseThrow(
                        () -> new ResourceNotFoundException("Không tìm thấy Brand với ID: " + request.getBrandId()));

        // Mapping dữ liệu từ DTO sang Entity. Không map sku và price ở đây vì nó của
        // Variant
        Product product = Product.builder()
                .name(request.getName())
                .description(request.getDescription())
                .category(category)
                .brand(brand)
                .status("ACTIVE") // Lưu dưới dạng String theo chuẩn của Entity
                .build();

        Product saved = productRepository.save(product);
        publishProductChanged(saved.getId(), CatalogProductChangedEvent.ChangeType.UPSERT);
        return saved;
    }

    @Override
    @Transactional
    public Product updateProduct(Long productId, UpdateProductRequest request) {
        if (request.getId() != null && !request.getId().equals(productId)) {
            throw new ValidationException("ID sản phẩm trong body không khớp với đường dẫn");
        }

        // 1. Tìm sản phẩm cần cập nhật trong Database trước
        // Nếu truyền bậy bạ một cái ID không có, chặn đứng và quăng lỗi ngay!
        Product existingProduct = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy Product với ID: " + productId));

        // 2. Chặn đứng lỗi Foreign Key cho Brand và Category mới được truyền vào
        validateBrandAndCategoryExists(request.getBrandId(), request.getCategoryId());

        // 3. Lấy Entity Category và Brand thực tế từ Database dựa vào ID mới
        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy Category với ID: " + request.getCategoryId()));

        Brand brand = brandRepository.findById(request.getBrandId())
                .orElseThrow(
                        () -> new ResourceNotFoundException("Không tìm thấy Brand với ID: " + request.getBrandId()));

        // 4. Cập nhật các trường dữ liệu mới cho Entity cũ
        // Lưu ý: Chỉ set những trường thuộc về Product, tuyệt đối không đụng SKU/Price
        // ở đây.
        existingProduct.setName(request.getName());
        existingProduct.setDescription(request.getDescription());
        existingProduct.setCategory(category);
        existingProduct.setBrand(brand);

        // Nếu DTO của em (UpdateProductRequest) có cho phép cập nhật thêm trạng thái,
        // em có thể mở comment dòng dưới:
        // if (request.getStatus() != null) {
        // existingProduct.setStatus(request.getStatus());
        // }

        // 5. Lưu đè thông tin mới xuống Database và trả về
        Product saved = productRepository.save(existingProduct);
        publishProductChanged(saved.getId(), CatalogProductChangedEvent.ChangeType.UPSERT);
        return saved;
    }

    // NGHIỆP VỤ ACTIVATE / DEACTIVATE
    @Override
    @Transactional
    public void toggleProductStatus(Long productId, String status) {
        String normalizedStatus = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!"ACTIVE".equals(normalizedStatus) && !"INACTIVE".equals(normalizedStatus)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PRODUCT_STATUS",
                    "Trạng thái sản phẩm chỉ chấp nhận ACTIVE hoặc INACTIVE");
        }

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy Product với ID: " + productId));

        // Cập nhật trạng thái
        product.setStatus(normalizedStatus);

        productRepository.save(product);
        publishProductChanged(product.getId(), CatalogProductChangedEvent.ChangeType.STATUS_CHANGED);
    }

    private void publishProductChanged(Long productId, CatalogProductChangedEvent.ChangeType changeType) {
        if (eventPublisher != null && productId != null) {
            eventPublisher.publishEvent(new CatalogProductChangedEvent(productId, changeType));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductResponse> findAllProducts() {
        List<Product> products = productRepository.findAll();
        return productMapper.toProductResponseList(products);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductResponse> findProductsForAdmin(String keyword, Pageable pageable) {
        Page<Product> products = productRepository.searchForAdmin(keyword.trim(), pageable);
        if (products.hasContent()) {
            List<Long> ids = products.getContent().stream().map(Product::getId).toList();
            productRepository.findSummariesByIdIn(ids);
            productRepository.findImagesByIdIn(ids);
        }
        return products.map(productMapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse findProductById(Long id) {

        // 1. Lấy Product kèm Variants (bỏ qua Images tạm thời để không bị lỗi
        // MultipleBag)
        Product product = productRepository.findProductAndVariantsById(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "PRODUCT_NOT_FOUND",
                        "Không tìm thấy sản phẩm với ID: " + id));

        // 2. Chọc thêm 1 câu query nữa để kéo nốt Images lên và nhét vào cái Product
        // vừa tìm được
        productRepository.findProductImagesById(id).ifPresent(p -> {
            product.setImages(p.getImages());
        });

        return productMapper.toResponse(product);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PublicProductResponse> findActiveProducts() {
        List<Product> products = productRepository.findAll().stream()
                .filter(p -> p.isActive() && "ACTIVE".equalsIgnoreCase(p.getStatus()))
                .toList();
        return productMapper.toPublicProductResponseList(products);
    }

    @Override
    @Transactional(readOnly = true)
    public PublicProductResponse findActiveProductById(Long id) {
        Product product = productRepository.findProductAndVariantsById(id)
                .filter(p -> "ACTIVE".equalsIgnoreCase(p.getStatus()))
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "PRODUCT_NOT_FOUND",
                        "Không tìm thấy sản phẩm với ID: " + id));

        productRepository.findProductImagesById(id).ifPresent(p -> product.setImages(p.getImages()));

        return productMapper.toPublicProductResponse(product);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductSummaryResponse> searchAndFilterProducts(ProductSearchCriteria criteria, Pageable pageable) {

        // 1. Nếu có yêu cầu sort theo giá -> Gỡ bỏ Sort mặc định của Pageable
        if (StringUtils.hasText(criteria.getSortPriceDirection())) {
            pageable = PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    Sort.unsorted() // Ép nó thành Unsorted
            );
        }

        // 2. Chạy Query với Specification (lúc này query.orderBy trong Specs sẽ lên
        // ngôi)
        Specification<Product> spec = ProductSpecs.filterBy(criteria);
        Page<Product> productPage = productRepository.findAll(spec, pageable);

        Page<ProductSummaryResponse> summaryPage = productPage.map(productMapper::toProductSummaryResponse);
        enrichSummaryStats(summaryPage.getContent());
        return summaryPage;
    }

    private void enrichSummaryStats(List<ProductSummaryResponse> summaries) {
        if (summaries == null || summaries.isEmpty()) {
            return;
        }
        List<Long> productIds = summaries.stream()
                .map(ProductSummaryResponse::getId)
                .filter(java.util.Objects::nonNull)
                .toList();
        if (productIds.isEmpty()) {
            return;
        }

        Map<Long, double[]> reviewStats = new HashMap<>();
        List<Object[]> rows = productRepository.findReviewStatsByProductIds(productIds);
        if (rows != null) {
            for (Object[] row : rows) {
                if (row == null || row.length < 3 || row[0] == null) {
                    continue;
                }
                Long pid = ((Number) row[0]).longValue();
                double avg = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
                double count = row[2] != null ? ((Number) row[2]).doubleValue() : 0.0;
                reviewStats.put(pid, new double[] { avg, count });
            }
        }

        Set<Long> bestSellerIds = new HashSet<>();
        if (productDiscoveryRepository != null) {
            List<Long> topIds = productDiscoveryRepository.findBestSellerProductIds(30, 10);
            if (topIds != null) {
                bestSellerIds.addAll(topIds);
            }
        }

        for (ProductSummaryResponse summary : summaries) {
            double[] stats = reviewStats.get(summary.getId());
            if (stats != null) {
                summary.setAverageRating(stats[0]);
                summary.setReviewCount((long) stats[1]);
            } else {
                summary.setAverageRating(0.0);
                summary.setReviewCount(0L);
            }
            summary.setBestSeller(bestSellerIds.contains(summary.getId()));
        }
    }

    private void validateBrandAndCategoryExists(Long brandId, Long categoryId) {
        // Kiểm tra Brand
        if (brandId != null && !brandRepository.existsById(brandId)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "BRAND_NOT_FOUND",
                    "Lỗi: Thương hiệu (Brand) với ID " + brandId + " không tồn tại trong hệ thống!");
        }

        // Kiểm tra Category
        if (categoryId != null && !categoryRepository.existsById(categoryId)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "CATEGORY_NOT_FOUND",
                    "Lỗi: Danh mục (Category) với ID " + categoryId + " không tồn tại trong hệ thống!");
        }
    }

    @Override
    public List<ProductImageDto> getProductImages(Long productId) {
        // Kiểm tra xem sản phẩm có tồn tại không
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + productId);
        }
        // Gọi repository lấy danh sách ảnh theo productId và map sang DTO
        return productMapper.toProductImageDtoList(productImageRepository.findByProductId(productId));
    }

    /*
     * =========================================================================
     * [TẠI SAO THAY ĐỔI & BẢN CHẤT NGHIỆP VỤ - updateProductImages]:
     * 1. Tại sao thay đổi:
     * - Cập nhật toàn bộ bộ sưu tập hình ảnh của một sản phẩm trong một Transaction
     * nguyên tử (@Transactional).
     * - Đảm bảo 1 sản phẩm có thể lưu nhiều ảnh (mặt lưng, bàn phím, màn hình, cổng
     * kết nối).
     * 2. Giữ theo cách cũ thì ảnh hưởng xấu gì:
     * - Thiếu logic đồng bộ nguyên tử: nếu chỉ thêm mới mà không dọn dẹp hoặc không
     * kiểm soát `isPrimary`,
     * dữ liệu ảnh sẽ bị phân mảnh, có thể xảy ra trường hợp nhiều ảnh cùng là
     * `isPrimary = true`
     * hoặc không có ảnh nào là đại diện, làm vỡ giao diện ProductCard ngoài cửa
     * hàng.
     * 3. Xử lý theo cách mới được lợi gì:
     * - Bước 1: Xóa sạch bộ ảnh cũ của sản phẩm đó.
     * - Bước 2: Lưu danh sách ảnh mới, chỉ cho phép DUY NHẤT một ảnh có `isPrimary
     * = true`.
     * - Fallback thông minh: Nếu admin quên chọn ảnh chính, tự động lấy ảnh đầu
     * tiên làm `isPrimary = true`.
     * - Dữ liệu luôn nhất quán, sạch sẽ và trả về danh sách DTO đã được chuẩn hóa.
     * =========================================================================
     */
    @Override
    @Transactional
    public List<ProductImageDto> updateProductImages(Long productId, List<UpdateProductImageRequest> imageDtos) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + productId));

        if (imageDtos == null) {
            imageDtos = Collections.emptyList();
        }

        // Validate và kiểm tra từng phần tử ảnh
        int primaryIndex = -1;
        for (int i = 0; i < imageDtos.size(); i++) {
            UpdateProductImageRequest dto = imageDtos.get(i);
            if (dto == null || !StringUtils.hasText(dto.getImageUrl())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_URL",
                        "Đường dẫn ảnh không được để trống");
            }
            String trimmedUrl = dto.getImageUrl().trim();
            if (!trimmedUrl.startsWith("/uploads/")
                    && !trimmedUrl.startsWith("/api/v1/products/media/")
                    && !trimmedUrl.startsWith("http://")
                    && !trimmedUrl.startsWith("https://")) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_URL",
                        "Đường dẫn ảnh phải bắt đầu bằng /uploads/, /api/v1/products/media/, http:// hoặc https://");
            }
            if (primaryIndex == -1 && Boolean.TRUE.equals(dto.getIsPrimary())) {
                primaryIndex = i;
            }
        }

        // Nếu danh sách không rỗng và chưa có ảnh nào là primary -> tự chọn ảnh đầu
        // tiên
        if (primaryIndex == -1 && !imageDtos.isEmpty()) {
            primaryIndex = 0;
        }

        // Chuẩn hóa danh sách ProductImage mới trong bộ nhớ
        List<ProductImage> newImages = new ArrayList<>();
        for (int i = 0; i < imageDtos.size(); i++) {
            UpdateProductImageRequest dto = imageDtos.get(i);
            newImages.add(ProductImage.builder()
                    .product(product)
                    .imageUrl(productMediaService.attachProductImage(productId, dto.getImageUrl().trim()))
                    .isPrimary(i == primaryIndex)
                    .build());
        }

        // 1. Xóa toàn bộ ảnh cũ bằng batch xóa nhanh
        List<ProductImage> oldImages = productImageRepository.findByProductId(productId);
        if (!oldImages.isEmpty()) {
            productImageRepository.deleteAllInBatch(oldImages);
        }

        // 2. Lưu danh sách ảnh mới và trả về DTO trực tiếp (không query lặp lại)
        List<ProductImage> saved = newImages.isEmpty() ? Collections.emptyList()
                : productImageRepository.saveAll(newImages);
        return productMapper.toProductImageDtoList(saved);
    }

    @Override
    public ProductSpecificationDto getProductSpecification(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + productId);
        }
        // Tìm specs, nếu không có thì trả về null (hoặc có thể ném lỗi tùy logic nghiệp
        // vụ)
        return productSpecificationRepository.findByProductId(productId)
                .map(productMapper::toProductSpecificationDto)
                .orElse(null);
    }

    @Override
    @Transactional
    public ProductSpecificationDto upsertProductSpecification(Long productId,
            UpdateProductSpecificationRequest request) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + productId));

        ProductSpecification spec = productSpecificationRepository.findByProductId(productId)
                .orElseGet(() -> ProductSpecification.builder().product(product).build());

        if (request != null) {
            spec.setCpu(normalizeSpecText(request.getCpu()));
            spec.setGpu(normalizeSpecText(request.getGpu()));
            spec.setScreenSize(normalizeSpecText(request.getScreenSize()));
            spec.setScreenResolution(normalizeSpecText(request.getScreenResolution()));
            spec.setRefreshRate(normalizeSpecText(request.getRefreshRate()));
            spec.setBattery(normalizeSpecText(request.getBattery()));
            spec.setWeight(normalizeSpecText(request.getWeight()));
            spec.setOs(normalizeSpecText(request.getOs()));
        }

        ProductSpecification saved = productSpecificationRepository.save(spec);
        publishProductChanged(productId, CatalogProductChangedEvent.ChangeType.UPSERT);
        return productMapper.toProductSpecificationDto(saved);
    }

    private String normalizeSpecText(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

}
