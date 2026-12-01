-- ============================================================
-- Flyway Database Migration: V1__init_schema.sql
-- Module: Phase 4A Project Initialization & Baseline
-- ============================================================

-- Ensure UUID generation extension is available
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- System Initialization and Schema Version Tracking
CREATE TABLE IF NOT EXISTS system_metadata (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    key_name VARCHAR(100) NOT NULL UNIQUE,
    key_value TEXT NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Insert Platform Initialization Flag
INSERT INTO system_metadata (key_name, key_value, description)
VALUES ('PLATFORM_PHASE', 'PHASE_4A_INITIALIZED', 'Initial Phase 4A Foundation Migration')
ON CONFLICT (key_name) DO NOTHING;
