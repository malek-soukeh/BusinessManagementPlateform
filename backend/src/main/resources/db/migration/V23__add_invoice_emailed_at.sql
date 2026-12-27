-- The invoice is e-mailed to the customer once the order is delivered: the moment it left is kept.
ALTER TABLE invoices ADD COLUMN emailed_at TIMESTAMPTZ;
