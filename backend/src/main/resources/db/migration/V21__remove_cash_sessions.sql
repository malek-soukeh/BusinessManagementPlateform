-- The cash register needs no opening nor closing: only the refunds of V20 are kept.
ALTER TABLE payments DROP CONSTRAINT ck_payments_refund;
ALTER TABLE payments DROP COLUMN cash_session_id;
ALTER TABLE payments DROP COLUMN refund_session_id;
ALTER TABLE payments ADD CONSTRAINT ck_payments_refund CHECK (
    (refunded_at IS NULL) = (refunded_by IS NULL) AND (refunded_at IS NULL) = (refund_reason IS NULL));
DROP TABLE cash_sessions;
