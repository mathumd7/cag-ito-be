-- ============================================================
-- Flyway Database Migration: V3__create_invoices_and_line_items.sql
-- ============================================================

-- 1. Invoices Table
CREATE TABLE IF NOT EXISTS invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_number VARCHAR(100) NOT NULL,
    invoice_date DATE NOT NULL,
    due_date DATE NOT NULL,
    vendor_id UUID NOT NULL REFERENCES vendors(id) ON DELETE RESTRICT,
    po_number VARCHAR(100) NOT NULL,
    do_number VARCHAR(100),
    customer_name VARCHAR(255) NOT NULL DEFAULT 'Singapore Infrastructure Development Board',
    currency VARCHAR(10) NOT NULL DEFAULT 'SGD',
    payment_terms VARCHAR(100) NOT NULL DEFAULT '30 days',
    subtotal NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    discount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    freight NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    gst NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    total_amount NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    extraction_confidence DOUBLE PRECISION NOT NULL DEFAULT 0.95,
    document_id UUID REFERENCES documents(id) ON DELETE SET NULL,
    processing_status VARCHAR(50) NOT NULL DEFAULT 'Pending Review',
    approval_status VARCHAR(50) NOT NULL DEFAULT 'Pending',
    rejection_reason TEXT,
    source VARCHAR(50) NOT NULL DEFAULT 'Manual Upload',
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_invoices_invoice_number ON invoices(invoice_number);
CREATE INDEX IF NOT EXISTS idx_invoices_vendor_id ON invoices(vendor_id);
CREATE INDEX IF NOT EXISTS idx_invoices_po_number ON invoices(po_number);
CREATE INDEX IF NOT EXISTS idx_invoices_processing_status ON invoices(processing_status);
CREATE INDEX IF NOT EXISTS idx_invoices_invoice_date ON invoices(invoice_date);

-- 2. Invoice Line Items Table
CREATE TABLE IF NOT EXISTS invoice_line_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    line_number INTEGER NOT NULL,
    description VARCHAR(500) NOT NULL,
    grade VARCHAR(100),
    specification VARCHAR(255),
    quantity NUMERIC(15, 3) NOT NULL,
    unit VARCHAR(50) NOT NULL,
    unit_price NUMERIC(15, 2) NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_invoice_line_items_invoice_id ON invoice_line_items(invoice_id);

-- 3. Validation Results Table
CREATE TABLE IF NOT EXISTS validation_results (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    rule_code VARCHAR(100) NOT NULL,
    field_name VARCHAR(100),
    status VARCHAR(50) NOT NULL DEFAULT 'PASSED',
    severity VARCHAR(50) NOT NULL DEFAULT 'INFO',
    message TEXT NOT NULL,
    details TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_validation_results_invoice_id ON validation_results(invoice_id);
