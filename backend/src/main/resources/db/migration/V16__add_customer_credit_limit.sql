-- Credit limit of a customer: the most he may owe at once (unpaid invoices). NULL: no limit.
ALTER TABLE customers ADD COLUMN credit_limit NUMERIC(14,3);
ALTER TABLE customers ADD CONSTRAINT ck_customers_credit_limit CHECK (credit_limit IS NULL OR credit_limit >= 0);
