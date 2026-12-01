import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { apiErrorMessage, Badge, EmptyState, Icon, PageHeading, Pager, Spinner } from '@/components/ui';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { reviewApi } from '../../api/reviewApi';
import { Review, ReviewSummary } from '../../types';
import { formatReviewDate } from '../../utils/reviewFormat';
import { Avatar, StarRating } from '../../components/ReviewUI';

const PAGE_SIZE = 5;

const EMPTY_SUMMARY: ReviewSummary = {
    productId: 0,
    averageRating: 0,
    totalReviews: 0,
    ratingCounts: { 1: 0, 2: 0, 3: 0, 4: 0, 5: 0 }
};

const ProductReviewsPage: React.FC = () => {
    const navigate = useNavigate();
    const { productId } = useParams<{ productId: string }>();
    const id = Number(productId);

    const [productName, setProductName] = useState<string>('Sản phẩm');
    const [summary, setSummary] = useState<ReviewSummary>(EMPTY_SUMMARY);
    const [reviews, setReviews] = useState<Review[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [starFilter, setStarFilter] = useState<number | null>(null);
    const [page, setPage] = useState(0);
    const [totalPages, setTotalPages] = useState(0);

    useEffect(() => {
        if (!id || Number.isNaN(id)) {
            setLoading(false);
            return;
        }
        let cancelled = false;
        setLoading(true);
        setError(null);

        const listPromise = starFilter === null
            ? reviewApi.getProductReviews(id, page, PAGE_SIZE)
            : reviewApi.getProductReviews(id, 0, 200);

        Promise.all([
            reviewApi.getProductReviewSummary(id),
            listPromise,
            catalogApi.getProductById(id).catch(() => null)
        ])
            .then(([sumRes, pageRes, productRes]) => {
                if (cancelled) return;
                setSummary({
                    ...sumRes,
                    averageRating: Number(sumRes.averageRating ?? 0),
                    totalReviews: Number(sumRes.totalReviews ?? 0),
                    ratingCounts: {
                        1: Number(sumRes.ratingCounts?.[1] ?? 0),
                        2: Number(sumRes.ratingCounts?.[2] ?? 0),
                        3: Number(sumRes.ratingCounts?.[3] ?? 0),
                        4: Number(sumRes.ratingCounts?.[4] ?? 0),
                        5: Number(sumRes.ratingCounts?.[5] ?? 0)
                    }
                });
                const loaded = pageRes.content ?? [];
                setReviews(loaded);
                setTotalPages(pageRes.totalPages ?? 1);
                setProductName(productRes?.name ?? loaded[0]?.productName ?? 'Sản phẩm');
            })
            .catch(err => {
                if (!cancelled) {
                    setError(apiErrorMessage(err, 'Không thể tải đánh giá sản phẩm.'));
                }
            })
            .finally(() => {
                if (!cancelled) setLoading(false);
            });

        return () => {
            cancelled = true;
        };
    }, [id, page, starFilter]);

    const filtered = starFilter ? reviews.filter(r => r.rating === starFilter) : reviews;
    const effectiveTotalPages = starFilter
        ? Math.max(1, Math.ceil(filtered.length / PAGE_SIZE))
        : totalPages;
    const paged = starFilter
        ? filtered.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE)
        : reviews;

    const selectStar = (star: number | null) => {
        setStarFilter(star);
        setPage(0);
    };

    return (
        <div className="ls-container section">
            <div className="breadcrumb">
                <Link to="/">Trang chủ</Link><span>/</span>
                <Link to="/products">Laptop</Link><span>/</span>
                {id ? <><Link to={`/products/${id}`}>{productName}</Link><span>/</span></> : null}
                <span>Đánh giá</span>
            </div>

            <PageHeading
                eyebrow="Đánh giá đã xác thực"
                title={`Đánh giá từ người đã mua — ${productName}`}
                sub="Những trải nghiệm thực tế giúp bạn chọn máy tự tin hơn."
                actions={
                    <button type="button" className="btn" onClick={() => navigate(`/products/${id}`)}>
                        <Icon name="arrow-left" /> Quay lại sản phẩm
                    </button>
                }
            />

            {error && (
                <div className="notice red" role="alert" style={{ marginBottom: 20 }}>
                    <Icon name="alert" />
                    <div>{error}</div>
                </div>
            )}

            <section className="panel grid2" style={{ alignItems: 'center', marginBottom: 20 }}>
                <div>
                    <div
                        className="detail-price"
                        style={{ marginTop: 0, color: '#ea580c', fontSize: 'clamp(36px, 4vw, 48px)', fontWeight: 800, lineHeight: 1.05 }}
                    >
                        {summary.totalReviews ? summary.averageRating.toFixed(1) : '–'} <span style={{ fontSize: '0.55em', fontWeight: 700, opacity: 0.78 }}>/ 5</span>
                    </div>
                    <div className="row wrap gap12" style={{ marginTop: 12, alignItems: 'center' }}>
                        <StarRating rating={summary.averageRating} size="lg" />
                        <span className="small muted">{summary.totalReviews} đánh giá · Từ khách đã nhận hàng</span>
                    </div>
                </div>

                {/* Phân bố số sao, bấm vào một dòng để lọc */}
                <div className="stack" style={{ gap: 8 }}>
                    {([5, 4, 3, 2, 1] as const).map(star => {
                        const count = summary.ratingCounts[star] ?? 0;
                        const percent = summary.totalReviews ? (count / summary.totalReviews) * 100 : 0;
                        const active = starFilter === star;
                        return (
                            <button
                                key={star}
                                type="button"
                                onClick={() => selectStar(active ? null : star)}
                                disabled={!count}
                                className="row"
                                style={{
                                    width: '100%',
                                    gap: 12,
                                    padding: '6px 10px',
                                    borderRadius: 10,
                                    border: active ? '1px solid var(--orange)' : '1px solid transparent',
                                    background: active ? 'var(--surface-soft, transparent)' : 'transparent',
                                    color: 'var(--ink)',
                                    cursor: count ? 'pointer' : 'default',
                                    opacity: count ? 1 : 0.45,
                                }}
                            >
                                <span style={{ width: 42, textAlign: 'left', fontWeight: 600 }}>{star} ★</span>
                                <span style={{ flex: 1, height: 8, borderRadius: 999, background: 'var(--line)', overflow: 'hidden' }}>
                                    <span style={{ display: 'block', height: '100%', borderRadius: 999, background: 'var(--orange)', width: `${percent}%` }} />
                                </span>
                                <span className="small muted" style={{ width: 32, textAlign: 'right' }}>{count}</span>
                            </button>
                        );
                    })}
                </div>
            </section>

            {starFilter && (
                <div className="row wrap gap12" style={{ marginBottom: 16 }}>
                    <span className="small muted">Đang xem đánh giá {starFilter} sao</span>
                    <button type="button" className="text-btn small" onClick={() => selectStar(null)}>
                        Bỏ lọc
                    </button>
                </div>
            )}

            {loading ? (
                <div className="panel"><Spinner label="Đang tải đánh giá" /></div>
            ) : paged.length === 0 ? (
                <EmptyState
                    icon="star"
                    title="Sản phẩm chưa có đánh giá nào"
                    copy="Cảm nhận từ những khách hàng đã nhận hàng sẽ xuất hiện tại đây."
                    action={id ? { label: 'Quay lại sản phẩm', to: `/products/${id}` } : undefined}
                />
            ) : (
                <div className="stack" style={{ gap: 14 }}>
                    {paged.map(r => {
                        const reviewerName = r.reviewerName?.trim() || 'Khách đã mua';
                        return (
                            <article key={r.id} className="panel stack" style={{ gap: 12 }}>
                                <div className="row between wrap" style={{ gap: 12, alignItems: 'center' }}>
                                    <div className="row" style={{ gap: 12, alignItems: 'center' }}>
                                        <Avatar name={reviewerName} avatarUrl={r.reviewerAvatarUrl} />
                                        <div>
                                            <div className="row wrap gap8" style={{ alignItems: 'center' }}>
                                                <strong>{reviewerName}</strong>
                                                <Badge tone="green">Đã mua hàng</Badge>
                                            </div>
                                            {r.variantName && <div className="small muted" style={{ marginTop: 2 }}>{r.variantName}</div>}
                                        </div>
                                    </div>
                                    <time className="small muted">{formatReviewDate(r.createdAt)}</time>
                                </div>
                                <StarRating rating={r.rating} size="md" />
                                {r.comment && <p style={{ lineHeight: 1.65 }}>{r.comment}</p>}
                            </article>
                        );
                    })}
                </div>
            )}

            <Pager page={page} totalPages={effectiveTotalPages} onChange={setPage} />
        </div>
    );
};

export default ProductReviewsPage;
