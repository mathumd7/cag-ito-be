-- ============================================================
-- Flyway Database Migration: V6__relax_invoice_amount_not_null_constraints.sql
-- ============================================================
-- OCR extraction can legitimately leave optional invoice fields empty (e.g. no discount,
-- freight or GST line on the document). Some databases still carry the V3 NOT NULL
-- constraints, so uploads fail with "null value in column ... violates not-null constraint".
-- DROP NOT NULL is a no-op on columns that are already nullable, so this is safe to re-run
-- on databases where V5 was applied.

-- 1. Invoices: optional header fields
ALTER TABLE invoices ALTER COLUMN due_date DROP NOT NULL;
ALTER TABLE invoices ALTER COLUMN po_number DROP NOT NULL;
ALTER TABLE invoices ALTER COLUMN customer_name DROP NOT NULL;
ALTER TABLE invoices ALTER COLUMN currency DROP NOT NULL;
ALTER TABLE invoices ALTER COLUMN payment_terms DROP NOT NULL;

-- 2. Invoices: optional amount fields
ALTER TABLE invoices ALTER COLUMN subtotal DROP NOT NULL;
ALTER TABLE invoices ALTER COLUMN discount DROP NOT NULL;
ALTER TABLE invoices ALTER COLUMN freight DROP NOT NULL;
ALTER TABLE invoices ALTER COLUMN gst DROP NOT NULL;

-- 3. Vendors: details not always present on the document
ALTER TABLE vendors ALTER COLUMN registration_number DROP NOT NULL;
ALTER TABLE vendors ALTER COLUMN address DROP NOT NULL;