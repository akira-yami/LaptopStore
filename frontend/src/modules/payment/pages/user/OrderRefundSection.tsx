import { apiErrorMessage, Modal, Spinner, useToast } from '@/components/ui';
import { useEffect, useState } from 'react';
import { refundApi } from '../../api/refundApi';
import { RefundRequestDetails } from '../../components/RefundRequestDetails';
import type { RefundRequest } from '../../types';

export const OrderRefundSection = ({
  orderId,
  allowNewRequest,
  paymentCaptured,
  onSubmitted,
}: {
  orderId: number;
  allowNewRequest: boolean;
  // Tiền đã thực sự vào tay cửa hàng (online PAID hoặc COD đã thu). Quyết định
  // hiển thị "Yêu cầu hoàn tiền" (có tiền để hoàn) hay "Hủy đơn" (chưa thu tiền).
  paymentCaptured: boolean;
  onSubmitted: () => void;
}) => {
  const toast = useToast();
  const [request, setRequest] = useState<RefundRequest | null>(null);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(false);
  const [reload, setReload] = useState(0);
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setLoadError(false);
    refundApi.getLatest(orderId).then((result) => {
      if (active) setRequest(result);
    }).catch(() => {
      if (active) setLoadError(true);
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [orderId, reload]);

  const submit = async () => {
    if (!allowNewRequest || !reason.trim() || submitting) return;
    try {
      setSubmitting(true);
      setRequest(await refundApi.submit(orderId, reason.trim()));
      onSubmitted();
      setOpen(false);
      setReason('');
      toast('Đã gửi yêu cầu hoàn tiền.');
    } catch (err) {
      toast(apiErrorMessage(err, 'Không thể gửi yêu cầu hoàn tiền.'), { tone: 'error' });
    } finally {
      setSubmitting(false);
    }
  };

  if (!allowNewRequest && !loading && !loadError && !request) {
    return null;
  }

  // Chưa thu tiền: hành động tại chỗ là hủy đơn (không có tiền để hoàn).
  const sectionTitle = paymentCaptured ? 'Hoàn tiền' : 'Hủy đơn';
  const primaryActionLabel = paymentCaptured ? 'Yêu cầu hoàn tiền' : 'Hủy đơn';
  const submitLabel = paymentCaptured ? 'Gửi yêu cầu hoàn tiền' : 'Xác nhận hủy đơn';
  const reasonLabel = paymentCaptured ? 'Lý do hoàn tiền' : 'Lý do hủy đơn';
  const modalHint = paymentCaptured
    ? 'Khoản hoàn sẽ được cộng vào ví StoreCredit sau khi yêu cầu được duyệt nếu đơn đã thanh toán.'
    : 'Đơn chưa thu tiền nên không phát sinh hoàn tiền. Yêu cầu sẽ được cửa hàng xác nhận để hủy đơn.';

  return (
    <section className="panel">
      <div className="row between wrap">
        <h3>{sectionTitle}</h3>
        {!loading && !loadError && allowNewRequest && (!request || request.status === 'REJECTED') && (
          <button type="button" className="btn sm" onClick={() => setOpen(true)}>
            {request ? 'Gửi yêu cầu mới' : primaryActionLabel}
          </button>
        )}
      </div>
      {loading && <Spinner />}
      {loadError && (
        <div className="row wrap">
          <p>Không thể tải yêu cầu hoàn tiền.</p>
          <button type="button" className="text-btn" onClick={() => setReload((current) => current + 1)}>Thử lại</button>
        </div>
      )}
      {!loading && !loadError && request && <RefundRequestDetails request={request} scope="me" />}

      <Modal
        open={open && allowNewRequest}
        title={primaryActionLabel}
        onClose={() => { if (!submitting) setOpen(false); }}
        actions={(
          <>
            <button type="button" className="btn" disabled={submitting} onClick={() => setOpen(false)}>Đóng</button>
            <button type="button" className="btn primary" disabled={submitting || !reason.trim()}
              onClick={() => void submit()}>
              {submitting ? 'Đang gửi…' : submitLabel}
            </button>
          </>
        )}
      >
        <div className="stack">
          <p>{modalHint}</p>
          <label className="field">
            <span>{reasonLabel}</span>
            <textarea required maxLength={1000} rows={4} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
        </div>
      </Modal>
    </section>
  );
};
