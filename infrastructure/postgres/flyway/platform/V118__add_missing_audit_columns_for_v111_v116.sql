-- V118: Add missing OptimisticLock / AuditableEntity columns on tables created in V116.
-- ItemBatch and ItemSerialNumber extend TenantScopedEntity -> OptimisticLock -> AuditableEntity -> BaseEntity,
-- which maps created_by (String, len 100), updated_by (String, len 100), and version (Integer, NOT NULL).
-- VatReturn (V111) and BarcodeSequence (V115) are standalone entities and already include all mapped columns.

ALTER TABLE public.item_batches
    ADD COLUMN IF NOT EXISTS created_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0;

ALTER TABLE public.item_serial_numbers
    ADD COLUMN IF NOT EXISTS created_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 0;
