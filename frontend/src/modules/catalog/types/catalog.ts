// src/modules/catalog/types/catalog.ts

export interface Brand {
  id: number;
  name: string;
  logoUrl?: string | null;
  description?: string | null;
  active: boolean;
}

export interface Category {
  id: number;
  name: string;
  active: boolean;
}

export interface ProductSearchCriteria {
  keyword?: string;
  brandName?: string;
  categoryName?: string;
  status?: string;
  ram?: string;
  storage?: string;
  sortPriceDirection?: string; // "asc" hoặc "desc"
  minPrice?: number;
  maxPrice?: number;
  inStockOnly?: boolean;
  discountedOnly?: boolean;

  // Các field dùng cho Pageable của Spring Boot
  sort?: string;
  page?: number;
  size?: number;
}

export interface ProductSummaryResponse {
  id: number;
  name: string;
  brandName: string;
  categoryName: string;
  status: string;
  thumbnailImage: string | null; // null khi sản phẩm chưa có ảnh
  imageUrls?: string[] | null;
  active: boolean;
  startingPrice: number | null; // BigDecimal bên Java; null khi chưa có biến thể
  originalPrice?: number | null;
  discountPercent?: number | null;
  cpu?: string | null;
  gpu?: string | null;
  screenSize?: string | null;
  screenResolution?: string | null;
  refreshRate?: string | null;
  battery?: string | null;
  averageRating?: number | null;
  reviewCount?: number | null;
  bestSeller?: boolean | null;
  availableConfiguration?: {
    ram: string | null;
    storage: string | null;
    price: number;
    originalPrice?: number | null;
    discountPercent?: number | null;
  } | null;
}

// Biến thể hiển thị ở kênh công khai (storefront): không có tồn kho/status nội bộ,
// chỉ có cờ inStock suy diễn từ backend.
export interface VariantSnapshot {
  id: number;
  sku: string;
  ram: string;
  storage: string;
  color: string;
  price: number;
  discountPrice?: number | null;
  inStock: boolean;
}

// Biến thể đầy đủ cho màn hình backoffice (admin/staff) qua /api/v1/admin/products.
// Vẫn giữ tồn kho (quantity), trạng thái kinh doanh (status) và cờ active.
export interface FullVariantSnapshot {
  id: number;
  sku: string;
  ram: string;
  storage: string;
  color: string;
  price: number;
  discountPrice?: number | null;
  quantity: number;
  status: string;
  /**
   * Trạng thái kinh doanh của biến thể (true: Đang bán, false: Ngừng bán).
   * Thêm trường này giúp giao diện quản lý phân biệt rõ tình trạng từng cấu hình máy.
   */
  active?: boolean;
}



export interface ProductSpecificationDto {
  cpu: string;
  gpu: string;
  screenSize: string;
  screenResolution: string;
  refreshRate: string;
  battery: string;
  weight: string;
  os: string;
}

/**
 * DTO hình ảnh sản phẩm.
 * - Tại sao id là optional (id?: number): Khi người dùng thêm ảnh mới ở client trước khi bấm Lưu,
 *   ảnh chưa có ID sinh từ cơ sở dữ liệu. Sau khi lưu thành công hoặc khi đọc từ backend, id mới có giá trị.
 * - Giữ theo cách cũ (bắt buộc id: number): Sẽ buộc client phải gán id giả lập (như Date.now()),
 *   dễ gây lỗi nhầm lẫn ID và gây lỗi biên dịch TypeScript TS2741.
 * - Xử lý theo cách mới: Type-safe, linh hoạt cho cả form thêm mới lẫn hiển thị.
 */
export interface ProductImageDto {
  id?: number;
  imageUrl: string;
  isPrimary: boolean;
}

// Chi tiết sản phẩm công khai (GET /api/v1/products/{id}) — biến thể dạng inStock.
export interface ProductResponse {
  id: number;
  name: string;
  description: string;
  status: string;
  brandName: string;
  categoryName: string;
  specification: ProductSpecificationDto | null;
  images: ProductImageDto[] | null;
  variants: VariantSnapshot[] | null;
}

// Sản phẩm đầy đủ cho backoffice (GET /api/v1/admin/products) — biến thể đầy đủ tồn kho.
export interface FullProductResponse {
  id: number;
  name: string;
  description: string;
  status: string;
  brandName: string;
  categoryName: string;
  specification: ProductSpecificationDto | null;
  images: ProductImageDto[] | null;
  variants: FullVariantSnapshot[] | null;
}
