import { apiErrorMessage, Badge, formatDateTime, formatMoney, Icon, Modal, ORDER_STATUS, OrderStatusBadge, PageHeading, Pager, Spinner, useToast } from '@/components/ui';
import { paymentApi } from '@/modules/payment/api/paymentApi';
import { refundApi } from '@/modules/payment/api/refundApi';
import { AdminRefundReviewModal } from '@/modules/payment/components/AdminRefundReviewModal';
import { PAYMENT_METHOD_LABEL, PaymentResponse, RefundRequest } from '@/modules/payment/types';
import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { orderApi } from '../../api/orderApi';
import { OrderStatusTree } from '../../components/OrderStatusTree';
import { OrderDetail, OrderStatus, OrderSummary } from '../../types';

const formatPaymentBadge = (payment?: PaymentResponse): { label: string; tone: 'green' | 'orange' | 'red' | 'neutral' } | null => {
  if (!payment) return null;
  const methodLabel = PAYMENT_METHOD_LABEL[payment.method];
  if (payment.status === 'PAID') return { label: `${methodLabel} · Đã thanh toán`, tone: 'green' };
  if (payment.status === 'REFUNDED') return { label: `${methodLabel} · Đã hoàn tiền`, tone: 'neutral' };
  if (payment.status === 'PENDING') {
    return {
      label: payment.method === 'COD' ? 'COD · Chờ thu' : 'VNPay · Chờ TT',
      tone: 'orange',
    };
  }
  if (payment.status === 'CANCELLED') return { label: `${methodLabel} · Đã hủy`, tone: 'red' };
  return { label: `${methodLabel} · Thất bại`, tone: 'red' };
};

// Các bước xử lý thông thường. Đơn có refundHold tạm khóa chuyển trạng thái chờ duyệt hoàn tiền.
const NEXT: Record<string, OrderStatus[]> = {
  CREATED: ['WAITING_CONFIRMATION', 'PENDING_PAYMENT'],
  PENDING_PAYMENT: ['CANCELLED'],
  WAITING_CONFIRMATION: ['CONFIRMED', 'CANCELLED'],
  CONFIRMED: ['PACKING', 'CANCELLED'],
  PACKING: ['SHIPPING'],
  SHIPPING: ['DELIVERED', 'DELIVERY_FAILED'],
  DELIVERY_FAILED: ['SHIPPING', 'CANCELLED'],
};

const FILTERS = [
  { value: '', label: 'Tất cả' },
  { value: 'WAITING_CONFIRMATION', label: 'Chờ xác nhận' },
  { value: 'PENDING_PAYMENT', label: 'Chờ thanh toán' },
  { value: 'CONFIRMED', label: 'Đã xác nhận' },
  { value: 'PACKING', label: 'Đang chuẩn bị' },
  { value: 'SHIPPING', label: 'Đang giao' },
  { value: 'DELIVERED', label: 'Đã giao' },
  { value: 'RETURNED', label: 'Đã trả hàng' },
  { value: 'CANCELLED', label: 'Đã hủy' },
];
const PAGE_SIZE = 20;

