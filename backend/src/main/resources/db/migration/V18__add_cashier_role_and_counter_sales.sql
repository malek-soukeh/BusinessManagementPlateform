-- A cashier (caissier) sells at the counter and only sees his own sales.
ALTER TABLE roles DROP CONSTRAINT ck_roles_name;
ALTER TABLE roles ADD CONSTRAINT ck_roles_name
    CHECK (name IN ('ADMIN', 'MANAGER', 'EMPLOYEE', 'COURIER', 'CASHIER'));

INSERT INTO roles (name, description) VALUES ('CASHIER', 'Sells at the counter and sees his own sales');

-- STANDARD: an order to prepare and ship. COUNTER: sold, paid and taken away at once.
ALTER TABLE orders ADD COLUMN sale_type VARCHAR(20) NOT NULL DEFAULT 'STANDARD';
ALTER TABLE orders ADD CONSTRAINT ck_orders_sale_type CHECK (sale_type IN ('STANDARD', 'COUNTER'));

-- Chosen by the cash screen: a sale sent twice (double click, lost answer) is recorded once.
ALTER TABLE orders ADD COLUMN client_request_id UUID;
ALTER TABLE orders ADD CONSTRAINT uq_orders_client_request_id UNIQUE (client_request_id);

-- The customer of the sales without a name. Created by the API at the first of them, never more than one.
ALTER TABLE customers ADD COLUMN walk_in BOOLEAN NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX uq_customers_walk_in ON customers (walk_in) WHERE walk_in;

-- Cash handed over by the customer, to print the change on the receipt.
ALTER TABLE payments ADD COLUMN cash_received NUMERIC(14,3);
ALTER TABLE payments ADD CONSTRAINT ck_payments_cash_received
    CHECK (cash_received IS NULL OR (method = 'CASH' AND cash_received >= amount));
