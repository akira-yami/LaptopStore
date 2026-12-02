/**
 * =========================================================================
 * [TRANG QUẢN TRỊ SẢN PHẨM, BIẾN THỂ & BỘ SƯU TẬP ẢNH - AdminProductPage.tsx]:
 * 1. Tại sao thay đổi:
 *    - Tích hợp 2 phân hệ quản lý quan trọng ngay tại giao diện sản phẩm:
 *      + Phân hệ quản lý Biến thể (Variants): Chỉnh sửa cấu hình (RAM, SSD, màu sắc, giá bán)
 *        và Bật/Tắt trạng thái bán (ACTIVE/INACTIVE) độc lập cho từng biến thể laptop.
 *      + Phân hệ quản lý Bộ ảnh (Images Gallery): Thêm nhiều ảnh cho 1 sản phẩm, chọn ảnh
 *        đại diện `isPrimary` và xóa ảnh trực quan.
 * 2. Giữ theo cách cũ thì ảnh hưởng xấu gì:
 *    - Trước đây chỉ thêm được 1 cấu hình đầu tiên khi tạo sản phẩm, không có cách nào sửa
 *      biến thể hoặc bổ sung cấu hình mới từ giao diện.
 *    - Khi một cấu hình laptop hết hàng hoặc ngừng sản xuất (ví dụ bản RAM 8GB), nếu tắt sản phẩm
 *      thì toàn bộ các bản RAM 16GB, 32GB khác cũng bị ngừng bán theo (thiếu tính linh hoạt).
 *    - Sản phẩm chỉ có 1 ảnh đơn điệu, khách hàng mua online không xem được chi tiết các cổng
 *      kết nối, bàn phím và góc nghiêng của laptop.
 * 3. Xử lý theo cách mới được lợi gì:
 *    - Trải nghiệm quản trị toàn diện (All-in-one Admin Interface), thao tác nhanh gọn bằng Modal.
 *    - Điều phối kinh doanh chính xác theo từng mã SKU/cấu hình máy và nâng tầm trải nghiệm thị giác.
 * =========================================================================
 */
import {
    apiErrorMessage,
    Badge,
    formatMoney,
    Icon,
    Modal,
    PageHeading,
    ProductImage,
    Spinner,
    useToast,
} from '@/components/ui';

import { Pagination } from '@/components/common/AdminUI';
import { apiClient } from '@/services/api/apiClient';
import { formatMoneyDots, parseMoneyDigits } from '@/utils/currencyInput';
import React, { useCallback, useEffect, useState } from 'react';
import { catalogApi } from '../../api/catalogApi';
import { ProductImageGalleryEditor } from '../../components/ProductImageGalleryEditor';
import { ProductSpecFields, SPEC_MAX_LENGTH, SpecFormState } from '../../components/ProductSpecFields';
import { ADMIN_CATALOG_PAGE_SIZE, useAdminCatalogPage } from '../../hooks/useAdminCatalogPage';
import { AdminCatalogPage } from '../../types';
import { Brand, Category, ProductImageDto, ProductResponse, ProductSpecificationDto, VariantSnapshot } from '../../types/catalog';
import {
    COLOR_PRESETS,
    extractNumericText,
    formatSpecWithUnit,
    normalizeRefreshRate,
    RAM_OPTIONS,
    STORAGE_OPTIONS,
    withCurrentOption,
} from '../../utils/specOptions';
import { getDiscountPercent, getEffectivePrice, hasValidDiscount } from '../../utils/variants';
import { AdminProductDetails } from './AdminProductDetails';

type SpecForm = SpecFormState;

const EMPTY_SPEC: SpecForm = {
    cpu: '',
    gpu: '',
    screenSize: '',
    screenResolution: '',
    refreshRate: '',
    battery: '',
    weight: '',
    os: '',
};

const specHasAnyValue = (spec: SpecForm) =>
    Object.values(spec).some((value) => value.trim().length > 0);

const normalizeSpecPayload = (spec: SpecForm) => ({
    cpu: spec.cpu.trim() || null,
    gpu: spec.gpu.trim() || null,
    screenSize: formatSpecWithUnit(spec.screenSize, 'inch'),
    screenResolution: spec.screenResolution.trim() || null,
    refreshRate: normalizeRefreshRate(spec.refreshRate) || null,
    battery: formatSpecWithUnit(spec.battery, 'Wh'),
    weight: formatSpecWithUnit(spec.weight, 'kg'),
    os: spec.os.trim() || null,
});

const exceedsSpecLength = (spec: ReturnType<typeof normalizeSpecPayload>) =>
    Object.values(spec).some((value) => value !== null && value.length > SPEC_MAX_LENGTH);

const specFromDto = (dto?: ProductSpecificationDto | null): SpecForm => ({
    cpu: dto?.cpu ?? '',
    gpu: dto?.gpu ?? '',
    screenSize: extractNumericText(dto?.screenSize),
    screenResolution: dto?.screenResolution ?? '',
    refreshRate: normalizeRefreshRate(dto?.refreshRate),
    battery: extractNumericText(dto?.battery),
    weight: extractNumericText(dto?.weight),
    os: dto?.os ?? '',
});

const isValidMediaUrl = (url: string) =>
    url.startsWith('/uploads/') ||
    url.startsWith('/images/') ||
    url.startsWith('/api/v1/products/media/') ||
    url.startsWith('http://') ||
    url.startsWith('https://');

type UploadedProductMedia = {
    id: number;
    url: string;
    fileName: string;
    contentType: string;
    size: number;
};

type ProductForm = {
    name: string;
    description: string;
    brandId: string;
    categoryId: string;
    sku: string;
    ram: string;
    storage: string;
    color: string;
    price: string;
    discountPrice: string;
};

const EMPTY: ProductForm = {
    name: '',
    description: '',
    brandId: '',
    categoryId: '',
    sku: '',
    ram: '16GB',
    storage: '512GB SSD',
    color: 'Bạc',
    price: '',
    discountPrice: '',
};

