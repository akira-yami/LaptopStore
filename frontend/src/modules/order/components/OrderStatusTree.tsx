import { formatDateTime, ORDER_STATUS } from '@/components/ui';
import { CheckoutPaymentMethod, OrderDetail, OrderStatus, OrderStatusHistory } from '../types';
import { latestHistoryFor } from '../utils/statusHistory';

interface OrderStatusTreeProps {
  order: OrderDetail;
  paymentMethod?: CheckoutPaymentMethod | null;
}

type StepVisualState = 'done' | 'current' | 'upcoming' | 'skipped' | 'failed';

interface BranchNode {
  key: string;
  kind: 'failed' | 'cancelled' | 'returned' | 'hold';
  anchorLabel: string;
  title: string;
  timestamp?: string | null;
  note?: string | null;
  active: boolean;
}

const VNPAY_STAGES: OrderStatus[] = ['PENDING_PAYMENT', 'CONFIRMED', 'PACKING', 'SHIPPING', 'DELIVERED'];
const STORE_CREDIT_STAGES: OrderStatus[] = ['CONFIRMED', 'PACKING', 'SHIPPING', 'DELIVERED'];
const COD_STAGES: OrderStatus[] = ['WAITING_CONFIRMATION', 'CONFIRMED', 'PACKING', 'SHIPPING', 'DELIVERED'];

const resolveMainStages = (order: OrderDetail, paymentMethod?: CheckoutPaymentMethod | null): OrderStatus[] => {
  const method = paymentMethod ?? order.paymentMethod ?? null;
  const histories = order.statusHistories ?? [];
  const hasHistory = (status: OrderStatus) => histories.some((h) => h.toStatus === status || h.fromStatus === status);

  if (order.status === 'PENDING_PAYMENT' || hasHistory('PENDING_PAYMENT') || (method === 'VNPAY' && !hasHistory('WAITING_CONFIRMATION'))) {
    return VNPAY_STAGES;
  }
  if (method === 'STORE_CREDIT' && !hasHistory('WAITING_CONFIRMATION') && !hasHistory('PENDING_PAYMENT')) {
    return STORE_CREDIT_STAGES;
  }
  return COD_STAGES;
};

const resolveCancelAnchor = (
  order: OrderDetail,
  stages: OrderStatus[],
  cancelHistory?: OrderStatusHistory,
): { anchorStatus: OrderStatus; anchorIndex: number } => {
  const fromStatus = cancelHistory?.fromStatus;
  if (fromStatus) {
    const idx = stages.indexOf(fromStatus);
    if (idx >= 0) return { anchorStatus: fromStatus, anchorIndex: idx };
    if (fromStatus === 'DELIVERY_FAILED') {
      return { anchorStatus: 'DELIVERY_FAILED', anchorIndex: Math.max(0, stages.indexOf('SHIPPING')) };
    }
  }

  for (let i = stages.length - 1; i >= 0; i -= 1) {
    if (order.statusHistories.some((h) => h.toStatus === stages[i])) {
      return { anchorStatus: stages[i], anchorIndex: i };
    }
  }
  if (order.statusHistories.some((h) => h.toStatus === 'DELIVERY_FAILED')) {
    return { anchorStatus: 'DELIVERY_FAILED', anchorIndex: Math.max(0, stages.indexOf('SHIPPING')) };
  }
  return { anchorStatus: stages[0], anchorIndex: 0 };
};

