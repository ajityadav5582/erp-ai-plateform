ALTER TABLE IF EXISTS companies
    DROP CONSTRAINT IF EXISTS chk_companies_business_type;

ALTER TABLE IF EXISTS companies
    ADD CONSTRAINT chk_companies_business_type CHECK (
        business_type IN (
            'RESTAURANT',
            'PETROL_PUMP',
            'RETAIL',
            'WHOLESALE_TRADING',
            'MANUFACTURING',
            'SERVICES',
            'CAFE',
            'HOTEL',
            'SWEETS_RETAIL',
            'GENERAL_RETAIL',
            'GROCERY',
            'HARDWARE',
            'SANITARY',
            'PHARMACY',
            'CLOTHING',
            'OTHER'
        )
    );