type VariantForm = {
    sku: string;
    variantName: string;
    ram: string;
    storage: string;
    color: string;
    price: string;
    discountPrice: string;
    status: string;
};

const EMPTY_VARIANT_FORM: VariantForm = {
    sku: '',
    variantName: '',
    ram: '16GB',
    storage: '512GB SSD',
    color: 'Bạc',
    price: '',
    discountPrice: '',
    status: 'ACTIVE',
};

const adminProductApi = {
    list: async (page: number, size: number, keyword: string, signal: AbortSignal) =>
        (await apiClient.get<AdminCatalogPage<ProductResponse>>('/admin/products', { params: { page, size, keyword }, signal })).data,
    createWithVariant: async (body: {
        product: { name: string; description: string; price: number; brandId: number; categoryId: number };
        initialVariant: { ram: string; storage: string; color: string; discountPrice: number | null };
        specification?: ReturnType<typeof normalizeSpecPayload>;
        images: Pick<ProductImageDto, 'imageUrl' | 'isPrimary'>[];
    }) => (await apiClient.post<ProductResponse>('/admin/products/with-variant', body)).data,
    update: async (id: number, body: object) => (await apiClient.put<ProductResponse>(`/admin/products/${id}`, body)).data,
    setStatus: async (id: number, status: string) =>
        (await apiClient.patch<string>(`/admin/products/${id}/status`, null, { params: { status } })).data,
    addVariant: async (productId: number, body: object) =>
        (await apiClient.post(`/admin/products/${productId}/variants`, body)).data,
    getVariants: async (productId: number) =>
        (await apiClient.get<VariantSnapshot[]>(`/admin/products/${productId}/variants`)).data,
    updateVariant: async (productId: number, variantId: number, body: object) =>
        (await apiClient.put<VariantSnapshot>(`/admin/products/${productId}/variants/${variantId}`, body)).data,
    setVariantStatus: async (productId: number, variantId: number, active: boolean) =>
        (await apiClient.patch<string>(`/admin/products/${productId}/variants/${variantId}/status`, null, {
            params: { active },
        })).data,
    updateImages: async (productId: number, images: ProductImageDto[]) =>
        (await apiClient.put<ProductImageDto[]>(`/admin/products/${productId}/images`, images)).data,
    uploadImages: async (files: File[]) => {
        const formData = new FormData();
        files.forEach((file) => formData.append('files', file));
        return (
            await apiClient.post<UploadedProductMedia[]>('/admin/products/images/upload', formData, {
                headers: { 'Content-Type': 'multipart/form-data' },
            })
        ).data;
    },
    upsertSpecification: async (productId: number, spec: Record<string, string | null>) =>
        (await apiClient.put<ProductSpecificationDto>(`/admin/products/${productId}/specification`, spec)).data,
};

const priceRange = (p: ProductResponse) => {
    const prices = (p.variants ?? []).map((v) => getEffectivePrice(v)).filter((x) => x != null);
    if (!prices.length) return '—';
    const min = Math.min(...prices),
        max = Math.max(...prices);
    return min === max ? formatMoney(min) : `${formatMoney(min)} – ${formatMoney(max)}`;
};

