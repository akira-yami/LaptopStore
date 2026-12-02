import React, { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { apiErrorMessage, Badge, EmptyState, Icon, PageHeading, ProductImage, Spinner, useToast } from '@/components/ui';
import { catalogApi } from '@/modules/catalog/api/catalogApi';
import { reviewApi } from '../../api/reviewApi';
import { Review, ReviewableOrderItem } from '../../types';
import { formatReviewDate } from '../../utils/reviewFormat';
import { StarInput } from '../../components/ReviewUI';

const MAX_COMMENT = 2000;

const WriteReviewPage: React.FC = () => {
    const navigate = useNavigate();
    const toast = useToast();
    const location = useLocation();
    const { orderItemId } = useParams<{ orderItemId: string }>();
    const numericOrderItemId = Number(orderItemId);
    const navState = (location.state as Partial<ReviewableOrderItem> | null) ?? null;

    const [existing, setExisting] = useState<Review | null>(null);
    const [loading, setLoading] = useState(true);
    const [submitting, setSubmitting] = useState(false);
    const [rating, setRating] = useState(0);
    const [comment, setComment] = useState('');
    const [error, setError] = useState('');
    const [submitted, setSubmitted] = useState(false);
    const [savedReview, setSavedReview] = useState<Review | null>(null);
    const [productPhoto, setProductPhoto] = useState<{ productId: number; url: string } | null>(null);

    const reviewForItem = [savedReview, existing].find(review => review?.orderItemId === numericOrderItemId);
    const displayProductId = reviewForItem?.productId ?? navState?.productId;

    useEffect(() => {
        if (!displayProductId) return;
        let cancelled = false;

        catalogApi.getProductById(displayProductId)
            .then(product => {
                if (cancelled) return;
                const images = product.images ?? [];
                const photo = images.find(image => image.isPrimary && image.imageUrl.trim())
                    ?? images.find(image => image.imageUrl.trim());
                setProductPhoto(photo ? { productId: displayProductId, url: photo.imageUrl } : null);
            })
            .catch(() => {
                if (!cancelled) setProductPhoto(null);
            });

        return () => { cancelled = true; };
    }, [displayProductId]);

    useEffect(() => {
        if (!numericOrderItemId || Number.isNaN(numericOrderItemId)) {
            setLoading(false);
            return;
        }
        let cancelled = false;
        setLoading(true);

        reviewApi.getMyReviews(0, 200)
            .then(page => {
                if (cancelled) return;
                const found = (page.content ?? []).find(r => r.orderItemId === numericOrderItemId) ?? null;
                if (found) {
                    setExisting(found);
                    setRating(found.rating);
                    setComment(found.comment ?? '');
                }
            })
            .catch(() => {
                // Nếu chưa có review hoặc lỗi tải lịch sử vẫn cho phép gửi đánh giá mới
            })
            .finally(() => {
                if (!cancelled) setLoading(false);
            });

        return () => {
            cancelled = true;
        };
    }, [numericOrderItemId]);

    if (!numericOrderItemId || Number.isNaN(numericOrderItemId)) {
        return (
            <div className="ls-container section">
                <EmptyState
                    icon="search"
                    title="Không tìm thấy sản phẩm cần đánh giá"
                    copy="Bạn chỉ có thể đánh giá sản phẩm thuộc đơn hàng đã giao thành công."
                    action={{ label: 'Quay lại đơn hàng', to: '/orders' }}
                />
            </div>
        );
    }

    const displayProductName = reviewForItem?.productName ?? navState?.productName ?? `Sản phẩm #${numericOrderItemId}`;
    const displayVariantName = reviewForItem?.variantName ?? navState?.variantName ?? `Dòng hàng #${numericOrderItemId}`;
    const displayOrderCode = navState?.orderCode;
    const displayDeliveredAt = navState?.deliveredAt ?? existing?.createdAt;

    const handleSubmit = async (event: React.FormEvent) => {
        event.preventDefault();
        if (!rating) {
            setError('Vui lòng chọn số sao trước khi gửi đánh giá.');
            return;
        }

        try {
            setSubmitting(true);
            setError('');
            const trimmed = comment.trim();
            const res = existing
                ? await reviewApi.updateReview(existing.id, { rating, comment: trimmed || undefined })
                : await reviewApi.createReview({ orderItemId: numericOrderItemId, rating, comment: trimmed || undefined });
            setExisting(res);
            setSavedReview(res);
            setSubmitted(true);
            toast(existing ? 'Đã cập nhật đánh giá của bạn.' : 'Đã gửi đánh giá thành công!');
        } catch (err) {
            setError(apiErrorMessage(err, 'Không thể gửi đánh giá. Đảm bảo đơn hàng của bạn đã được giao thành công.'));
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <div className="ls-container section">
            <div className="breadcrumb">
                <Link to="/products">Cửa hàng</Link><span>/</span>
                <Link to="/orders">Đơn hàng</Link><span>/</span>
                <span>Đánh giá sản phẩm</span>
            </div>

            <PageHeading
                eyebrow="Sau mỗi hành trình"
                title="Chia sẻ trải nghiệm của bạn"
                sub="Một đánh giá chân thật giúp mọi người chọn laptop dễ dàng hơn."
            />

            <div className="content-columns">
                <aside className="panel stack" style={{ alignItems: 'center', textAlign: 'center' }}>
                    <div style={{ width: '100%', display: 'flex', justifyContent: 'center', padding: 12 }}>
                        <ProductImage
                            src={productPhoto && productPhoto.productId === displayProductId ? productPhoto.url : null}
                            alt={displayProductName}
                            loading="eager"
                            className="aspect-[4/3] w-full max-w-sm object-contain"
                        />
                    </div>
                    <Badge tone="green">Đã mua hàng</Badge>
                    <h3>{displayProductName}</h3>
                    <p className="small muted">{displayVariantName}</p>
                    <hr className="divider" style={{ width: '100%' }} />
                    <strong>
                        {displayOrderCode ? `Đơn hàng #${displayOrderCode}` : `Mã dòng hàng #${numericOrderItemId}`}
                    </strong>
                    {displayDeliveredAt && (
                        <small className="muted">Đã giao thành công · {formatReviewDate(displayDeliveredAt)}</small>
                    )}
                </aside>

                {loading ? (
                    <section className="panel"><Spinner label="Đang tải thông tin đánh giá" /></section>
                ) : submitted ? (
                    <section className="panel stack" style={{ alignItems: 'center', textAlign: 'center', padding: '36px 24px' }}>
                        <Badge tone="green"><Icon name="check" /> Đã ghi nhận đánh giá</Badge>
                        <h2>Cảm ơn bạn đã chia sẻ!</h2>
                        <p className="muted">Đánh giá của bạn đã được ghi nhận và hiển thị cho những người mua sau.</p>
                        <div className="row wrap gap12" style={{ justifyContent: 'center', marginTop: 8 }}>
                            <button type="button" className="btn" onClick={() => navigate('/orders')}>Quay lại đơn hàng</button>
                            {displayProductId && (
                                <button type="button" className="btn primary" onClick={() => navigate(`/products/${displayProductId}/reviews`)}>
                                    Xem đánh giá sản phẩm
                                </button>
                            )}
                        </div>
                    </section>
                ) : (
                    <form onSubmit={e => void handleSubmit(e)} noValidate className="panel stack">
                        <h3>Bạn thấy chiếc laptop này thế nào?</h3>

                        <div className="stack" style={{ gap: 8 }}>
                            <strong className="small">Mức độ hài lòng của bạn</strong>
                            <StarInput
                                value={rating}
                                onChange={v => {
                                    setRating(v);
                                    setError('');
                                }}
                            />
                            {error && (
                                <div className="notice red" role="alert">
                                    <Icon name="alert" />
                                    <div>{error}</div>
                                </div>
                            )}
                        </div>

                        <label className="field">
                            <span>Chia sẻ cảm nhận</span>
                            <textarea
                                value={comment}
                                onChange={e => setComment(e.target.value.slice(0, MAX_COMMENT))}
                                rows={5}
                                placeholder="Hiệu năng, màn hình, pin, dịch vụ giao hàng... bạn thấy thế nào?"
                            />
                            <small className="muted">
                                {new Intl.NumberFormat('vi-VN').format(comment.length)} / {new Intl.NumberFormat('vi-VN').format(MAX_COMMENT)} ký tự
                            </small>
                        </label>

                        <div className="notice">
                            <Icon name="shield" />
                            <div>
                                <strong>Đánh giá gắn với sản phẩm bạn đã mua</strong>
                                <p className="small muted">Bạn có thể chỉnh sửa nội dung đánh giá của mình sau khi gửi.</p>
                            </div>
                        </div>

                        <div className="form-actions">
                            <button type="button" className="btn" onClick={() => navigate('/orders')}>
                                Quay lại đơn hàng
                            </button>
                            <button type="submit" className="btn primary" disabled={submitting}>
                                {submitting ? 'Đang gửi...' : existing ? 'Cập nhật đánh giá' : 'Gửi đánh giá'}
                            </button>
                        </div>
                    </form>
                )}
            </div>
        </div>
    );
};

export default WriteReviewPage;
