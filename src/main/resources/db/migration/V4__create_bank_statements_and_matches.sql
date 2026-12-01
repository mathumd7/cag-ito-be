-- ============================================================
-- Flyway Database Migration: V4__create_bank_statements_and_matches.sql
-- Module: Bank Statements, Bank Transactions, and Two-Way Reconciliation
-- ============================================================

-- 1. Bank Statements Table
CREATE TABLE IF NOT EXISTS bank_statements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    statement_name VARCHAR(255) NOT NULL,
    bank_name VARCHAR(150) NOT NULL,
    account_number VARCHAR(100) NOT NULL,
    statement_period VARCHAR(100),
    transaction_count INT NOT NULL DEFAULT 0,
    total_debit NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    total_credit NUMERIC(15, 2) NOT NULL DEFAULT 0.00,
    processing_status VARCHAR(50) NOT NULL DEFAULT 'Completed',
    uploaded_date TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    file_name VARCHAR(255) NOT NULL,
    file_size VARCHAR(50),
    document_id UUID REFERENCES documents(id) ON DELETE SET NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_bank_statements_bank_name ON bank_statements(bank_name);
CREATE INDEX IF NOT EXISTS idx_bank_statements_account_number ON bank_statements(account_number);

-- 2. Bank Transactions Table
CREATE TABLE IF NOT EXISTS bank_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    statement_id UUID NOT NULL REFERENCES bank_statements(id) ON DELETE CASCADE,
    transaction_date DATE NOT NULL,
    reference VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    debit NUMERIC(15, 2),
    credit NUMERIC(15, 2),
    amount NUMERIC(15, 2) NOT NULL,
    currency VARCHAR(10) NOT NULL DEFAULT 'SGD',
    counterparty VARCHAR(255) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'Unmatched',
    matched_invoice_id UUID REFERENCES invoices(id) ON DELETE SET NULL,
    invoice_reference VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_bank_tx_statement_id ON bank_transactions(statement_id);
CREATE INDEX IF NOT EXISTS idx_bank_tx_reference ON bank_transactions(reference);
CREATE INDEX IF NOT EXISTS idx_bank_tx_matched_invoice_id ON bank_transactions(matched_invoice_id);
CREATE INDEX IF NOT EXISTS idx_bank_tx_status ON bank_transactions(status);

-- 3. Reconciliations (Matches) Table
CREATE TABLE IF NOT EXISTS reconciliations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    transaction_id UUID NOT NULL REFERENCES bank_transactions(id) ON DELETE CASCADE,
    match_status VARCHAR(50) NOT NULL DEFAULT 'MATCHED',
    match_score INT NOT NULL DEFAULT 100,
    reference_match VARCHAR(20) NOT NULL DEFAULT 'Pass',
    vendor_match VARCHAR(20) NOT NULL DEFAULT 'Pass',
    amount_match VARCHAR(20) NOT NULL DEFAULT 'Pass',
    currency_match VARCHAR(20) NOT NULL DEFAULT 'Pass',
    date_match VARCHAR(20) NOT NULL DEFAULT 'Pass',
    notes TEXT,
    reconciled_at TIMESTAMP WITH TIME ZONE,
    reconciled_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100)
);

CREATE INDEX IF NOT EXISTS idx_reconciliations_invoice_id ON reconciliations(invoice_id);
CREATE INDEX IF NOT EXISTS idx_reconciliations_transaction_id ON reconciliations(transaction_id);
CREATE INDEX IF NOT EXISTS idx_reconciliations_match_status ON reconciliations(match_status);
