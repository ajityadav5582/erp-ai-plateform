-- V074: Add Item Tier 1 and Tier 2 Enhancements (Brands Master, Multi-Barcode, Pharmacy & Serial/IMEI Tracking)

-- 1. Create Brands table
CREATE TABLE IF NOT EXISTS brands (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    code VARCHAR(50),
    description TEXT,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_company_brand_name UNIQUE (company_id, name)
);

CREATE INDEX IF NOT EXISTS idx_brands_tenant_company ON brands(tenant_id, company_id);

-- 2. Enhance items table with Tier 1 and Tier 2 columns
ALTER TABLE items
    ADD COLUMN IF NOT EXISTS brand_id BIGINT REFERENCES brands(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS generic_name VARCHAR(255),
    ADD COLUMN IF NOT EXISTS rack_location VARCHAR(100),
    ADD COLUMN IF NOT EXISTS is_prescription_required BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS is_serial_tracked BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS warranty_months INTEGER NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_items_brand ON items(brand_id);
CREATE INDEX IF NOT EXISTS idx_items_generic_name ON items(tenant_id, company_id, generic_name);

-- 3. Create item_barcodes table for secondary / packaging barcodes
CREATE TABLE IF NOT EXISTS item_barcodes (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL REFERENCES items(id) ON DELETE CASCADE,
    barcode VARCHAR(100) NOT NULL,
    packaging_uom_id BIGINT REFERENCES inventory_units(id) ON DELETE SET NULL,
    description VARCHAR(100),
    is_primary BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_company_item_barcode_entry UNIQUE (company_id, barcode)
);

CREATE INDEX IF NOT EXISTS idx_item_barcodes_item ON item_barcodes(item_id);
CREATE INDEX IF NOT EXISTS idx_item_barcodes_lookup ON item_barcodes(tenant_id, company_id, barcode);

