ALTER TABLE orders
    ADD COLUMN refund_hold BOOLEAN NOT NULL DEFAULT FALSE;

INSERT INTO refund_requests (order_id, amount, reason, status, created_at)
SELECT
    o.id,
    CASE WHEN p.status = 'PAID' THEN p.amount ELSE o.total_amount END,
    o.cancellation_request_reason,
    'PENDING',
    CURRENT_TIMESTAMP
FROM orders o
INNER JOIN payments p ON p.order_id = o.id
WHERE o.cancellation_request_reason IS NOT NULL
  AND NULLIF(TRIM(o.cancellation_request_reason), '') IS NOT NULL
  AND o.status IN ('CONFIRMED', 'PACKING')
  AND NOT EXISTS (
      SELECT 1
      FROM refund_requests rr
      WHERE rr.order_id = o.id
        AND rr.status IN ('PENDING', 'APPROVED')
  );

UPDATE orders o
SET refund_hold = TRUE
WHERE EXISTS (
    SELECT 1
    FROM refund_requests rr
    WHERE rr.order_id = o.id
      AND rr.status = 'PENDING'
);

UPDATE orders
SET cancellation_request_reason = NULL
WHERE cancellation_request_reason IS NOT NULL
  AND status IN ('CONFIRMED', 'PACKING');
