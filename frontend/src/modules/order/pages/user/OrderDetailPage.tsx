import {
  apiErrorMessage,
  Badge,
  EmptyState,
  formatDateTime,
  formatMoney,
  Icon,
  Modal,
  ORDER_STATUS,
  OrderStatusBadge,
  ProductImage,
  Spinner,
  useToast,
} from '@/components/ui';
import { useSkuProducts } from '@/modules/cart/hooks/useSkuProducts';
import { paymentApi } from '@/modules/payment/api/paymentApi';
import { OrderRefundSection } from '@/modules/payment/pages/user/OrderRefundSection';
import { PAYMENT_METHOD_LABEL, PaymentResponse } from '@/modules/payment/types';
import { AccountLayout } from '@/modules/user/components/AccountLayout';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { orderApi } from '../../api/orderApi';
import { OrderStatusTree } from '../../components/OrderStatusTree';
import { OrderDetail } from '../../types';
import { latestHistoryFor } from '../../utils/statusHistory';

const DIRECT_CANCEL_STATUSES: OrderDetail['status'][] = ['PENDING_PAYMENT', 'WAITING_CONFIRMATION'];
const REFUND_FORM_STATUSES: OrderDetail['status'][] = ['CONFIRMED', 'PACKING'];
const REFUND_HISTORY_STATUSES: OrderDetail['status'][] = ['SHIPPING', 'DELIVERY_FAILED', 'DELIVERED', 'CANCELLED', 'RETURNED'];

const PAYMENT_STATUS_LABEL: Record<string, { label: string; tone: 'green' | 'orange' | 'red' | 'neutral' }> = {
  PAID: { label: 'Đã thanh toán', tone: 'green' },
  PENDING: { label: 'Chờ thanh toán', tone: 'orange' },
  FAILED: { label: 'Thanh toán thất bại', tone: 'red' },
  CANCELLED: { label: 'Đã hủy thanh toán', tone: 'red' },
  EXPIRED: { label: 'Hết hạn thanh toán', tone: 'red' },
  REFUNDED: { label: 'Đã hoàn tiền', tone: 'neutral' },
};