export const OrderStatusTree = ({ order, paymentMethod }: OrderStatusTreeProps) => {
  const histories = order.statusHistories ?? [];
  const mainStages = resolveMainStages(order, paymentMethod);
  const isCancelled = order.status === 'CANCELLED';
  const isReturned = order.status === 'RETURNED';
  const isDeliveryFailed = order.status === 'DELIVERY_FAILED';
  const isCreated = order.status === 'CREATED';

  const cancelHistory = latestHistoryFor(histories, 'CANCELLED');
  const returnHistory = latestHistoryFor(histories, 'RETURNED');
  const paymentHistory = mainStages === VNPAY_STAGES
    ? latestHistoryFor(histories.filter((entry) => entry.fromStatus === 'PENDING_PAYMENT'), 'CONFIRMED')
    : undefined;
  const failedHistories = histories.filter((h) => h.toStatus === 'DELIVERY_FAILED');
  const latestFailed = failedHistories.length > 0 ? latestHistoryFor(histories, 'DELIVERY_FAILED') : undefined;

  const cancelAnchor = isCancelled ? resolveCancelAnchor(order, mainStages, cancelHistory) : null;

  let activeIndex = mainStages.indexOf(order.status);
  if (isCreated) activeIndex = -1;
  else if (isDeliveryFailed) activeIndex = mainStages.indexOf('SHIPPING');
  else if (isReturned) activeIndex = mainStages.length;

  const steps = mainStages.map((stage, i) => {
    const history = latestHistoryFor(histories, stage);
    const unpaidCancellation = stage === 'PENDING_PAYMENT' && cancelAnchor?.anchorStatus === 'PENDING_PAYMENT';
    let state: StepVisualState = 'upcoming';

    if (isCancelled && cancelAnchor) {
      if (unpaidCancellation) state = 'skipped';
      else if (stage === 'SHIPPING' && cancelAnchor.anchorStatus === 'DELIVERY_FAILED') state = 'failed';
      else state = i <= cancelAnchor.anchorIndex ? 'done' : 'skipped';
    } else if (isReturned) {
      state = 'done';
    } else if (isDeliveryFailed) {
      const shippingIdx = mainStages.indexOf('SHIPPING');
      if (i < shippingIdx) state = 'done';
      else if (i === shippingIdx) state = 'failed';
      else state = 'upcoming';
    } else if (isCreated) {
      state = 'upcoming';
    } else if (i < activeIndex || (stage === 'DELIVERED' && order.status === 'DELIVERED')) {
      state = 'done';
    } else if (i === activeIndex) {
      state = 'current';
    }

    const paidFirstStep = stage === 'PENDING_PAYMENT' && state === 'done';
    let subText = 'Tiếp theo';
    if (paidFirstStep) {
      const paidAt = paymentHistory?.changedAt ?? latestHistoryFor(histories, 'CONFIRMED')?.changedAt;
      subText = paidAt ? formatDateTime(paidAt) : 'Hoàn tất';
    } else if (state === 'failed' && latestFailed) {
      subText = formatDateTime(latestFailed.changedAt);
    } else if (state === 'skipped') {
      subText = 'Không thực hiện';
    } else if (history) {
      subText = formatDateTime(history.changedAt);
    } else if (state === 'current') {
      subText = formatDateTime(i === 0 ? order.createdAt : (order.updatedAt || order.createdAt));
    } else if (state === 'done' || state === 'failed') {
      subText = i === 0 ? formatDateTime(order.createdAt) : 'Hoàn tất';
    }

    return {
      stage,
      label: paidFirstStep ? 'Đã thanh toán' : (unpaidCancellation ? 'Chưa thanh toán' : (ORDER_STATUS[stage]?.label ?? stage)),
      state,
      subText,
      dotText: state === 'done' ? '✓' : state === 'failed' ? '!' : String(i + 1),
    };
  });

  const branches: BranchNode[] = [];

  if (isCreated) {
    branches.push({
      key: 'created',
      kind: 'hold',
      anchorLabel: 'Khởi tạo',
      title: ORDER_STATUS.CREATED.label,
      timestamp: order.createdAt,
      active: true,
    });
  }

  if (failedHistories.length > 0 || isDeliveryFailed) {
    const attemptSuffix = failedHistories.length > 1 ? ` (×${failedHistories.length})` : '';
    branches.push({
      key: 'delivery-failed',
      kind: 'failed',
      anchorLabel: ORDER_STATUS.SHIPPING.label,
      title: `${ORDER_STATUS.DELIVERY_FAILED.label}${attemptSuffix}`,
      timestamp: latestFailed?.changedAt ?? (isDeliveryFailed ? order.updatedAt : null),
      note: latestFailed?.note,
      active: isDeliveryFailed,
    });
  }

  if (order.refundHold && !isCancelled && !isReturned) {
    const currentLabel = ORDER_STATUS[order.status]?.label ?? order.status;
    branches.push({
      key: 'refund-hold',
      kind: 'hold',
      anchorLabel: currentLabel,
      title: 'Chờ duyệt hoàn tiền',
      timestamp: order.updatedAt,
      note: 'Đơn hàng đang tạm giữ để quản trị viên xem xét yêu cầu.',
      active: true,
    });
  }

  if (isCancelled && cancelAnchor) {
    branches.push({
      key: 'cancelled',
      kind: 'cancelled',
      anchorLabel: ORDER_STATUS[cancelAnchor.anchorStatus]?.label ?? cancelAnchor.anchorStatus,
      title: ORDER_STATUS.CANCELLED.label,
      timestamp: cancelHistory?.changedAt ?? order.updatedAt,
      note: cancelHistory?.note,
      active: true,
    });
  }

  if (isReturned) {
    branches.push({
      key: 'returned',
      kind: 'returned',
      anchorLabel: ORDER_STATUS.DELIVERED.label,
      title: ORDER_STATUS.RETURNED.label,
      timestamp: returnHistory?.changedAt ?? order.updatedAt,
      note: returnHistory?.note,
      active: true,
    });
  }

  return (
    <div className="order-status-tree" aria-label="Cây trạng thái đơn hàng">
      <div className="timeline">
        {steps.map((step) => (
          <div
            key={step.stage}
            className={`timeline-step ${step.state}`}
            aria-current={step.stage === order.status ? 'step' : undefined}
          >
            <div className="step-dot">{step.dotText}</div>
            <strong>{step.label}</strong>
            <small>{step.subText}</small>
          </div>
        ))}
      </div>

      {branches.length > 0 && (
        <div className="timeline-branches">
          {branches.map((branch) => (
            <div
              key={branch.key}
              className={`timeline-branch ${branch.kind} ${branch.active ? 'active' : 'historical'}`}
            >
              <span className="branch-connector" aria-hidden="true">↳</span>
              <div className="branch-content">
                <div className="branch-head">
                  <span className="branch-anchor">Từ {branch.anchorLabel}</span>
                  <strong>{branch.title}</strong>
                  {branch.timestamp && <small>{formatDateTime(branch.timestamp)}</small>}
                </div>
                {branch.note && <p className="branch-note">{branch.note}</p>}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
