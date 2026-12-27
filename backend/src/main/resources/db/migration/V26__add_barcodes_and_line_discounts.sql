-- Barcodes for the cash register, and discounts on the lines of a sale.
ALTER TABLE products ADD COLUMN barcode VARCHAR(50);
CREATE UNIQUE INDEX uq_products_barcode ON products (barcode) WHERE barcode IS NOT NULL;

-- The unit price stays the price charged; the rate says how much was taken off the catalogue price.
ALTER TABLE order_items ADD COLUMN discount_rate NUMERIC(5,2) NOT NULL DEFAULT 0;
ALTER TABLE order_items ADD CONSTRAINT ck_order_items_discount_rate CHECK (discount_rate >= 0 AND discount_rate <= 100);
