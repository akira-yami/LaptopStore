import { useAuth } from '@/app/providers/AuthProvider';
import { formatMoney, Icon, ProductImage, useToast } from '@/components/ui';
import React, { useMemo, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import type { ProductSummaryResponse } from '../types/catalog';
import { getDiscountPercent } from '../utils/variants';
import { AddToCartDialog } from './AddToCartDialog';

interface Props {
    product: ProductSummaryResponse;
}

const compactResolution = (res?: string | null): string | null => {
    if (!res) return null;
    const trimmed = res.trim();
    if (!trimmed) return null;
    if (/oled/i.test(trimmed)) return 'OLED';
    if (/3456|3200|3072|3024/i.test(trimmed)) return '3K';
    if (/2880/i.test(trimmed)) return '2.8K';
    if (/2560/i.test(trimmed)) return 'WQXGA';
    if (/1920\s*x\s*1200/i.test(trimmed)) return 'FHD+';
    if (/1920\s*x\s*1080/i.test(trimmed)) return 'FHD';
    return trimmed;
};

const ProductCard: React.FC<Props> = ({ product }) => {
    const { isAuthenticated, isLoading } = useAuth();
    const location = useLocation();
    const navigate = useNavigate();
    const toast = useToast();
    const [dialogMode, setDialogMode] = useState<'add' | 'buy' | null>(null);
    const [activeImageIdx, setActiveImageIdx] = useState(0);

    const href = `/products/${product.id}`;
    const configuration = product.availableConfiguration;
    const isInStock = configuration !== null && configuration !== undefined;

    const images = useMemo(() => {
        const list = (product.imageUrls ?? []).filter((u): u is string => Boolean(u && u.trim()));
        if (list.length > 0) return list;
        return product.thumbnailImage ? [product.thumbnailImage] : [];
    }, [product.imageUrls, product.thumbnailImage]);

    const currentImage = images[activeImageIdx] ?? product.thumbnailImage;

    const effectivePrice = configuration?.price ?? product.startingPrice;
    const originalPrice = configuration?.originalPrice ?? product.originalPrice ?? null;
    const discountPercent =
        configuration?.discountPercent ??
        product.discountPercent ??
        getDiscountPercent(originalPrice, effectivePrice);
    const hasDiscount =
        discountPercent != null &&
        discountPercent > 0 &&
        originalPrice != null &&
        effectivePrice != null &&
        effectivePrice < originalPrice;

    const reviewCount = product.reviewCount ?? 0;
    const averageRating = product.averageRating ?? 0;
    const resLabel = compactResolution(product.screenResolution);
    const screenText = [product.screenSize, resLabel ? `(${resLabel}` : null].filter(Boolean).join(' ');

    const openAction = (mode: 'add' | 'buy') => {
        if (!isAuthenticated) {
            toast(mode === 'buy' ? 'Đăng nhập để mua ngay sản phẩm.' : 'Đăng nhập để thêm sản phẩm vào giỏ hàng.');
            navigate('/login', { state: { from: location } });
            return;
        }
        setDialogMode(mode);
    };

    return (
        <article className="product-card">
            <div className="pc-media-wrap">
                <Link to={href} className="product-visual" aria-label={`Xem ${product.name}`}>
                    <ProductImage
                        src={currentImage}
                        alt={product.name}
                        hint={`${product.categoryName} ${product.name}`}
                    />
                </Link>

                {hasDiscount && (
                    <span className="pc-badge-discount">
                        <Icon name="flame" className="pc-badge-icon" />
                        Giảm {discountPercent}%
                    </span>
                )}

                {product.bestSeller && (
                    <span className="pc-badge-bestseller">
                        <Icon name="star" className="pc-ribbon-star" />
                        <span>Bán{' '}<br />chạy</span>
                    </span>
                )}

                {images.length > 1 && (
                    <div className="pc-dots" role="tablist" aria-label="Xem nhanh ảnh sản phẩm">
                        {images.slice(0, 4).map((imgUrl, idx) => (
                            <button
                                key={`${imgUrl}-${idx}`}
                                type="button"
                                role="tab"
                                aria-selected={idx === activeImageIdx}
                                aria-label={`Ảnh ${idx + 1}`}
                                className={`pc-dot ${idx === activeImageIdx ? 'active' : ''}`}
                                onClick={(e) => {
                                    e.preventDefault();
                                    setActiveImageIdx(idx);
                                }}
                            />
                        ))}
                    </div>
                )}
            </div>

            <div className="product-card-content">
                <div className="pc-head">
                    <div className="pc-head-main">
                        <p className="product-meta">
                            {[product.brandName, product.categoryName].filter(Boolean).join(' • ')}
                        </p>
                        <h3>
                            <Link to={href}>{product.name}</Link>
                        </h3>
                        <div className="pc-rating-row">
                            {reviewCount > 0 ? (
                                <>
                                    <span className="pc-rating-star" aria-hidden="true">★</span>
                                    <strong className="pc-rating-score">{averageRating.toFixed(1)}</strong>
                                    <span className="pc-rating-sep" aria-hidden="true">|</span>
                                    <span className="pc-rating-count">({reviewCount} đánh giá)</span>
                                </>
                            ) : (
                                <span className="pc-rating-empty">Chưa có đánh giá</span>
                            )}
                        </div>
                    </div>
                </div>

                {(product.cpu || product.gpu || product.screenSize || product.battery) ? (
                    <div className="pc-specs">
                        {product.cpu && (
                            <div className="pc-spec-tile">
                                <span className="pc-spec-ico" aria-hidden="true"><Icon name="cpu" /></span>
                                <div className="pc-spec-text">
                                    <span className="pc-spec-label">CPU</span>
                                    <strong className="pc-spec-val" title={product.cpu}>{product.cpu}</strong>
                                </div>
                            </div>
                        )}
                        {product.gpu && (
                            <div className="pc-spec-tile">
                                <span className="pc-spec-ico" aria-hidden="true"><Icon name="gpu" /></span>
                                <div className="pc-spec-text">
                                    <span className="pc-spec-label">GPU</span>
                                    <strong className="pc-spec-val" title={product.gpu}>{product.gpu}</strong>
                                </div>
                            </div>
                        )}
                        {product.screenSize && (
                            <div className="pc-spec-tile">
                                <span className="pc-spec-ico" aria-hidden="true"><Icon name="monitor" /></span>
                                <div className="pc-spec-text">
                                    <span className="pc-spec-label">Màn hình</span>
                                    <strong className="pc-spec-val pc-spec-screen">
                                        <span>{screenText}{resLabel && !product.refreshRate ? ')' : resLabel ? ',' : ''}</span>
                                        {product.refreshRate && (
                                            <span className="pc-hz-pill">{product.refreshRate}</span>
                                        )}
                                        {resLabel && product.refreshRate ? ')' : ''}
                                    </strong>
                                </div>
                            </div>
                        )}
                        {product.battery && (
                            <div className="pc-spec-tile">
                                <span className="pc-spec-ico" aria-hidden="true"><Icon name="battery" /></span>
                                <div className="pc-spec-text">
                                    <span className="pc-spec-label">Pin</span>
                                    <strong className="pc-spec-val">{product.battery}</strong>
                                </div>
                            </div>
                        )}
                    </div>
                ) : (
                    <Link className="text-btn small product-spec-link" to={href}>
                        Xem thông số <Icon name="arrow-right" />
                    </Link>
                )}

                <div className="card-foot">
                    <div className="pc-commerce">
                        <div className="pc-price-col">
                            {effectivePrice != null ? (
                                <>
                                    <div className="pc-price-line">
                                        <span className="price">{formatMoney(effectivePrice)}</span>
                                        {hasDiscount && (
                                            <span className="pc-discount-pill">-{discountPercent}%</span>
                                        )}
                                    </div>
                                    {hasDiscount && originalPrice != null && (
                                        <div className="pc-original-price">{formatMoney(originalPrice)}</div>
                                    )}
                                </>
                            ) : (
                                <div className="muted small">Liên hệ báo giá</div>
                            )}
                        </div>

                        {configuration !== undefined && (
                            <div className="pc-delivery-col">
                                <span className={`card-stock ${isInStock ? 'in-stock' : 'out-of-stock'}`}>
                                    <span className="dot" />
                                    {isInStock ? 'Còn hàng' : 'Tạm hết hàng'}
                                </span>
                                <span className="pc-shipping">
                                    <Icon name="truck" />
                                    Giao nhanh 2–4 giờ
                                </span>
                            </div>
                        )}
                    </div>

                    <div className="pc-actions">
                        <button
                            type="button"
                            className="pc-btn-cart"
                            aria-haspopup="dialog"
                            disabled={isLoading || configuration === null}
                            onClick={() => openAction('add')}
                        >
                            <Icon name="cart" />
                            <span>Thêm vào giỏ</span>
                        </button>
                        <button
                            type="button"
                            className="pc-btn-buy"
                            aria-haspopup="dialog"
                            disabled={isLoading || configuration === null}
                            onClick={() => openAction('buy')}
                        >
                            <Icon name="bolt" />
                            <span>Mua ngay</span>
                        </button>
                    </div>
                </div>
            </div>

            {dialogMode && (
                <AddToCartDialog
                    product={product}
                    mode={dialogMode}
                    onDismiss={() => setDialogMode(null)}
                />
            )}
        </article>
    );
};

export const ProductCardSkeleton: React.FC = () => (
    <div className="product-card" aria-hidden="true">
        <div className="product-visual skeleton" />
        <div className="product-card-content product-card-loading">
            <div className="skeleton" style={{ height: 12, width: '40%' }} />
            <div className="skeleton" style={{ height: 22, width: '75%' }} />
            <div className="skeleton" style={{ height: 16, width: '50%' }} />
            <div className="skeleton" style={{ height: 96, borderRadius: 10 }} />
            <div className="skeleton" style={{ height: 42, width: '100%' }} />
            <div className="skeleton" style={{ height: 42, borderRadius: 10 }} />
        </div>
    </div>
);

export default ProductCard;
