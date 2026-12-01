-- Cho phép hoàn tiền vào StoreCredit khi đơn đã thanh toán (PAID) bị hủy
-- mà không đi qua yêu cầu hoàn tiền (refund_requests).
-- Loại giao dịch mới 'CANCELLATION' không gắn refund_request_id, mỗi đơn chỉ hoàn một lần.

-- V13 tạo ràng buộc CHECK cấp bảng (kind/refund_request_id) với tên do Postgres tự sinh.
-- Gỡ đúng ràng buộc đó bằng cách dò theo định nghĩa, rồi tạo lại ràng buộc có tên rõ ràng.
DO $$
DECLARE
    conname_to_drop TEXT;
BEGIN
    SELECT con.conname INTO conname_to_drop
    FROM pg_constraint con
    JOIN pg_class rel ON rel.oid = con.conrelid
    WHERE rel.relname = 'store_credit_entries'
      AND con.contype = 'c'
      AND pg_get_constraintdef(con.oid) ILIKE '%refund_request_id%'
      AND pg_get_constraintdef(con.oid) ILIKE '%kind%'
    LIMIT 1;

    IF conname_to_drop IS NOT NULL THEN
        EXECUTE format('ALTER TABLE store_credit_entries DROP CONSTRAINT %I', conname_to_drop);
    END IF;
END $$;

ALTER TABLE store_credit_entries
    ADD CONSTRAINT ck_store_credit_entries_kind CHECK (
        (kind = 'REFUND' AND refund_request_id IS NOT NULL)
        OR (kind = 'PURCHASE' AND refund_request_id IS NULL)
        OR (kind = 'CANCELLATION' AND refund_request_id IS NULL)
    );

CREATE UNIQUE INDEX IF NOT EXISTS uq_store_credit_cancellation
    ON store_credit_entries (order_id) WHERE kind = 'CANCELLATION';
