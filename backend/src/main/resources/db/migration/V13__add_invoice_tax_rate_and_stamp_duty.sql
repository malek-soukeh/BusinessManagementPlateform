-- Each invoice keeps the VAT rate it was issued with, so that a later change of the
-- configuration never changes an old invoice, and its PDF can print "TVA (19 %)".
ALTER TABLE invoices ADD COLUMN tax_rate NUMERIC(5,2);

-- The existing invoices were all issued with the configured rate: it is found back from
-- their amounts (rounded to a whole percent, as the rates are). An invoice with nothing
-- taxable (100 % discount) cannot tell it: it gets the default rate.
UPDATE invoices
SET tax_rate = CASE
                   WHEN subtotal - discount > 0 THEN round(tax_amount * 100 / (subtotal - discount))
                   ELSE 19
               END;

ALTER TABLE invoices ALTER COLUMN tax_rate SET NOT NULL;
ALTER TABLE invoices ADD CONSTRAINT ck_invoices_tax_rate CHECK (tax_rate >= 0 AND tax_rate <= 100);

-- Stamp duty (timbre fiscal) added to the total of each new invoice. The existing invoices
-- had none: they get 0, so their totals and payments do not change.
ALTER TABLE invoices ADD COLUMN stamp_duty NUMERIC(14,3) NOT NULL DEFAULT 0;
ALTER TABLE invoices ADD CONSTRAINT ck_invoices_stamp_duty CHECK (stamp_duty >= 0);

ALTER TABLE invoices DROP CONSTRAINT ck_invoices_total;
ALTER TABLE invoices ADD CONSTRAINT ck_invoices_total
    CHECK (total_amount = subtotal - discount + tax_amount + stamp_duty);
