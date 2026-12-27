-- VAT by product (D50): each product has its rate, frozen on the lines of the orders and quotes like the price;
-- an invoice and a credit note keep the detail of their VAT by rate.
ALTER TABLE products ADD COLUMN tax_rate NUMERIC(5,2) NOT NULL DEFAULT ${default_tax_rate};
ALTER TABLE products ADD CONSTRAINT ck_products_tax_rate CHECK (tax_rate >= 0 AND tax_rate <= 100);

-- The lines already invoiced take the rate of their invoice, the others the default rate.
ALTER TABLE order_items ADD COLUMN tax_rate NUMERIC(5,2);
UPDATE order_items oi SET tax_rate = i.tax_rate FROM invoices i WHERE i.order_id = oi.order_id;
UPDATE order_items SET tax_rate = ${default_tax_rate} WHERE tax_rate IS NULL;
ALTER TABLE order_items ALTER COLUMN tax_rate SET NOT NULL;
ALTER TABLE order_items ADD CONSTRAINT ck_order_items_tax_rate CHECK (tax_rate >= 0 AND tax_rate <= 100);

ALTER TABLE quote_items ADD COLUMN tax_rate NUMERIC(5,2);
UPDATE quote_items qi SET tax_rate = q.tax_rate FROM quotes q WHERE q.id = qi.quote_id;
ALTER TABLE quote_items ALTER COLUMN tax_rate SET NOT NULL;
ALTER TABLE quote_items ADD CONSTRAINT ck_quote_items_tax_rate CHECK (tax_rate >= 0 AND tax_rate <= 100);

-- A single rate on a document is kept here; null when it has several (see the detail below).
ALTER TABLE invoices ALTER COLUMN tax_rate DROP NOT NULL;
ALTER TABLE quotes ALTER COLUMN tax_rate DROP NOT NULL;

CREATE TABLE invoice_taxes (
    invoice_id BIGINT        NOT NULL,
    rate       NUMERIC(5,2)  NOT NULL,
    -- Net amount excluding tax at this rate, after its share of the discount.
    taxable    NUMERIC(14,3) NOT NULL,
    tax_amount NUMERIC(14,3) NOT NULL,
    CONSTRAINT pk_invoice_taxes PRIMARY KEY (invoice_id, rate),
    CONSTRAINT fk_invoice_taxes_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE CASCADE
);
INSERT INTO invoice_taxes (invoice_id, rate, taxable, tax_amount)
SELECT id, tax_rate, subtotal - discount, tax_amount FROM invoices;

CREATE TABLE credit_note_taxes (
    credit_note_id BIGINT        NOT NULL,
    rate           NUMERIC(5,2)  NOT NULL,
    taxable        NUMERIC(14,3) NOT NULL,
    tax_amount     NUMERIC(14,3) NOT NULL,
    CONSTRAINT pk_credit_note_taxes PRIMARY KEY (credit_note_id, rate),
    CONSTRAINT fk_credit_note_taxes_credit_note FOREIGN KEY (credit_note_id) REFERENCES credit_notes (id) ON DELETE CASCADE
);
INSERT INTO credit_note_taxes (credit_note_id, rate, taxable, tax_amount)
SELECT cn.id, i.tax_rate, cn.subtotal - cn.discount, cn.tax_amount
FROM credit_notes cn JOIN invoices i ON i.id = cn.invoice_id;
