import { Badge, formatMoney, Modal, ProductImage } from '@/components/ui';
import type { FullProductResponse, ProductSpecificationDto } from '../../types/catalog';
import { getEffectivePrice, hasValidDiscount } from '../../utils/variants';

const specificationLabels: Record<keyof ProductSpecificationDto, string> = {
    cpu: 'CPU',
    gpu: 'GPU',
    screenSize: 'Kích thước màn hình',
    screenResolution: 'Độ phân giải',
    refreshRate: 'Tần số quét',
    battery: 'Dung lượng pin',
    weight: 'Trọng lượng',
    os: 'Hệ điều hành',
};

interface Props {
    product: FullProductResponse;
    onClose: () => void;
    onEdit: () => void;
}

export function AdminProductDetails({ product, onClose, onEdit }: Props) {
    const productIsActive = product.status === 'ACTIVE';
    const images = product.images ?? [];
    const variants = product.variants ?? [];
    const specifications = (Object.keys(specificationLabels) as (keyof ProductSpecificationDto)[])
        .filter((field) => product.specification?.[field]);

    return (
        <Modal open wide title={`Chi tiết sản phẩm · ${product.name}`} onClose={onClose} actions={
            <>
                <button type="button" className="btn" onClick={onClose}>Đóng</button>
                <button type="button" className="btn primary" onClick={onEdit}>Sửa sản phẩm</button>
            </>
        }>
            <div className="stack">
                <div className="row wrap" style={{ gap: 12 }}>
                    <span className="muted">ID {product.id}</span>
                    <span>{product.brandName} · {product.categoryName}</span>
                    {productIsActive ? <Badge tone="green">Đang bán</Badge> : <Badge tone="red">Ngừng bán</Badge>}
                </div>
                {product.description && <p style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{product.description}</p>}

                {images.length > 0 && (
                    <section aria-label="Bộ ảnh sản phẩm" className="row wrap" style={{ gap: 10 }}>
                        {images.map((image, index) => (
                            <ProductImage key={image.id ?? index} src={image.imageUrl} alt={`${product.name} · ảnh ${index + 1}`}
                                style={{ width: 112, height: 84, objectFit: 'contain', borderRadius: 8, background: 'var(--canvas)' }} />
                        ))}
                    </section>
                )}

                <section>
                    <h3>Thông số kỹ thuật</h3>
                    {specifications.length === 0 ? <p className="muted">Chưa có thông số.</p> : (
                        <dl className="field-row" style={{ marginTop: 8 }}>
                            {specifications.map((field) => (
                                <div key={field} style={{ overflowWrap: 'anywhere' }}>
                                    <dt className="muted">{specificationLabels[field]}</dt>
                                    <dd>{product.specification?.[field]}</dd>
                                </div>
                            ))}
                        </dl>
                    )}
                </section>

                <section>
                    <h3>Biến thể</h3>
                    {variants.length === 0 ? <p className="muted">Chưa có biến thể.</p> : (
                        <div className="table-wrap" style={{ marginTop: 8 }}>
                            <table className="data-table">
                                <thead><tr><th>SKU</th><th>Cấu hình</th><th>Giá bán</th><th>Tồn kho</th><th>Trạng thái</th></tr></thead>
                                <tbody>
                                    {variants.map((variant) => (
                                        <tr key={variant.id}>
                                            <td>{variant.sku}</td>
                                            <td>{[variant.ram, variant.storage, variant.color].filter(Boolean).join(' · ') || '—'}</td>
                                            <td>
                                                <div>{formatMoney(getEffectivePrice(variant))}</div>
                                                {hasValidDiscount(variant.price, variant.discountPrice) && (
                                                    <del className="subcell">{formatMoney(variant.price)}</del>
                                                )}
                                            </td>
                                            <td>{variant.quantity}</td>
                                            <td>
                                                {productIsActive && variant.active !== false && variant.status === 'ACTIVE'
                                                    ? 'Đang bán' : 'Ngừng bán'}
                                            </td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    )}
                </section>
            </div>
        </Modal>
    );
}
