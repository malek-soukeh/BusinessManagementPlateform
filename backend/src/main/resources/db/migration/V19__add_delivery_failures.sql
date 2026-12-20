-- A courier who cannot deliver says why: the order comes back to be planned again.
-- The reason is the one of the last attempt, cleared once the delivery is planned or started again.
ALTER TABLE deliveries ADD COLUMN failed_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE deliveries ADD COLUMN failed_at TIMESTAMPTZ;
ALTER TABLE deliveries ADD COLUMN failure_reason VARCHAR(30);
ALTER TABLE deliveries ADD COLUMN failure_note VARCHAR(500);
ALTER TABLE deliveries ADD CONSTRAINT ck_deliveries_failed_attempts CHECK (failed_attempts >= 0);
ALTER TABLE deliveries ADD CONSTRAINT ck_deliveries_failure_reason
    CHECK (failure_reason IN ('CUSTOMER_ABSENT', 'REFUSED', 'WRONG_ADDRESS', 'OTHER'));
ALTER TABLE deliveries ADD CONSTRAINT ck_deliveries_failure CHECK ((failed_at IS NULL) = (failure_reason IS NULL));
