-- Cancellation of a sale at the counter with the agreement of a manager (D54).
-- The PIN of a manager or an administrator, hashed like the passwords; empty until he chooses one.
ALTER TABLE users ADD COLUMN pos_pin_hash VARCHAR(100);

-- Who agreed to cancel the sale: the manager himself, or the one who typed his PIN on the cashier's register.
ALTER TABLE orders ADD COLUMN cancel_approved_by BIGINT;
ALTER TABLE orders ADD CONSTRAINT fk_orders_cancel_approved_by
    FOREIGN KEY (cancel_approved_by) REFERENCES users (id) ON DELETE RESTRICT;