export const AdminProductPage: React.FC = () => {
    const toast = useToast();
    const [brands, setBrands] = useState<Brand[]>([]);
    const [categories, setCategories] = useState<Category[]>([]);
    const [keyword, setKeyword] = useState('');
    const query = keyword.trim();
    const fetchPage = useCallback((page: number, size: number, signal: AbortSignal) =>
        adminProductApi.list(page, size, query, signal), [query]);
    const { rows: products, loading, error, page, setPage, total, reload } =
        useAdminCatalogPage(fetchPage, 'Không tải được danh sách sản phẩm.');

    // Product Modal state
    const [editing, setEditing] = useState<ProductResponse | 'new' | null>(null);
    const [details, setDetails] = useState<ProductResponse | null>(null);
    const [form, setForm] = useState<ProductForm>(EMPTY);
    const [createSpec, setCreateSpec] = useState<SpecForm>(EMPTY_SPEC);
    const [createImages, setCreateImages] = useState<ProductImageDto[]>([]);
    const [createImageUrl, setCreateImageUrl] = useState('');
    const [uploadingImages, setUploadingImages] = useState(false);
    const [saving, setSaving] = useState(false);
    const [toggling, setToggling] = useState<ProductResponse | null>(null);

    // Specification Management Modal state
    const [specModalProduct, setSpecModalProduct] = useState<ProductResponse | null>(null);
    const [specForm, setSpecForm] = useState<SpecForm>(EMPTY_SPEC);
    const [savingSpec, setSavingSpec] = useState(false);

    // Variant Management Modal state
    const [variantModalProduct, setVariantModalProduct] = useState<ProductResponse | null>(null);
    const [productVariants, setProductVariants] = useState<VariantSnapshot[]>([]);
    const [variantLoading, setVariantLoading] = useState(false);
    const [editingVariant, setEditingVariant] = useState<VariantSnapshot | 'new' | null>(null);
    const [variantForm, setVariantForm] = useState<VariantForm>(EMPTY_VARIANT_FORM);
    const [savingVariant, setSavingVariant] = useState(false);

    // Image Management Modal state
    const [imageModalProduct, setImageModalProduct] = useState<ProductResponse | null>(null);
    const [imageList, setImageList] = useState<ProductImageDto[]>([]);
    const [newImageUrl, setNewImageUrl] = useState('');
    const [savingImages, setSavingImages] = useState(false);

    useEffect(() => {
        catalogApi.getBrands().then(setBrands).catch(() => setBrands([]));
        catalogApi.getCategories().then(setCategories).catch(() => setCategories([]));
    }, []);

    // Product Form
    const openForm = (p: ProductResponse | 'new') => {
        if (p === 'new') {
            setForm({
                ...EMPTY,
                brandId: brands[0] ? String(brands[0].id) : '',
                categoryId: categories[0] ? String(categories[0].id) : '',
            });
            setCreateSpec(EMPTY_SPEC);
            setCreateImages([]);
            setCreateImageUrl('');
        } else {
            setForm({
                ...EMPTY,
                name: p.name,
                description: p.description ?? '',
                brandId: String(brands.find((b) => b.name === p.brandName)?.id ?? ''),
                categoryId: String(categories.find((c) => c.name === p.categoryName)?.id ?? ''),
            });
        }
        setEditing(p);
    };

    const uploadFilesInto = async (
        files: File[],
        setter: React.Dispatch<React.SetStateAction<ProductImageDto[]>>
    ) => {
        if (!files.length) return;
        const allowedTypes = new Set(['image/jpeg', 'image/png', 'image/webp']);
        const invalid = files.find((file) => !allowedTypes.has(file.type));
        if (invalid) {
            toast('Chỉ hỗ trợ ảnh định dạng JPG, PNG hoặc WebP.', { tone: 'error' });
            return;
        }
        const oversized = files.find((file) => file.size > 5 * 1024 * 1024);
        if (oversized) {
            toast(`Tệp ${oversized.name} vượt quá giới hạn 5 MB.`, { tone: 'error' });
            return;
        }
        setUploadingImages(true);
        try {
            const uploaded = await adminProductApi.uploadImages(files);
            setter((prev) => {
                const next = [...prev];
                uploaded.forEach((item) => {
                    next.push({
                        imageUrl: item.url,
                        isPrimary: next.length === 0,
                    });
                });
                return next;
            });
            toast(`Đã tải lên ${uploaded.length} ảnh.`);
        } catch (err) {
            toast(apiErrorMessage(err, 'Tải ảnh lên thất bại.'), { tone: 'error' });
        } finally {
            setUploadingImages(false);
        }
    };

    const addCreateImage = () => {
        const url = createImageUrl.trim();
        if (!url) {
            toast('Vui lòng nhập đường dẫn hoặc URL ảnh.', { tone: 'error' });
            return;
        }
        if (!isValidMediaUrl(url)) {
            toast('Đường dẫn ảnh phải bắt đầu bằng /uploads/, /api/v1/products/media/, http:// hoặc https://.', {
                tone: 'error',
            });
            return;
        }
        setCreateImages((prev) => [...prev, { imageUrl: url, isPrimary: prev.length === 0 }]);
        setCreateImageUrl('');
    };

    const removeCreateImage = (index: number) => {
        setCreateImages((prev) => {
            const next = prev.filter((_, i) => i !== index);
            if (next.length > 0 && !next.some((img) => img.isPrimary)) {
                return [{ ...next[0], isPrimary: true }, ...next.slice(1)];
            }
            return next;
        });
    };

    const setCreatePrimaryImage = (index: number) => {
        setCreateImages((prev) => prev.map((img, i) => ({ ...img, isPrimary: i === index })));
    };

    const openSpecModal = (product: ProductResponse) => {
        setSpecModalProduct(product);
        setSpecForm(specFromDto(product.specification));
    };

    const submitSpec = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!specModalProduct) return;
        const specification = normalizeSpecPayload(specForm);
        if (exceedsSpecLength(specification)) {
            toast(`Mỗi thông số cấu hình tối đa ${SPEC_MAX_LENGTH} ký tự, kể cả đơn vị.`, { tone: 'error' });
            return;
        }
        setSavingSpec(true);
        try {
            await adminProductApi.upsertSpecification(specModalProduct.id, specification);
            toast('Đã cập nhật thông số cấu hình sản phẩm.');
            setSpecModalProduct(null);
            reload();
        } catch (err) {
            toast(apiErrorMessage(err, 'Không thể lưu thông số cấu hình.'), { tone: 'error' });
        } finally {
            setSavingSpec(false);
        }
    };

    const set = (k: keyof ProductForm) => (
        e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>
    ) =>
        setForm((f) => ({
            ...f,
            [k]:
                k === 'price' || k === 'discountPrice'
                    ? formatMoneyDots(e.target.value)
                    : k === 'sku'
                      ? e.target.value.toUpperCase()
                      : e.target.value,
        }));

    const submit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (saving || (editing === 'new' && uploadingImages)) return;
        if (!form.name.trim() || !form.brandId || !form.categoryId) {
            toast('Nhập tên, chọn thương hiệu và danh mục.', { tone: 'error' });
            return;
        }
        try {
            setSaving(true);
            if (editing === 'new') {
                const price = parseMoneyDigits(form.price);
                const rawDiscount = form.discountPrice.trim();
                const discountPrice = rawDiscount === '' ? null : parseMoneyDigits(rawDiscount);
                if (!(price >= 1)) {
                    toast('Giá bán phải lớn hơn 0.', { tone: 'error' });
                    return;
                }
                if (discountPrice !== null && (!(discountPrice >= 1) || discountPrice >= price)) {
                    toast('Giá khuyến mãi phải lớn hơn 0 và nhỏ hơn giá gốc.', { tone: 'error' });
                    return;
                }
                const specification = specHasAnyValue(createSpec) ? normalizeSpecPayload(createSpec) : undefined;
                if (specification && exceedsSpecLength(specification)) {
                    toast(`Mỗi thông số cấu hình tối đa ${SPEC_MAX_LENGTH} ký tự, kể cả đơn vị.`, { tone: 'error' });
                    return;
                }
                await adminProductApi.createWithVariant({
                    product: {
                        name: form.name.trim(),
                        description: form.description.trim() || form.name.trim(),
                        price,
                        brandId: Number(form.brandId),
                        categoryId: Number(form.categoryId),
                    },
                    initialVariant: {
                        ram: form.ram.trim(),
                        storage: form.storage.trim(),
                        color: form.color.trim() || 'Bạc',
                        discountPrice,
                    },
                    specification,
                    images: createImages.map(({ imageUrl, isPrimary }) => ({ imageUrl, isPrimary })),
                });
                toast('Đã thêm sản phẩm. Nhập hàng để có tồn kho bán.');
            } else if (editing) {
                await adminProductApi.update(editing.id, {
                    id: editing.id,
                    name: form.name.trim(),
                    description: form.description.trim(),
                    brandId: Number(form.brandId),
                    categoryId: Number(form.categoryId),
                });
                toast('Đã cập nhật sản phẩm.');
            }
            setEditing(null);
            reload();
        } catch (err) {
            toast(apiErrorMessage(err, 'Không lưu được sản phẩm.'), { tone: 'error' });
            reload();
        } finally {
            setSaving(false);
        }
    };

    const confirmToggle = async () => {
        if (!toggling) return;
        const next = toggling.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
        try {
            await adminProductApi.setStatus(toggling.id, next);
            toast(next === 'ACTIVE' ? `Đã mở bán ${toggling.name}.` : `Đã ngừng bán ${toggling.name}.`);
            setToggling(null);
            reload();
        } catch (err) {
            toast(apiErrorMessage(err, 'Không đổi được trạng thái.'), { tone: 'error' });
        }
    };

    // ==========================================
    // Variant Management Handlers
    // ==========================================
    const openVariantModal = async (product: ProductResponse) => {
        setVariantModalProduct(product);
        setProductVariants([]);
        setEditingVariant(null);
        setVariantLoading(true);
        try {
            const variants = await adminProductApi.getVariants(product.id);
            setProductVariants(variants);
        } catch (err) {
            toast(apiErrorMessage(err, 'Không tải được danh sách biến thể.'), { tone: 'error' });
            setProductVariants(product.variants ?? []);
        } finally {
            setVariantLoading(false);
        }
    };

    const openVariantEdit = (variant: VariantSnapshot | 'new') => {
        if (variant === 'new') {
            setVariantForm(EMPTY_VARIANT_FORM);
        } else {
            const safeRam = variant.ram ?? '';
            const safeStorage = variant.storage ?? '';
            setVariantForm({
                sku: variant.sku ?? '',
                variantName: `${safeRam} - ${safeStorage}`,
                ram: safeRam,
                storage: safeStorage,
                color: variant.color ?? '',
                price: formatMoneyDots(variant.price),
                discountPrice: formatMoneyDots(variant.discountPrice),
                status: variant.active === false || variant.status === 'INACTIVE' ? 'INACTIVE' : 'ACTIVE',
            });
        }
        setEditingVariant(variant);
    };

    const submitVariant = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!variantModalProduct) return;
        const trimmedRam = variantForm.ram.trim();
        const trimmedStorage = variantForm.storage.trim();
        const trimmedColor = variantForm.color.trim();
        const price = parseMoneyDigits(variantForm.price);
        const rawDiscount = variantForm.discountPrice.trim();
        const discountPrice = rawDiscount === '' ? null : parseMoneyDigits(rawDiscount);
        if (!(price >= 1)) {
            toast('Giá bán phải lớn hơn 0.', { tone: 'error' });
            return;
        }
        if (!trimmedRam || !trimmedStorage || !trimmedColor) {
            toast('Vui lòng nhập đầy đủ RAM, ổ cứng và màu sắc.', { tone: 'error' });
            return;
        }
        if (discountPrice !== null && (!(discountPrice >= 1) || discountPrice >= price)) {
            toast('Giá khuyến mãi phải lớn hơn 0 và nhỏ hơn giá gốc.', { tone: 'error' });
            return;
        }

        const computedVariantName = `${trimmedRam} - ${trimmedStorage}`;
        setSavingVariant(true);
        try {
            if (editingVariant === 'new') {
                await adminProductApi.addVariant(variantModalProduct.id, {
                    productId: variantModalProduct.id,
                    variantName: computedVariantName,
                    price,
                    discountPrice,
                    status: variantForm.status,
                    color: trimmedColor,
                    ram: trimmedRam,
                    storage: trimmedStorage,
                });
                toast('Đã thêm biến thể mới.');
            } else if (editingVariant) {
                const existingSku = variantForm.sku.trim();
                await adminProductApi.updateVariant(variantModalProduct.id, editingVariant.id, {
                    ...(existingSku ? { sku: existingSku } : {}),
                    variantName: computedVariantName,
                    price,
                    discountPrice,
                    status: variantForm.status,
                    color: trimmedColor,
                    ram: trimmedRam,
                    storage: trimmedStorage,
                });
                toast('Đã cập nhật biến thể.');
            }
            setEditingVariant(null);
            const updated = await adminProductApi.getVariants(variantModalProduct.id);
            setProductVariants(updated);
            reload();
        } catch (err) {
            toast(apiErrorMessage(err, 'Lưu biến thể thất bại.'), { tone: 'error' });
        } finally {
            setSavingVariant(false);
        }
    };

    const toggleVariantActive = async (variant: VariantSnapshot) => {
        if (!variantModalProduct) return;
        const nextActive = variant.active === false ? true : false;
        try {
            await adminProductApi.setVariantStatus(variantModalProduct.id, variant.id, nextActive);
            toast(nextActive ? `Đã mở bán biến thể ${variant.sku}.` : `Đã ngừng bán biến thể ${variant.sku}.`);
            const updated = await adminProductApi.getVariants(variantModalProduct.id);
            setProductVariants(updated);
            reload();
        } catch (err) {
            toast(apiErrorMessage(err, 'Cập nhật trạng thái biến thể thất bại.'), { tone: 'error' });
        }
    };

    // ==========================================
    // Image Management Handlers
    // ==========================================
    const openImageModal = (product: ProductResponse) => {
        setImageModalProduct(product);
        setImageList(product.images ? [...product.images] : []);
        setNewImageUrl('');
    };

    const addImage = () => {
        const url = newImageUrl.trim();
        if (!url) {
            toast('Vui lòng nhập đường dẫn hoặc URL ảnh.', { tone: 'error' });
            return;
        }
        if (!isValidMediaUrl(url)) {
            toast('Đường dẫn ảnh phải bắt đầu bằng /uploads/, /api/v1/products/media/, http:// hoặc https://.', {
                tone: 'error',
            });
            return;
        }
        const isPrimary = imageList.length === 0;
        const newImg: ProductImageDto = {
            imageUrl: url,
            isPrimary,
        };
        setImageList((prev) => [...prev, newImg]);
        setNewImageUrl('');
    };

    const removeImage = (index: number) => {
        setImageList((prev) => {
            const next = prev.filter((_, i) => i !== index);
            if (next.length > 0 && !next.some((img) => img.isPrimary)) {
                return [{ ...next[0], isPrimary: true }, ...next.slice(1)];
            }
            return next;
        });
    };

    const setPrimaryImage = (index: number) => {
        setImageList((prev) =>
            prev.map((img, i) => ({
                ...img,
                isPrimary: i === index,
            }))
        );
    };

    const saveImages = async () => {
        if (!imageModalProduct) return;
        setSavingImages(true);
        try {
            const payload = imageList.map(({ imageUrl, isPrimary }) => ({ imageUrl, isPrimary }));
            const saved = await adminProductApi.updateImages(imageModalProduct.id, payload as ProductImageDto[]);
            toast('Đã cập nhật danh sách ảnh sản phẩm.');
            setImageList(saved);
            setImageModalProduct(null);
            reload();
        } catch (err) {
            toast(apiErrorMessage(err, 'Lưu ảnh sản phẩm thất bại.'), { tone: 'error' });
        } finally {
            setSavingImages(false);
        }
    };

    return (
        <>
            <PageHeading
                eyebrow="Quản trị / Sản phẩm"
                title="Danh mục sản phẩm"
                sub="Quản lý thông tin, cấu hình, biến thể và hình ảnh sản phẩm."
                actions={
                    <button type="button" className="btn sm primary" onClick={() => openForm('new')}>
                        <Icon name="plus" /> Thêm sản phẩm
                    </button>
                }
            />
            <div className="ops-toolbar">
                <label className="search">
                    <Icon name="search" />
                    <input
                        value={keyword}
                        onChange={(e) => {
                            setKeyword(e.target.value);
                            setPage(1);
                        }}
                        placeholder="Tìm tên sản phẩm hoặc SKU..."
                        aria-label="Tìm sản phẩm"
                    />
                </label>
                {!loading && !error && <span className="small muted push">{total} sản phẩm</span>}
            </div>

            {loading ? (
                <Spinner />
            ) : (
                <div className="table-wrap">
                    <table className="data-table">
                        <thead>
                            <tr>
                                <th>Sản phẩm</th>
                                <th>Thương hiệu / Danh mục</th>
                                <th>Biến thể</th>
                                <th>Cấu hình</th>
                                <th>Hình ảnh</th>
                                <th>Giá bán</th>
                                <th>Tồn kho</th>
                                <th>Trạng thái</th>
                                <th style={{ textAlign: 'right' }}>Thao tác</th>
                            </tr>
                        </thead>
                        <tbody>
                            {error ? (
                                <tr>
                                    <td colSpan={9} className="table-empty">
                                        {error}
                                    </td>
                                </tr>
                            ) : products.length === 0 ? (
                                <tr>
                                    <td colSpan={9} className="table-empty">
                                        Chưa có sản phẩm phù hợp.
                                    </td>
                                </tr>
                            ) : (
                                products.map((p) => {
                                    const img =
                                        (p.images ?? []).find((i) => i.isPrimary)?.imageUrl ??
                                        p.images?.[0]?.imageUrl;
                                    const stock = (p.variants ?? []).reduce((s, v) => s + (v.quantity || 0), 0);
                                    const imgCount = (p.images ?? []).length;
                                    return (
                                        <tr key={p.id}>
                                            <td>
                                                <div className="row" style={{ gap: 12 }}>
                                                    <ProductImage
                                                        className="thumb-cell"
                                                        src={img}
                                                        alt={p.name}
                                                        hint={`${p.categoryName} ${p.name}`}
                                                    />
                                                    <div>
                                                        <button type="button" className="text-btn primary-cell"
                                                            onClick={() => setDetails(p)} aria-haspopup="dialog">
                                                            {p.name}
                                                        </button>
                                                        <div className="subcell">ID {p.id}</div>
                                                    </div>
                                                </div>
                                            </td>
                                            <td>
                                                <div>{p.brandName}</div>
                                                <div className="subcell">{p.categoryName}</div>
                                            </td>
                                            <td>
                                                <button
                                                    type="button"
                                                    className="btn sm soft"
                                                    onClick={() => void openVariantModal(p)}
                                                    title="Xem và chỉnh sửa biến thể"
                                                >
                                                    <Icon name="tag" /> {(p.variants ?? []).length} biến thể
                                                </button>
                                            </td>
                                            <td>
                                                <button
                                                    type="button"
                                                    className="btn sm soft"
                                                    onClick={() => openSpecModal(p)}
                                                    title="Xem và chỉnh sửa thông số cấu hình phần cứng"
                                                >
                                                    <Icon name="laptop" /> {p.specification?.cpu ? 'Sửa cấu hình' : 'Thêm cấu hình'}
                                                </button>
                                            </td>
                                            <td>
                                                <button
                                                    type="button"
                                                    className="btn sm soft"
                                                    onClick={() => openImageModal(p)}
                                                    title="Chỉnh sửa bộ ảnh sản phẩm"
                                                >
                                                    <Icon name="grid" /> {imgCount} ảnh
                                                </button>
                                            </td>
                                            <td>{priceRange(p)}</td>
                                            <td className="primary-cell">{stock}</td>
                                            <td>
                                                {p.status === 'ACTIVE' ? (
                                                    <Badge tone="green">Đang bán</Badge>
                                                ) : (
                                                    <Badge tone="red">Ngừng bán</Badge>
                                                )}
                                            </td>
                                            <td>
                                                <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
                                                    <button
                                                        type="button"
                                                        className="btn sm"
                                                        onClick={() => openForm(p)}
                                                    >
                                                        <Icon name="edit" /> Sửa
                                                    </button>
                                                    <button
                                                        type="button"
                                                        className={`btn sm ${
                                                            p.status === 'ACTIVE' ? 'danger' : 'soft'
                                                        }`}
                                                        onClick={() => setToggling(p)}
                                                    >
                                                        {p.status === 'ACTIVE' ? 'Ngừng bán' : 'Mở bán'}
                                                    </button>
                                                </div>
                                            </td>
                                        </tr>
                                    );
                                })
                            )}
                        </tbody>
                    </table>
                </div>
            )}

            {!loading && !error && total > ADMIN_CATALOG_PAGE_SIZE && (
                <Pagination total={total} page={page} pageSize={ADMIN_CATALOG_PAGE_SIZE} onPageChange={setPage} />
            )}

            {details && (
                <AdminProductDetails product={details} onClose={() => setDetails(null)} onEdit={() => {
                    openForm(details);
                    setDetails(null);
                }} />
            )}

            {/* Modal Sửa/Thêm Sản Phẩm */}
            <Modal
                open={!!editing}
                wide
                title={editing === 'new' ? 'Thêm sản phẩm' : 'Sửa sản phẩm'}
                onClose={() => setEditing(null)}
                actions={
                    <>
                        <button type="button" className="btn" onClick={() => setEditing(null)}>
                            Hủy
                        </button>
                        <button
                            type="submit"
                            form="product-form"
                            className="btn primary"
                            disabled={saving || (editing === 'new' && uploadingImages)}
                        >
                            {saving ? 'Đang lưu...' : 'Lưu sản phẩm'}
                        </button>
                    </>
                }
            >
                <form id="product-form" className="stack" onSubmit={submit}>
                    <label className="field">
                        <span>Tên sản phẩm *</span>
                        <input required value={form.name} onChange={set('name')} />
                    </label>
                    <div className="field-row">
                        <label className="field">
                            <span>Thương hiệu *</span>
                            <select required value={form.brandId} onChange={set('brandId')}>
                                <option value="">— Chọn —</option>
                                {brands.map((b) => (
                                    <option key={b.id} value={b.id}>
                                        {b.name}
                                    </option>
                                ))}
                            </select>
                        </label>
                        <label className="field">
                            <span>Danh mục *</span>
                            <select required value={form.categoryId} onChange={set('categoryId')}>
                                <option value="">— Chọn —</option>
                                {categories.map((c) => (
                                    <option key={c.id} value={c.id}>
                                        {c.name}
                                    </option>
                                ))}
                            </select>
                        </label>
                    </div>
                    <label className="field">
                        <span>Mô tả</span>
                        <textarea
                            value={form.description}
                            onChange={set('description')}
                            style={{ minHeight: 80 }}
                        />
                    </label>
                    {editing === 'new' && (
                        <>
                            <h3 style={{ marginTop: 6 }}>Cấu hình đầu tiên</h3>
                            <div className="field-row" style={{ gridTemplateColumns: '1fr 1fr 1fr' }}>
                                <label className="field">
                                    <span>Mã SKU</span>
                                    <input
                                        readOnly
                                        value="Tự động sinh khi lưu"
                                        style={{ background: 'var(--bg-subtle, #f8fafc)', color: 'var(--ink-3, #64748b)' }}
                                        title="Hệ thống sẽ tự sinh mã SKU duy nhất sau khi lưu sản phẩm"
                                    />
                                </label>
                                <label className="field">
                                    <span>Giá bán (₫) *</span>
                                    <input
                                        type="text"
                                        inputMode="numeric"
                                        required
                                        value={form.price}
                                        onChange={set('price')}
                                        placeholder="VD: 45.000.000"
                                    />
                                </label>
                                <label className="field">
                                    <span>
                                        Giá khuyến mãi (₫)
                                        {(() => {
                                            const pct = getDiscountPercent(
                                                parseMoneyDigits(form.price),
                                                form.discountPrice.trim() ? parseMoneyDigits(form.discountPrice) : null
                                            );
                                            return pct ? (
                                                <span className="pc-discount-pill" style={{ marginLeft: 6 }}>-{pct}%</span>
                                            ) : null;
                                        })()}
                                    </span>
                                    <input
                                        type="text"
                                        inputMode="numeric"
                                        value={form.discountPrice}
                                        onChange={set('discountPrice')}
                                        placeholder="Để trống nếu không giảm"
                                    />
                                </label>
                            </div>
                            <div className="field-row" style={{ gridTemplateColumns: '1fr 1fr 1fr' }}>
                                <label className="field">
                                    <span>RAM</span>
                                    <select required value={form.ram} onChange={set('ram')}>
                                        {withCurrentOption(RAM_OPTIONS, form.ram).map((opt) => (
                                            <option key={opt} value={opt}>{opt}</option>
                                        ))}
                                    </select>
                                </label>
                                <label className="field">
                                    <span>Ổ cứng</span>
                                    <select required value={form.storage} onChange={set('storage')}>
                                        {withCurrentOption(STORAGE_OPTIONS, form.storage).map((opt) => (
                                            <option key={opt} value={opt}>{opt}</option>
                                        ))}
                                    </select>
                                </label>
                                <label className="field">
                                    <span>Màu</span>
                                    <input
                                        required
                                        list="laptop-color-presets"
                                        value={form.color}
                                        onChange={set('color')}
                                        placeholder="VD: Bạc, Đen, Xám..."
                                    />
                                </label>
                            </div>
                            <datalist id="laptop-color-presets">
                                {COLOR_PRESETS.map((c) => (
                                    <option key={c} value={c} />
                                ))}
                            </datalist>
                            <p className="small muted">
                                Tồn kho ban đầu là 0; tăng tồn bằng phiếu nhập ở mục Nhận hàng.
                            </p>

                            <h3 style={{ marginTop: 10 }}>Thông số cấu hình phần cứng</h3>
                            <ProductSpecFields value={createSpec} onChange={setCreateSpec} />

                            <h3 style={{ marginTop: 10 }}>Bộ ảnh sản phẩm</h3>
                            <ProductImageGalleryEditor
                                compact
                                images={createImages}
                                urlValue={createImageUrl}
                                onUrlChange={setCreateImageUrl}
                                onAddUrl={addCreateImage}
                                onUploadFiles={(files) => uploadFilesInto(files, setCreateImages)}
                                onRemove={removeCreateImage}
                                onSetPrimary={setCreatePrimaryImage}
                                uploading={uploadingImages}
                                urlPlaceholder="Nhập URL ảnh để thêm lúc tạo (VD: /uploads/products/... hoặc https://...)"
                            />
                        </>
                    )}
                </form>
            </Modal>

            {/* Modal Đổi Trạng Thái Bán Sản Phẩm */}
            <Modal
                open={!!toggling}
                title={toggling?.status === 'ACTIVE' ? 'Ngừng bán sản phẩm?' : 'Mở bán sản phẩm?'}
                onClose={() => setToggling(null)}
                actions={
                    <>
                        <button type="button" className="btn" onClick={() => setToggling(null)}>
                            Hủy
                        </button>
                        <button type="button" className="btn primary" onClick={() => void confirmToggle()}>
                            Xác nhận
                        </button>
                    </>
                }
            >
                <p className="muted">
                    {toggling?.name} sẽ{' '}
                    {toggling?.status === 'ACTIVE'
                        ? 'không thể thêm vào giỏ hàng'
                        : 'được bán trở lại'}.
                </p>
            </Modal>

            {/* Modal Quản Lý Biến Thể */}
            <Modal
                open={!!variantModalProduct}
                wide
                title={`Biến thể: ${variantModalProduct?.name ?? ''}`}
                onClose={() => {
                    setVariantModalProduct(null);
                    setEditingVariant(null);
                }}
                actions={
                    <>
                        <button
                            type="button"
                            className="btn"
                            onClick={() => {
                                setVariantModalProduct(null);
                                setEditingVariant(null);
                            }}
                        >
                            Đóng
                        </button>
                        {!editingVariant && (
                            <button
                                type="button"
                                className="btn primary"
                                onClick={() => openVariantEdit('new')}
                            >
                                <Icon name="plus" /> Thêm biến thể
                            </button>
                        )}
                    </>
                }
            >
                {editingVariant ? (
                    <form className="stack" onSubmit={submitVariant}>
                        <h4>{editingVariant === 'new' ? 'Thêm biến thể mới' : `Chỉnh sửa biến thể ${editingVariant.sku}`}</h4>
                        <div className="field-row" style={{ gridTemplateColumns: '1fr 1fr 1fr' }}>
                            <label className="field">
                                <span>Mã SKU</span>
                                <input
                                    readOnly
                                    value={editingVariant === 'new' ? 'Tự động sinh khi lưu' : variantForm.sku}
                                    style={{ background: 'var(--bg-subtle, #f8fafc)', color: 'var(--ink-3, #64748b)' }}
                                    title="Mã SKU được hệ thống tự sinh duy nhất"
                                />
                            </label>
                            <label className="field">
                                <span>Giá bán (₫) *</span>
                                <input
                                    type="text"
                                    inputMode="numeric"
                                    required
                                    value={variantForm.price}
                                    onChange={(e) =>
                                        setVariantForm((f) => ({ ...f, price: formatMoneyDots(e.target.value) }))
                                    }
                                    placeholder="VD: 45.000.000"
                                />
                            </label>
                            <label className="field">
                                <span>
                                    Giá khuyến mãi (₫)
                                    {(() => {
                                        const pct = getDiscountPercent(
                                            parseMoneyDigits(variantForm.price),
                                            variantForm.discountPrice.trim() ? parseMoneyDigits(variantForm.discountPrice) : null
                                        );
                                        return pct ? (
                                            <span className="pc-discount-pill" style={{ marginLeft: 6 }}>-{pct}%</span>
                                        ) : null;
                                    })()}
                                </span>
                                <input
                                    type="text"
                                    inputMode="numeric"
                                    value={variantForm.discountPrice}
                                    onChange={(e) =>
                                        setVariantForm((f) => ({ ...f, discountPrice: formatMoneyDots(e.target.value) }))
                                    }
                                    placeholder="Để trống nếu không giảm"
                                />
                            </label>
                        </div>
                        <div className="field-row" style={{ gridTemplateColumns: '1fr 1fr 1fr' }}>
                            <label className="field">
                                <span>RAM *</span>
                                <select
                                    required
                                    value={variantForm.ram}
                                    onChange={(e) =>
                                        setVariantForm((f) => ({ ...f, ram: e.target.value }))
                                    }
                                >
                                    {withCurrentOption(RAM_OPTIONS, variantForm.ram).map((opt) => (
                                        <option key={opt} value={opt}>{opt}</option>
                                    ))}
                                </select>
                            </label>
                            <label className="field">
                                <span>Ổ cứng *</span>
                                <select
                                    required
                                    value={variantForm.storage}
                                    onChange={(e) =>
                                        setVariantForm((f) => ({ ...f, storage: e.target.value }))
                                    }
                                >
                                    {withCurrentOption(STORAGE_OPTIONS, variantForm.storage).map((opt) => (
                                        <option key={opt} value={opt}>{opt}</option>
                                    ))}
                                </select>
                            </label>
                            <label className="field">
                                <span>Màu sắc *</span>
                                <input
                                    required
                                    list="variant-color-presets"
                                    value={variantForm.color}
                                    onChange={(e) =>
                                        setVariantForm((f) => ({ ...f, color: e.target.value }))
                                    }
                                    placeholder="VD: Bạc, Đen, Xám..."
                                />
                                <datalist id="variant-color-presets">
                                    {COLOR_PRESETS.map((c) => (
                                        <option key={c} value={c} />
                                    ))}
                                </datalist>
                            </label>
                        </div>
                        <div className="field-row">
                            <label className="field">
                                <span>Trạng thái</span>
                                <select
                                    value={variantForm.status}
                                    onChange={(e) =>
                                        setVariantForm((f) => ({ ...f, status: e.target.value }))
                                    }
                                >
                                    <option value="ACTIVE">ACTIVE (Kinh doanh)</option>
                                    <option value="INACTIVE">INACTIVE (Tạm ngưng)</option>
                                </select>
                            </label>
                        </div>
                        <div className="row" style={{ justifyContent: 'flex-end', gap: 8, marginTop: 12 }}>
                            <button
                                type="button"
                                className="btn"
                                onClick={() => setEditingVariant(null)}
                                disabled={savingVariant}
                            >
                                Hủy sửa
                            </button>
                            <button
                                type="submit"
                                className="btn primary"
                                disabled={savingVariant}
                            >
                                {savingVariant ? 'Đang lưu...' : 'Lưu biến thể'}
                            </button>
                        </div>
                    </form>
                ) : variantLoading ? (
                    <Spinner />
                ) : (
                    <div className="table-wrap">
                        <table className="data-table">
                            <thead>
                                <tr>
                                    <th>SKU</th>
                                    <th>Cấu hình</th>
                                    <th>Màu</th>
                                    <th>Giá</th>
                                    <th>Tồn kho</th>
                                    <th>Trạng thái bán</th>
                                    <th style={{ textAlign: 'right' }}>Thao tác</th>
                                </tr>
                            </thead>
                            <tbody>
                                {productVariants.length === 0 ? (
                                    <tr>
                                        <td colSpan={7} className="table-empty">
                                            Chưa có biến thể nào.
                                        </td>
                                    </tr>
                                ) : (
                                    productVariants.map((v) => {
                                        const isVariantActive = v.active !== false;
                                        return (
                                            <tr key={v.id}>
                                                <td className="primary-cell">{v.sku}</td>
                                                <td>{v.ram} - {v.storage}</td>
                                                <td>{v.color}</td>
                                                <td>
                                                    {hasValidDiscount(v.price, v.discountPrice) ? (
                                                        <div>
                                                            <strong style={{ color: 'var(--orange-dark)' }}>
                                                                {formatMoney(v.discountPrice)}
                                                            </strong>
                                                            <span className="pc-discount-pill" style={{ marginLeft: 6 }}>
                                                                -{getDiscountPercent(v.price, v.discountPrice)}%
                                                            </span>
                                                            <div className="subcell" style={{ textDecoration: 'line-through' }}>
                                                                {formatMoney(v.price)}
                                                            </div>
                                                        </div>
                                                    ) : (
                                                        formatMoney(v.price)
                                                    )}
                                                </td>
                                                <td>{v.quantity ?? 0}</td>
                                                <td>
                                                    {isVariantActive ? (
                                                        <Badge tone="green">Đang bán</Badge>
                                                    ) : (
                                                        <Badge tone="red">Ngừng bán</Badge>
                                                    )}
                                                </td>
                                                <td>
                                                    <div className="row" style={{ justifyContent: 'flex-end', gap: 6 }}>
                                                        <button
                                                            type="button"
                                                            className="btn sm"
                                                            onClick={() => openVariantEdit(v)}
                                                        >
                                                            <Icon name="edit" /> Sửa
                                                        </button>
                                                        <button
                                                            type="button"
                                                            className={`btn sm ${isVariantActive ? 'danger' : 'soft'}`}
                                                            onClick={() => void toggleVariantActive(v)}
                                                        >
                                                            {isVariantActive ? 'Ngừng bán' : 'Mở bán'}
                                                        </button>
                                                    </div>
                                                </td>
                                            </tr>
                                        );
                                    })
                                )}
                            </tbody>
                        </table>
                    </div>
                )}
            </Modal>

            {/* Modal Quản Lý Bộ Ảnh Sản Phẩm */}
            <Modal
                open={!!imageModalProduct}
                wide
                title={`Bộ sưu tập ảnh: ${imageModalProduct?.name ?? ''}`}
                onClose={() => setImageModalProduct(null)}
                actions={
                    <>
                        <button
                            type="button"
                            className="btn"
                            onClick={() => setImageModalProduct(null)}
                            disabled={savingImages}
                        >
                            Hủy
                        </button>
                        <button
                            type="button"
                            className="btn primary"
                            onClick={() => void saveImages()}
                            disabled={savingImages}
                        >
                            {savingImages ? 'Đang lưu ảnh...' : 'Lưu bộ ảnh'}
                        </button>
                    </>
                }
            >
                <div className="stack">
                    <p className="muted">
                        Mỗi sản phẩm có thể có nhiều ảnh. Bạn có thể tải ảnh trực tiếp từ máy tính hoặc thêm đường dẫn ảnh (URL), chọn ảnh chính đại diện hoặc xóa ảnh cũ.
                    </p>

                    <ProductImageGalleryEditor
                        images={imageList}
                        urlValue={newImageUrl}
                        onUrlChange={setNewImageUrl}
                        onAddUrl={addImage}
                        onUploadFiles={(files) => uploadFilesInto(files, setImageList)}
                        onRemove={removeImage}
                        onSetPrimary={setPrimaryImage}
                        uploading={uploadingImages}
                        urlPlaceholder="Ví dụ: /uploads/products/macbook-pro-1.jpg hoặc https://..."
                        emptyText="Sản phẩm chưa có ảnh nào. Hãy tải tệp ảnh hoặc nhập đường dẫn phía trên."
                    />
                </div>
            </Modal>

            {/* Modal Quản Lý Thông Số Cấu Hình Phần Cứng */}
            <Modal
                open={!!specModalProduct}
                wide
                title={`Thông số cấu hình: ${specModalProduct?.name ?? ''}`}
                onClose={() => setSpecModalProduct(null)}
                actions={
                    <>
                        <button
                            type="button"
                            className="btn"
                            onClick={() => setSpecModalProduct(null)}
                            disabled={savingSpec}
                        >
                            Hủy
                        </button>
                        <button
                            type="submit"
                            form="product-spec-form"
                            className="btn primary"
                            disabled={savingSpec}
                        >
                            {savingSpec ? 'Đang lưu...' : 'Lưu cấu hình'}
                        </button>
                    </>
                }
            >
                <form id="product-spec-form" className="stack" onSubmit={submitSpec}>
                    <ProductSpecFields value={specForm} onChange={setSpecForm} />
                </form>
            </Modal>
        </>
    );
};

export default AdminProductPage;
