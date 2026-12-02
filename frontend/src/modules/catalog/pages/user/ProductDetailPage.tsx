import { useAuth } from '@/app/providers/AuthProvider';
import { useCart } from '@/app/providers/CartProvider';
import { apiErrorMessage, Badge, EmptyState, formatMoney, Icon, ProductImage, Spinner, useToast } from '@/components/ui';
import { env } from '@/config/env';
import { reviewApi } from '@/modules/review/api/reviewApi';
import { Avatar, StarRating } from '@/modules/review/components/ReviewUI';
import { Review, ReviewSummary } from '@/modules/review/types';
import React, { useEffect, useMemo, useState } from 'react';
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { catalogApi } from '../../api/catalogApi';
import ProductCompare from '../../components/ProductCompare';
import { ProductResponse, VariantSnapshot } from '../../types/catalog';
import { getDiscountPercent, getEffectivePrice, hasValidDiscount, isSellableVariant } from '../../utils/variants';

// Kênh công khai không còn phơi tồn kho; giới hạn số lượng mua mỗi lần bằng cận trên hợp lý phía client.
const MAX_QUANTITY_PER_ORDER = 10;

const ProductDetailPage: React.FC = () => {
    const { productId } = useParams<{ productId: string }>();
    const [searchParams] = useSearchParams();
    const requestedVariantId = Number(searchParams.get('variantId') ?? '');
    const { isAuthenticated } = useAuth();
    const { addItem } = useCart();
    const toast = useToast();
    const navigate = useNavigate();
    const location = useLocation();

    const [product, setProduct] = useState<ProductResponse | null>(null);
    const [selectedVariant, setSelectedVariant] = useState<VariantSnapshot | null>(null);
    const [imageIndex, setImageIndex] = useState(0);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [busy, setBusy] = useState<'add' | 'buy' | null>(null);
    const [quantity, setQuantity] = useState(1);
    const [summary, setSummary] = useState<ReviewSummary | null>(null);
    const [reviews, setReviews] = useState<Review[]>([]);

    useEffect(() => {
        const id = Number(productId);
        if (!Number.isFinite(id)) {
            setError('Đường dẫn sản phẩm không hợp lệ.');
            setLoading(false);
            return;
        }
        let cancelled = false;
        setLoading(true);
        setError(null);
        setImageIndex(0);
        setQuantity(1);
        catalogApi.getProductById(id)
            .then((data) => {
                if (cancelled) return;
                setProduct(data);
                const variants = data.variants ?? [];
                const deepLinked = Number.isSafeInteger(requestedVariantId) && requestedVariantId > 0
                    ? variants.find((v) => v.id === requestedVariantId)
                    : undefined;
                setSelectedVariant(deepLinked ?? variants.find(isSellableVariant) ?? variants[0] ?? null);
            })
            .catch(() => !cancelled && setError('Không thể tải thông tin sản phẩm. Sản phẩm có thể không tồn tại hoặc đã ngừng kinh doanh.'))
            .finally(() => !cancelled && setLoading(false));

        // Đánh giá là phần phụ: lỗi thì chỉ ẩn khối đánh giá.
        reviewApi.getProductReviewSummary(id).then((s) => !cancelled && setSummary(s)).catch(() => setSummary(null));
        reviewApi.getProductReviews(id, 0, 3).then((p) => !cancelled && setReviews(p.content)).catch(() => setReviews([]));
        return () => { cancelled = true; };
    }, [productId, requestedVariantId]);

    const images = useMemo(() => [...(product?.images ?? [])].sort(
        (a, b) => Number(b.isPrimary) - Number(a.isPrimary) || (a.id ?? 0) - (b.id ?? 0),
    ), [product]);
    const currentImage = images[imageIndex]?.imageUrl ?? null;
    const variants = product?.variants ?? [];
    const isProductActive = !product?.status || product.status.toUpperCase() === 'ACTIVE';
    const canBuy = isProductActive && !!selectedVariant && isSellableVariant(selectedVariant);

    useEffect(() => {
        setQuantity(1);
    }, [selectedVariant?.id]);

    const addToCart = async (mode: 'add' | 'buy') => {
        if (!product || !selectedVariant || !canBuy) return;
        if (!isAuthenticated) {
            toast('Đăng nhập để thêm sản phẩm vào giỏ hàng.');
            navigate('/login', { state: { from: location } });
            return;
        }
        try {
            setBusy(mode);
            const updatedCart = await addItem(selectedVariant.id, quantity);
            if (mode === 'buy') {
                const targetItem = updatedCart.items.find((i) => i.variantId === selectedVariant.id);
                navigate(targetItem ? `/checkout?items=${targetItem.cartItemId}` : '/checkout');
            } else {
                toast(`Đã thêm ${quantity} × ${product.name} vào giỏ hàng.`, { action: { label: 'Xem giỏ', to: '/cart' } });
            }
        } catch (err) {
            toast(apiErrorMessage(err, 'Không thể thêm vào giỏ. Sản phẩm có thể đã hết hàng.'), { tone: 'error' });
        } finally {
            setBusy(null);
        }
    };

    if (loading) return <div className="ls-container section"><Spinner label="Đang tải sản phẩm" /></div>;

    if (error || !product) {
        return (
            <div className="ls-container section">
                <EmptyState icon="search" title="Không tìm thấy sản phẩm" copy={error ?? undefined} action={{ label: 'Quay lại danh sách laptop', to: '/products' }} />
            </div>
        );
    }

    const spec = product.specification;
    const descriptionParagraphs = product.description?.trim().split(/\r?\n[ \t]*\r?\n/).filter(
        (paragraph) => paragraph.trim().length > 0,
    ) ?? [];
    const display = [spec?.screenSize, spec?.screenResolution, spec?.refreshRate].filter(Boolean).join(' · ');
    const detailImage = images.find((image) => !image.isPrimary && image.imageUrl !== currentImage);
    const highlights = [
        { heading: 'Hiệu năng', rows: [['CPU', spec?.cpu], ['GPU', spec?.gpu]] },
        { heading: 'Màn hình', rows: [['Kích thước', spec?.screenSize], ['Độ phân giải', spec?.screenResolution], ['Tần số quét', spec?.refreshRate]] },
        { heading: 'Pin và trọng lượng', rows: [['Dung lượng pin', spec?.battery], ['Trọng lượng', spec?.weight]] },
    ].map(({ heading, rows }) => ({ heading, rows: rows.filter(([, value]) => value?.trim()) }))
        .filter(({ rows }) => rows.length > 0);
    const specRows: [string, string | undefined][] = [
        ['RAM', selectedVariant?.ram],
        ['Ổ cứng', selectedVariant?.storage],
        ['Hệ điều hành', spec?.os],
    ];
    const ratingText = summary && summary.totalReviews > 0
        ? `${summary.averageRating.toFixed(1)} · ${summary.totalReviews} đánh giá`
        : 'Chưa có đánh giá';

    return (
        <div className="ls-container section product-showcase">
            <div className="breadcrumb">
                <Link to="/">Trang chủ</Link><span>/</span>
                <Link to="/products">Laptop</Link><span>/</span>
                {product.categoryName && <><Link to={`/products?categoryName=${encodeURIComponent(product.categoryName)}`}>{product.categoryName}</Link><span>/</span></>}
                <span>{product.name}</span>
            </div>

            <section className="product-detail" data-enter>
                <div className="detail-gallery">
                    <div className="main-product-image">
                        <ProductImage src={currentImage} alt={product.name} hint={`${product.categoryName} ${product.name}`} loading="eager" />
                    </div>
                    {images.length > 1 && (
                        <div className="thumbs" role="group" aria-label="Chọn góc nhìn sản phẩm">
                            {images.map((img, i) => (
                                <button
                                    key={img.id ?? img.imageUrl}
                                    type="button"
                                    className={`thumb ${i === imageIndex ? 'active' : ''}`}
                                    onClick={() => setImageIndex(i)}
                                    aria-label={`Hình sản phẩm ${i + 1}`}
                                    aria-pressed={i === imageIndex}
                                >
                                    <ProductImage src={img.imageUrl} alt="" hint={product.name} />
                                </button>
                            ))}
                        </div>
                    )}
                    <div className="row wrap muted small" style={{ marginTop: 22, gap: 24 }}>
                        <span className="row gap8"><Icon name="shield" /> Bảo hành chính hãng</span>
                        <span className="row gap8"><Icon name="truck" /> Giao hàng miễn phí</span>
                    </div>
                </div>

                <div className="detail-info">
                    <h1>{product.name}</h1>
                    <div className="rating rating-prominent">
                        {summary && summary.totalReviews > 0 ? (
                            <>
                                <StarRating rating={summary.averageRating} size="sm" />
                                <strong className="rating-score">{summary.averageRating.toFixed(1)}</strong>
                                <span className="muted">· {summary.totalReviews} đánh giá</span>
                            </>
                        ) : (
                            <span>{ratingText}</span>
                        )}
                    </div>
                    {(display || spec?.battery) && (
                        <p className="detail-quick-spec">{[display, spec?.battery && `Pin ${spec.battery}`].filter(Boolean).join(' / ')}</p>
                    )}
                    <div className="detail-compare-actions">
                        <a href="#product-specs" className="text-btn"><Icon name="orders" /> Thông số</a>
                        <ProductCompare key={product.id} product={product} variant={selectedVariant} />
                    </div>

                    {variants.length > 0 ? (
                        <>
                            <strong className="small">Chọn cấu hình</strong>
                            <div className="variant-options">
                                {variants.map((v) => (
                                    <button
                                        key={v.id}
                                        type="button"
                                        className={`variant-option ${selectedVariant?.id === v.id ? 'active' : ''}`}
                                        onClick={() => setSelectedVariant(v)}
                                        aria-pressed={selectedVariant?.id === v.id}
                                    >
                                        <strong>{v.ram} / {v.storage}</strong><br />
                                        <span className="small">{v.color}{!isSellableVariant(v) ? ' · Hết hàng' : ''}</span>
                                    </button>
                                ))}
                            </div>
                            {selectedVariant && <span className="small muted">SKU {selectedVariant.sku} · Màu {selectedVariant.color}</span>}
                            <div className="detail-price">
                                {selectedVariant ? (
                                    hasValidDiscount(selectedVariant.price, selectedVariant.discountPrice) ? (
                                        <span className="row" style={{ alignItems: 'center', gap: 10, flexWrap: 'wrap' }}>
                                            <span>{formatMoney(getEffectivePrice(selectedVariant))}</span>
                                            <span className="pc-discount-pill">
                                                -{getDiscountPercent(selectedVariant.price, selectedVariant.discountPrice)}%
                                            </span>
                                            <span className="pc-original-price" style={{ fontSize: 16, marginTop: 0 }}>
                                                {formatMoney(selectedVariant.price)}
                                            </span>
                                        </span>
                                    ) : (
                                        formatMoney(selectedVariant.price)
                                    )
                                ) : (
                                    '—'
                                )}
                            </div>
                            {canBuy
                                ? <Badge tone="green">Còn hàng · Sẵn sàng giao</Badge>
                                : <Badge tone="red">Tạm hết hàng</Badge>}
                        </>
                    ) : (
                        <div className="notice" style={{ margin: '18px 0' }}>
                            <Icon name="alert" />
                            <div><strong>Sản phẩm đang cập nhật cấu hình</strong><p>Liên hệ hotline <a href={`tel:${env.supportPhone}`}>{env.supportPhone}</a> để được tư vấn.</p></div>
                        </div>
                    )}

                    {canBuy && (
                        <div className="row" style={{ marginTop: 14, gap: 12, alignItems: 'center' }}>
                            <strong className="small">Số lượng</strong>
                            <div className="quantity">
                                <button
                                    type="button"
                                    aria-label="Giảm số lượng"
                                    disabled={busy !== null || quantity <= 1}
                                    onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                                >
                                    −
                                </button>
                                <span aria-live="polite">{quantity}</span>
                                <button
                                    type="button"
                                    aria-label="Tăng số lượng"
                                    disabled={busy !== null || quantity >= MAX_QUANTITY_PER_ORDER}
                                    onClick={() => setQuantity((q) => Math.min(MAX_QUANTITY_PER_ORDER, q + 1))}
                                >
                                    +
                                </button>
                            </div>
                        </div>
                    )}

                    <div className="detail-actions">
                        <button type="button" className="btn primary" disabled={!canBuy || busy !== null} onClick={() => void addToCart('buy')}>
                            {busy === 'buy' ? 'Đang xử lý...' : 'Mua ngay'}
                        </button>
                        <button type="button" className="btn" disabled={!canBuy || busy !== null} onClick={() => void addToCart('add')}>
                            <Icon name="cart" /> {busy === 'add' ? 'Đang thêm...' : 'Thêm vào giỏ'}
                        </button>
                    </div>

                </div>
            </section>

            {(descriptionParagraphs.length > 0 || highlights.length > 0) && (
                <section className="product-overview" aria-labelledby="product-overview-heading" data-moment>
                    <div className="overview-intro">
                        <h2 id="product-overview-heading">Tổng quan sản phẩm</h2>
                        {descriptionParagraphs.map((paragraph, index) => (
                            <p key={index}>{paragraph}</p>
                        ))}
                    </div>
                    <div className={detailImage ? "overview-body with-photo" : "overview-body"}>
                        {detailImage && (
                            <div className="overview-photo">
                                <ProductImage src={detailImage.imageUrl} alt={`Góc nhìn khác của ${product.name}`} hint={product.name} />
                            </div>
                        )}
                        {highlights.length > 0 && (
                            <div className="overview-highlights">
                                {highlights.map(({ heading, rows }) => (
                                    <div className="overview-highlight" key={heading}>
                                        <h3>{heading}</h3>
                                        <dl>
                                            {rows.map(([label, value]) => (
                                                <div key={label}><dt>{label}</dt><dd>{value}</dd></div>
                                            ))}
                                        </dl>
                                    </div>
                                ))}
                            </div>
                        )}
                    </div>
                </section>
            )}

            <section className="product-detail-footer">
                <div className="grid2">
                    <div className="panel">
                        <h2 id="product-specs" className="panel-title">Bộ nhớ và hệ điều hành</h2>
                        <table className="spec-table">
                            <tbody>
                                {specRows.map(([label, value]) => (
                                    <tr key={label}><td>{label}</td><td>{value || 'Đang cập nhật'}</td></tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                    <div className="panel">
                        <div className="row between" style={{ alignItems: 'center' }}>
                            <h2>Đánh giá của khách hàng</h2>
                            <div className="row" style={{ gap: 10, alignItems: 'center' }}>
                                {summary && summary.totalReviews > 0 && (
                                    <StarRating rating={summary.averageRating} size="sm" />
                                )}
                                <span className="rating-large">{summary && summary.totalReviews > 0 ? summary.averageRating.toFixed(1) : '–'}</span>
                            </div>
                        </div>
                        {reviews.length > 0 ? reviews.map((r) => {
                            const reviewerName = r.reviewerName?.trim() || 'Khách đã mua';
                            return (
                                <div className="review-item" key={r.id}>
                                    <div className="row between" style={{ gap: 12, alignItems: 'center' }}>
                                        <div className="row" style={{ gap: 10, alignItems: 'center' }}>
                                            <Avatar name={reviewerName} avatarUrl={r.reviewerAvatarUrl} size="sm" />
                                            <div>
                                                <strong className="small" style={{ display: 'block' }}>{reviewerName}</strong>
                                                {r.variantName && <span className="small muted">{r.variantName}</span>}
                                            </div>
                                        </div>
                                        <span className="small muted">{new Date(r.createdAt).toLocaleDateString('vi-VN')}</span>
                                    </div>
                                    <div style={{ marginTop: 10 }}>
                                        <StarRating rating={r.rating} size="sm" />
                                    </div>
                                    {r.comment && <p>{r.comment}</p>}
                                    <div style={{ marginTop: 8 }}>
                                        <Badge tone="green">Đã mua hàng</Badge>
                                    </div>
                                </div>
                            );
                        }) : (
                            <div className="review-item">
                                <p className="muted">Chưa có đánh giá công khai cho sản phẩm này. Cảm nhận của bạn sẽ giúp người mua tiếp theo lựa chọn dễ dàng hơn.</p>
                            </div>
                        )}
                        <Link to={`/products/${product.id}/reviews`} className="text-btn small">Xem tất cả đánh giá <Icon name="arrow-right" /></Link>
                    </div>
                </div>
            </section>
        </div>
    );
};

export default ProductDetailPage;