export const OrderDetailPage = () => {
  const { orderId } = useParams();
  const toast = useToast();
  const [order, setOrder] = useState<OrderDetail | null>(null);
  const [payment, setPayment] = useState<PaymentResponse | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [paying, setPaying] = useState(false);
  const payLockRef = useRef(false);
  const [cancelModalOpen, setCancelModalOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState('');
  const [cancelling, setCancelling] = useState(false);

  const products = useSkuProducts(order?.items.map((i) => i.sku) ?? []);

  const loadOrder = useCallback(async (id: string) => {
    try {
      const detail = await orderApi.getMineById(id);
      setOrder(detail);
      setError(null);
      try {
        const pay = await paymentApi.getByOrder(detail.id);
        setPayment(pay);
      } catch {
        setPayment(null);
      }
    } catch {
      setError('Không tìm thấy đơn hàng hoặc bạn không có quyền xem đơn này.');
    }
  }, []);

  useEffect(() => {
    if (!orderId) return;
    void loadOrder(orderId);
  }, [orderId, loadOrder]);

  const handlePayVnpay = async () => {
    if (!order || payLockRef.current) return;
    payLockRef.current = true;
    let redirected = false;
    try {
      setPaying(true);
      let currentPayment = payment;
      if (!currentPayment) {
        currentPayment = await paymentApi.startPayment({ orderId: order.id, method: 'VNPAY' });
        setPayment(currentPayment);
      }
      const session = await paymentApi.createVnpaySession(currentPayment.id);
      redirected = true;
      window.location.assign(session.paymentUrl);
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể khởi tạo phiên thanh toán VNPay.'), { tone: 'error' });
    } finally {
      if (!redirected) {
        payLockRef.current = false;
        setPaying(false);
      }
    }
  };

  const handleCancelOrder = async () => {
    if (!order) return;
    try {
      setCancelling(true);
      const updated = await orderApi.cancelOrder(order.id, cancelReason.trim() || undefined);
      setOrder(updated);
      setCancelModalOpen(false);
      setCancelReason('');
      const refreshedPayment = await paymentApi.getByOrder(updated.id).catch(() => null);
      if (refreshedPayment) setPayment(refreshedPayment);
      toast(`Đã hủy đơn hàng #${order.orderCode}.`);
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể hủy đơn hàng ở trạng thái hiện tại.'), { tone: 'error' });
    } finally {
      setCancelling(false);
    }
  };

  if (error) {
    return (
      <AccountLayout title="Chi tiết đơn hàng">
        <EmptyState icon="search" title="Không tìm thấy đơn hàng" copy={error} action={{ label: 'Quay lại đơn hàng', to: '/orders' }} />
      </AccountLayout>
    );
  }
  if (!order) return <AccountLayout title="Chi tiết đơn hàng"><Spinner /></AccountLayout>;

  const canCancel = !order.refundHold && DIRECT_CANCEL_STATUSES.includes(order.status);
  const inRefundRequestWindow = REFUND_FORM_STATUSES.includes(order.status);
  const canShowRefundSection = inRefundRequestWindow || REFUND_HISTORY_STATUSES.includes(order.status);
  // Tiền đã thực sự vào tay cửa hàng: online đã PAID, hoặc COD đã thu (có collectedAt).
  // Chỉ khi đó mới hiển thị "Yêu cầu hoàn tiền"; nếu chưa thu thì thao tác tại chỗ là "Hủy đơn".
  const paymentCaptured = payment?.status === 'PAID' || (payment?.method === 'COD' && !!payment?.collectedAt);
  const canPayVnpay = order.status === 'PENDING_PAYMENT';
  const canReview = order.status === 'DELIVERED';
  const paymentBadge = payment ? PAYMENT_STATUS_LABEL[payment.status] : null;
  const currentHistory = latestHistoryFor(order.statusHistories, order.status);
  const currentStatusNote = currentHistory?.note?.trim();
  const previousNotes = order.statusHistories.filter((entry) => entry.id !== currentHistory?.id && entry.note?.trim());

  return (
    <AccountLayout
      title={`Đơn #${order.orderCode}`}
      sub={`Đặt lúc ${formatDateTime(order.createdAt)}`}
      actions={(
        <div className="row wrap" style={{ gap: 8 }}>
          {canPayVnpay && (
            <button type="button" className="btn primary sm" disabled={paying} onClick={() => void handlePayVnpay()}>
              {paying ? 'Đang mở VNPay...' : 'Thanh toán VNPay'}
            </button>
          )}
          {canCancel && (
            <button type="button" className="btn danger sm" disabled={cancelling} onClick={() => setCancelModalOpen(true)}>
              Hủy đơn hàng
            </button>
          )}
          <Link to="/orders" className="btn sm"><Icon name="arrow-left" /> Tất cả đơn hàng</Link>
        </div>
      )}
    >
      <div className="stack">
        {order.refundHold && (
          <div className="notice" role="status">
            <Icon name="clock" />
            <div>
              <strong>Đơn hàng đang chờ duyệt yêu cầu hoàn tiền</strong>
              <p className="small muted">Yêu cầu của bạn đang được quản trị viên xem xét.</p>
            </div>
          </div>
        )}
        {canPayVnpay && (
          <div className="notice" role="status">
            <Icon name="clock" />
            <div>
              <strong>Đơn hàng đang chờ thanh toán online qua VNPay.</strong>
              <p className="small muted">Vui lòng hoàn tất thanh toán trong vòng 15 phút kể từ lúc đặt hàng để tránh đơn tự động hủy.</p>
            </div>
          </div>
        )}
        {!canPayVnpay && payment?.method === 'VNPAY' && payment?.status === 'PAID' && order.status === 'CONFIRMED' && (
          <div className="notice" role="status">
            <Icon name="check" />
            <div>
              <strong>Đã thanh toán qua VNPay</strong>
              <p className="small muted">Đơn hàng đã được xác nhận thanh toán thành công và đang chờ cửa hàng chuẩn bị giao.</p>
            </div>
          </div>
        )}

        <section className="panel">
          <div className="row between wrap">
            <h3>Hành trình đơn hàng</h3>
            <OrderStatusBadge status={order.status} />
          </div>
          <OrderStatusTree order={order} paymentMethod={payment?.method} />
          <div style={{ marginTop: 14, paddingTop: 12, borderTop: '1px solid var(--line)' }}>
            <p className="small muted" style={{ marginBottom: 6 }}>Cập nhật gần nhất</p>
            <p className="small">
              <strong>{ORDER_STATUS[order.status]?.label ?? order.status}</strong>
              <span className="muted"> · {formatDateTime(currentHistory?.changedAt ?? order.updatedAt)}</span>
              {currentStatusNote && <> — {currentStatusNote}</>}
            </p>
            {previousNotes.length > 0 && (
              <details className="small" style={{ marginTop: 8 }}>
                <summary className="muted" style={{ cursor: 'pointer' }}>Ghi chú trước đó</summary>
                {previousNotes.map((entry) => (
                  <p key={entry.id} style={{ marginTop: 4 }}>
                    <strong>{ORDER_STATUS[entry.toStatus]?.label ?? entry.toStatus}</strong>
                    <span className="muted"> · {formatDateTime(entry.changedAt)} — </span>
                    {entry.note}
                  </p>
                ))}
              </details>
            )}
          </div>
        </section>

        <div className="grid2">
          <section className="panel">
            <h3 className="panel-title">Sản phẩm</h3>
            {order.items.map((item) => {
              const info = products[item.sku];
              return (
                <div className="order-line" key={item.id}>
                  <ProductImage src={info?.thumbnailImage} alt={item.productName} hint={item.productName} />
                  <div style={{ minWidth: 0 }}>
                    <Link to={`/products/${item.productId}`}><strong>{item.productName}</strong></Link>
                    <p className="small muted">{item.variantName} · SL {item.quantity}</p>
                    {canReview && (
                      <Link
                        to={`/me/order-items/${item.id}/review`}
                        state={{
                          orderItemId: item.id,
                          orderId: order.id,
                          orderCode: order.orderCode,
                          productId: item.productId,
                          variantId: item.variantId,
                          productName: item.productName,
                          variantName: item.variantName,
                          deliveredAt: order.updatedAt,
                        }}
                        className="text-btn small"
                        style={{ marginTop: 6 }}
                      >
                        <Icon name="star" /> Viết đánh giá
                      </Link>
                    )}
                  </div>
                  <strong className="push">{formatMoney(item.lineTotal)}</strong>
                </div>
              );
            })}
          </section>
          <section className="panel">
            <h3 className="panel-title">Giao hàng & thanh toán</h3>
            <p><strong>{order.recipientName}</strong> · {order.recipientPhone}</p>
            <p className="small muted" style={{ marginTop: 4 }}>{order.shippingAddress}</p>
            {order.note && (
              <p className="small" style={{ marginTop: 8 }}>
                <span className="muted">Ghi chú giao hàng: </span>{order.note}
              </p>
            )}
            {payment && (
              <div className="row between wrap" style={{ marginTop: 12 }}>
                <span className="small muted">Thanh toán ({PAYMENT_METHOD_LABEL[payment.method]})</span>
                {paymentBadge && <Badge tone={paymentBadge.tone}>{paymentBadge.label}</Badge>}
              </div>
            )}
            <hr className="divider" />
            <div className="summary-line"><span className="muted">Tạm tính</span><strong>{formatMoney(order.subtotal)}</strong></div>
            <div className="summary-line"><span className="muted">Giảm giá{order.couponCodeSnapshot ? ` (${order.couponCodeSnapshot})` : ''}</span><strong style={{ color: 'var(--green)' }}>−{formatMoney(order.discountAmount)}</strong></div>
            <div className="summary-line"><span className="muted">Vận chuyển</span><strong>{order.shippingFee ? formatMoney(order.shippingFee) : 'Miễn phí'}</strong></div>
            <div className="summary-line total"><span>Tổng cộng</span><strong>{formatMoney(order.totalAmount)}</strong></div>
          </section>
        </div>
        {canShowRefundSection && (
          <OrderRefundSection
            key={order.id}
            orderId={order.id}
            allowNewRequest={inRefundRequestWindow && !order.refundHold}
            paymentCaptured={paymentCaptured}
            onSubmitted={() => setOrder(current => current?.id === order.id ? { ...current, refundHold: true } : current)}
          />
        )}
      </div>

      <Modal
        open={cancelModalOpen}
        title={`Hủy đơn hàng #${order.orderCode}?`}
        onClose={() => setCancelModalOpen(false)}
        actions={(
          <>
            <button type="button" className="btn" onClick={() => setCancelModalOpen(false)}>Đóng</button>
            <button type="button" className="btn danger" disabled={cancelling} onClick={() => void handleCancelOrder()}>
              {cancelling ? 'Đang hủy...' : 'Xác nhận hủy đơn'}
            </button>
          </>
        )}
      >
        <p className="muted" style={{ marginBottom: 14 }}>
          Tồn kho và mã giảm giá (nếu có) sẽ được hoàn lại sau khi hủy đơn thành công.
        </p>
        <label className="field">
          <span>Lý do hủy (tùy chọn)</span>
          <textarea
            rows={3}
            maxLength={300}
            value={cancelReason}
            onChange={(e) => setCancelReason(e.target.value)}
            placeholder="Ví dụ: Đổi cấu hình máy khác, đổi địa chỉ giao hàng..."
            style={{ minHeight: 72 }}
          />
        </label>
      </Modal>
    </AccountLayout>
  );
};
