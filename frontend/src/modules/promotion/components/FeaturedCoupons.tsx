import { useAuth } from '@/app/providers/AuthProvider';
import { Icon, useToast } from '@/components/ui';
import { userApi } from '@/modules/user/api/userApi';
import type { AvailableCoupon } from '@/modules/user/types';
import { useEffect, useState } from 'react';
import { formatDate, formatVnd } from '../utils/couponFormat';

const FEATURED_COUNT = 3;

function maximumSavings(coupon: AvailableCoupon) {
    return coupon.discountType === 'FIXED'
        ? coupon.discountValue
        : coupon.maxDiscount ?? Number.MAX_VALUE;
}

function AccountCoupons() {
    const [coupons, setCoupons] = useState<AvailableCoupon[]>([]);
    const [expanded, setExpanded] = useState(false);
    const toast = useToast();

    useEffect(() => {
        let cancelled = false;
        userApi.getAvailableCoupons()
            .then((list) => {
                if (!cancelled) {
                    setCoupons([...list].sort((left, right) =>
                        maximumSavings(right) - maximumSavings(left)
                        || (left.minOrderAmount ?? 0) - (right.minOrderAmount ?? 0)));
                }
            })
            .catch(() => {
                if (!cancelled) setCoupons([]);
            });
        return () => { cancelled = true; };
    }, []);

    async function copyCode(code: string) {
        try {
            await navigator.clipboard.writeText(code);
            toast(`Đã sao chép mã ${code}`, { tone: 'success' });
        } catch {
            toast('Không thể sao chép tự động. Bạn có thể chọn và sao chép mã trên thẻ.', { tone: 'error' });
        }
    }

    if (coupons.length === 0) return null;

    return (
        <section className="home-vouchers" aria-labelledby="home-vouchers-title">
            <div className="home-voucher-heading">
                <h2 id="home-vouchers-title">Ưu đãi &amp; voucher</h2>
                {coupons.length > FEATURED_COUNT && (
                    <button
                        type="button"
                        className="text-btn"
                        aria-expanded={expanded}
                        aria-controls="home-voucher-grid"
                        onClick={() => setExpanded(!expanded)}
                    >
                        {expanded ? 'Thu gọn' : 'Xem tất cả'} <Icon name={expanded ? 'chevron-down' : 'arrow-right'} />
                    </button>
                )}
            </div>
            <ul id="home-voucher-grid" className="home-voucher-grid">
                {(expanded ? coupons : coupons.slice(0, FEATURED_COUNT)).map((coupon) => (
                    <li key={coupon.id} className="home-voucher-ticket">
                        <div className="home-voucher-discount">
                            <span>Giảm</span>
                            <strong>{coupon.discountType === 'PERCENT' ? `${coupon.discountValue}%` : formatVnd(coupon.discountValue)}</strong>
                        </div>
                        <div className="home-voucher-details">
                            <h3>{coupon.code}</h3>
                            <p>
                                {coupon.minOrderAmount ? `Đơn từ ${formatVnd(coupon.minOrderAmount)}` : 'Mọi giá trị đơn hàng'}
                                {coupon.discountType === 'PERCENT' && coupon.maxDiscount != null && ` · Tối đa ${formatVnd(coupon.maxDiscount)}`}
                            </p>
                            {coupon.endsAt && <p className="home-voucher-expiry">HSD <time dateTime={coupon.endsAt}>{formatDate(coupon.endsAt)}</time></p>}
                            <button type="button" className="btn sm home-voucher-copy" aria-label={`Sao chép mã ${coupon.code}`} onClick={() => void copyCode(coupon.code)}>
                                Sao chép mã
                            </button>
                        </div>
                    </li>
                ))}
            </ul>
        </section>
    );
}

export default function FeaturedCoupons() {
    const { user } = useAuth();
    return user ? <AccountCoupons key={user.id} /> : null;
}