export const StaffOrderListPage = ({ canReviewReturns = false }: { canReviewReturns?: boolean }) => {
  const toast = useToast();
  const navigate = useNavigate();
  const { orderId: routeOrderId } = useParams<{ orderId?: string }>();
  const [searchParams, setSearchParams] = useSearchParams();
  const [orders, setOrders] = useState<OrderSummary[]>([]);
  const [paymentsByOrderId, setPaymentsByOrderId] = useState<Record<number, PaymentResponse>>({});
  const [returnsByOrderId, setReturnsByOrderId] = useState<Record<number, RefundRequest>>({});
  const [returnLoadError, setReturnLoadError] = useState(false);
  const [returnTarget, setReturnTarget] = useState<RefundRequest | null>(null);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [filter, setFilter] = useState<OrderStatus | ''>('');
  const [keyword, setKeyword] = useState('');
  const [debouncedKeyword, setDebouncedKeyword] = useState('');
  const [detail, setDetail] = useState<OrderDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailOrderId, setDetailOrderId] = useState<number | null>(null);
  const [pending, setPending] = useState<{ order: OrderSummary; to: OrderStatus } | null>(null);
  const [codTarget, setCodTarget] = useState<OrderSummary | null>(null);
  const [recordingCod, setRecordingCod] = useState(false);
  const [note, setNote] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedKeyword(keyword.trim());
    }, 250);
    return () => window.clearTimeout(timer);
  }, [keyword]);

  const load = useCallback(async (p: number, statusFilter: OrderStatus | '', searchKeyword: string) => {
    try {
      setLoading(true);
      setError(null);
      setReturnLoadError(false);
      const res = await orderApi.getAllForStaff({
        page: p,
        size: PAGE_SIZE,
        status: statusFilter || undefined,
        keyword: searchKeyword || undefined,
      });
      setOrders(res.content);
      setTotalPages(res.totalPages);
      const ids = res.content.map((o) => o.id);
      const [payments, refunds] = await Promise.all([
        paymentApi.getByOrderIdsForStaff(ids).catch(() => [] as PaymentResponse[]),
        canReviewReturns && ids.length > 0
          ? refundApi.list(0, 'PENDING', ids).then((result) => result.content).catch(() => {
            setReturnLoadError(true);
            return [];
          })
          : Promise.resolve([]),
      ]);
      setPaymentsByOrderId(Object.fromEntries(payments.map((pay) => [pay.orderId, pay])));
      setReturnsByOrderId(Object.fromEntries(
        refunds.filter((refund) => refund.status === 'PENDING').map((refund) => [refund.orderId, refund]),
      ));
    } catch {
      setError('Không thể tải danh sách đơn hàng.');
    } finally {
      setLoading(false);
    }
  }, [canReviewReturns]);

  useEffect(() => {
    void load(page, filter, debouncedKeyword);
  }, [load, page, filter, debouncedKeyword]);

  const selectFilter = (next: OrderStatus | '') => {
    setFilter(next);
    setPage(0);
  };

  const handleKeywordChange = (value: string) => {
    setKeyword(value);
    setPage(0);
  };

  const openDetail = useCallback(async (orderId: number) => {
    setDetailOrderId(orderId);
    setDetail(null);
    setDetailLoading(true);
    try {
      setDetail(await orderApi.getStaffOrderById(orderId));
    } catch (err) {
      setDetailOrderId(null);
      toast(apiErrorMessage(err, 'Không tải được chi tiết đơn.'), { tone: 'error' });
    } finally {
      setDetailLoading(false);
    }
  }, [toast]);

  const closeDetail = useCallback(() => {
    setDetail(null);
    setDetailOrderId(null);
    if (routeOrderId) {
      navigate('..', { relative: 'path', replace: true });
    } else if (searchParams.has('orderId')) {
      const next = new URLSearchParams(searchParams);
      next.delete('orderId');
      setSearchParams(next, { replace: true });
    }
  }, [navigate, routeOrderId, searchParams, setSearchParams]);

  useEffect(() => {
    const rawId = routeOrderId ?? searchParams.get('orderId');
    if (!rawId) return;
    const parsed = Number(rawId);
    if (Number.isSafeInteger(parsed) && parsed > 0) {
      void openDetail(parsed);
    }
  }, [routeOrderId, searchParams, openDetail]);

  const confirmTransition = async () => {
    if (!pending) return;
    try {
      setSaving(true);
      await orderApi.updateStatus(pending.order.id, pending.to, note.trim() || undefined);
      toast(`Đơn #${pending.order.orderCode}: ${ORDER_STATUS[pending.to]?.label ?? pending.to}.`);
      setPending(null);
      setNote('');
      await load(page, filter, debouncedKeyword);
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể cập nhật trạng thái đơn.'), { tone: 'error' });
    } finally {
      setSaving(false);
    }
  };

  const confirmCodPayment = async () => {
    if (!codTarget) return;
    try {
      setRecordingCod(true);
      await paymentApi.recordCodPayment({ orderId: codTarget.id });
      toast(`Đã xác nhận thu tiền COD cho đơn #${codTarget.orderCode}.`);
      setCodTarget(null);
      await load(page, filter, debouncedKeyword);
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể xác nhận thu tiền COD (có thể đã thu hoặc đơn không phải COD).'), { tone: 'error' });
    } finally {
      setRecordingCod(false);
    }
  };

  return (
    <>
      <PageHeading
        eyebrow="Vận hành / Đơn hàng"
        title="Đơn hàng cần xử lý"
        sub="Xác nhận, đóng gói và giao hàng theo đúng quy trình."
        actions={<button type="button" className="btn sm" onClick={() => void load(page, filter, debouncedKeyword)}><Icon name="refresh" /> Làm mới</button>}
      />

      <div className="ops-toolbar">
        <label className="search">
          <Icon name="search" />
          <input value={keyword} onChange={(e) => handleKeywordChange(e.target.value)} placeholder="Tìm mã đơn hoặc tên khách..." aria-label="Tìm đơn hàng" />
        </label>
        <div className="chips" style={{ margin: 0 }}>
          {FILTERS.map((f) => (
            <button key={f.value} type="button" className={`chip ${filter === f.value ? 'active' : ''}`} onClick={() => selectFilter(f.value as OrderStatus | '')}>{f.label}</button>
          ))}
        </div>
      </div>
      {returnLoadError && <p role="alert" className="notice red">Không thể tải yêu cầu hoàn tiền. Bấm Làm mới để thử lại.</p>}

      {loading ? <Spinner /> : (
        <div className="table-wrap">
          <table className="data-table">
            <thead><tr><th>Mã đơn / Thời gian</th><th>Khách hàng</th><th>Số lượng</th><th>Giá trị</th><th>Thanh toán</th><th>Trạng thái</th><th style={{ textAlign: 'right' }}>Thao tác</th></tr></thead>
            <tbody>
              {error ? (
                <tr><td colSpan={7} className="table-empty">{error}</td></tr>
              ) : orders.length === 0 ? (
                <tr><td colSpan={7} className="table-empty">Không có đơn hàng phù hợp. Thử đổi bộ lọc.</td></tr>
              ) : orders.map((o) => {
                const payment = paymentsByOrderId[o.id];
                const returnRequest = canReviewReturns ? returnsByOrderId[o.id] : undefined;
                const paymentBadge = formatPaymentBadge(payment);
                const transitions: OrderStatus[] = o.refundHold ? [] : NEXT[o.status] ?? [];
                const canRecordCod = o.status === 'DELIVERED'
                  && payment?.method === 'COD'
                  && payment.status === 'PENDING';
                return (
                <tr key={o.id}>
                  <td>
                    <button
                      type="button"
                      className="text-btn primary-cell"
                      onClick={() => void openDetail(o.id)}
                      style={{ padding: 0, textAlign: 'left' }}
                    >
                      #{o.orderCode}
                    </button>
                    <div className="subcell">{formatDateTime(o.createdAt)}</div>
                  </td>
                  <td>{o.recipientName}</td>
                  <td>{o.totalItems}</td>
                  <td className="primary-cell">{formatMoney(o.totalAmount)}</td>
                  <td>{paymentBadge ? <Badge tone={paymentBadge.tone}>{paymentBadge.label}</Badge> : <span className="muted small">—</span>}</td>
                  <td>
                    <OrderStatusBadge status={o.status} />
                    {o.refundHold && <div className="subcell">Chờ duyệt hoàn tiền</div>}
                  </td>
                  <td>
                    <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
                      <button type="button" className="btn sm" onClick={() => void openDetail(o.id)}>Xem</button>
                      {returnRequest && (
                        <button type="button" className="btn sm soft" onClick={() => setReturnTarget(returnRequest)}>
                          {o.status === 'DELIVERED' ? 'Trả hàng' : 'Duyệt hoàn tiền'}
                        </button>
                      )}
                      {canRecordCod && (
                        <button
                          type="button"
                          className="btn sm primary"
                          onClick={() => setCodTarget(o)}
                        >
                          Thu tiền COD
                        </button>
                      )}
                      {transitions.map((to) => (
                        <button
                          key={to}
                          type="button"
                          className={`btn sm ${to === 'CANCELLED' || to === 'DELIVERY_FAILED' ? 'danger' : 'soft'}`}
                          onClick={() => { setNote(''); setPending({ order: o, to }); }}
                        >
                          {ORDER_STATUS[to]?.label ?? to}
                        </button>
                      ))}
                    </div>
                  </td>
                </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      <Pager page={page} totalPages={totalPages} onChange={setPage} />
      {canReviewReturns && returnTarget && (
        <AdminRefundReviewModal key={returnTarget.id} request={returnTarget}
          onClose={() => setReturnTarget(null)}
          onReviewed={() => {
            setReturnTarget(null);
            void load(page, filter, debouncedKeyword);
          }} />
      )}

      <Modal
        open={!!pending}
        title={pending ? `Chuyển đơn #${pending.order.orderCode} sang “${ORDER_STATUS[pending.to]?.label ?? pending.to}”?` : ''}
        onClose={() => setPending(null)}
        actions={<>
          <button type="button" className="btn" onClick={() => setPending(null)}>Hủy</button>
          <button type="button" className="btn primary" disabled={saving} onClick={() => void confirmTransition()}>
            {saving ? 'Đang lưu...' : 'Xác nhận'}
          </button>
        </>}
      >
        <p className="muted" style={{ marginBottom: 14 }}>Thao tác được ghi vào lịch sử đơn hàng.</p>
        <label className="field"><span>Ghi chú (tùy chọn)</span>
          <textarea maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} style={{ minHeight: 70 }} />
        </label>
      </Modal>

      <Modal
        open={!!codTarget}
        title={codTarget ? `Xác nhận đã thu tiền COD đơn #${codTarget.orderCode}?` : ''}
        onClose={() => setCodTarget(null)}
        actions={(
          <>
            <button type="button" className="btn" onClick={() => setCodTarget(null)}>Hủy</button>
            <button type="button" className="btn primary" disabled={recordingCod} onClick={() => void confirmCodPayment()}>
              {recordingCod ? 'Đang lưu...' : 'Xác nhận đã thu tiền'}
            </button>
          </>
        )}
      >
        {codTarget && (
          <p className="muted">
            Xác nhận shipper đã thu đủ <strong>{formatMoney(codTarget.totalAmount)}</strong> từ khách hàng <strong>{codTarget.recipientName}</strong>.
          </p>
        )}
      </Modal>

      <Modal
        open={detailOrderId !== null || !!detail}
        title={detail ? `Đơn #${detail.orderCode}` : `Chi tiết đơn hàng #${detailOrderId ?? ''}`}
        onClose={closeDetail}
        wide
      >
        {detailLoading ? (
          <Spinner label="Đang tải chi tiết đơn hàng" />
        ) : detail ? (
          <div className="stack">
            <div className="row between wrap" style={{ gap: 12 }}>
              <div>
                <div className="row wrap" style={{ gap: 8, alignItems: 'center' }}>
                  <strong>{detail.recipientName}</strong>
                  <span>· {detail.recipientPhone}</span>
                  <span className="small muted">· ID khách #{detail.userId}</span>
                </div>
                <p className="small muted" style={{ marginTop: 4 }}>{detail.shippingAddress}</p>
                <p className="small muted" style={{ marginTop: 4 }}>
                  Đặt lúc {formatDateTime(detail.createdAt)}
                  {(paymentsByOrderId[detail.id]?.method ?? detail.paymentMethod) && (
                    <> · Thanh toán: <strong>{PAYMENT_METHOD_LABEL[(paymentsByOrderId[detail.id]?.method ?? detail.paymentMethod)!]}</strong></>
                  )}
                </p>
                {detail.note && (
                  <p className="small" style={{ marginTop: 4 }}>
                    <span className="muted">Ghi chú giao hàng: </span>{detail.note}
                  </p>
                )}
                {detail.cancellationRequestReason && (
                  <p className="small" style={{ marginTop: 4, color: 'var(--red)' }}>
                    Lý do hủy/hoàn: {detail.cancellationRequestReason}
                  </p>
                )}
              </div>
              <div className="stack" style={{ alignItems: 'flex-end', gap: 6 }}>
                <OrderStatusBadge status={detail.status} />
                {(() => {
                  const badge = formatPaymentBadge(paymentsByOrderId[detail.id]);
                  return badge ? <Badge tone={badge.tone}>{badge.label}</Badge> : null;
                })()}
              </div>
            </div>
            {detail.refundHold && (
              <p className="small muted">Đơn hàng đang chờ duyệt yêu cầu hoàn tiền.</p>
            )}
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Sản phẩm</th>
                    <th>SKU</th>
                    <th>Đơn giá</th>
                    <th>SL</th>
                    <th style={{ textAlign: 'right' }}>Thành tiền</th>
                  </tr>
                </thead>
                <tbody>
                  {(detail.items ?? []).map((i) => (
                    <tr key={i.id}>
                      <td>
                        <div className="primary-cell">{i.productName}</div>
                        <div className="subcell">{i.variantName}</div>
                      </td>
                      <td>{i.sku}</td>
                      <td>{formatMoney(i.unitPrice)}</td>
                      <td>{i.quantity}</td>
                      <td style={{ textAlign: 'right' }}>{formatMoney(i.lineTotal)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="stack" style={{ gap: 6 }}>
              <div className="summary-line">
                <span className="muted">Tạm tính</span>
                <span>{formatMoney(detail.subtotal)}</span>
              </div>
              {detail.discountAmount > 0 && (
                <div className="summary-line">
                  <span className="muted">
                    Giảm giá{detail.couponCodeSnapshot ? ` (${detail.couponCodeSnapshot})` : ''}
                  </span>
                  <span style={{ color: 'var(--green)' }}>-{formatMoney(detail.discountAmount)}</span>
                </div>
              )}
              <div className="summary-line">
                <span className="muted">Phí vận chuyển</span>
                <span>{detail.shippingFee > 0 ? formatMoney(detail.shippingFee) : 'Miễn phí'}</span>
              </div>
              <div className="summary-line total">
                <span>Tổng cộng</span>
                <strong>{formatMoney(detail.totalAmount)}</strong>
              </div>
            </div>
            <div>
              <h3 style={{ marginBottom: 4 }}>Cây trạng thái đơn hàng</h3>
              <OrderStatusTree
                order={detail}
                paymentMethod={paymentsByOrderId[detail.id]?.method ?? detail.paymentMethod}
              />
            </div>
            <div>
              <h3 style={{ marginBottom: 8 }}>Lịch sử trạng thái</h3>
              {(detail.statusHistories ?? []).length === 0 ? (
                <p className="small muted">Chưa có lịch sử trạng thái.</p>
              ) : (
                (detail.statusHistories ?? []).map((h) => {
                  const actorLabel = h.changedByName?.trim()
                    || (h.changedBy ? `Người dùng #${h.changedBy}` : 'Hệ thống');
                  return (
                    <p key={h.id} className="small" style={{ marginBottom: 6 }}>
                      {h.fromStatus && (
                        <>
                          <span className="muted">{ORDER_STATUS[h.fromStatus]?.label ?? h.fromStatus}</span>
                          <span className="muted"> → </span>
                        </>
                      )}
                      <strong>{ORDER_STATUS[h.toStatus]?.label ?? h.toStatus}</strong>
                      <span className="muted"> · {formatDateTime(h.changedAt)}</span>
                      <span className="muted"> · Thực hiện: </span>
                      <strong>{actorLabel}</strong>
                      {h.note && <span> — {h.note}</span>}
                    </p>
                  );
                })
              )}
            </div>
          </div>
        ) : null}
      </Modal>
    </>
  );
};
