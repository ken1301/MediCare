DO $$
BEGIN
    -- 1. Alter cabinet_medicines table
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'cabinet_medicines'
    ) THEN
        -- Convert quantity column using quantity::numeric(12,3)
        IF EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'cabinet_medicines'
              AND column_name = 'quantity'
              AND data_type <> 'numeric'
        ) THEN
            ALTER TABLE cabinet_medicines ALTER COLUMN quantity TYPE numeric(12,3) USING quantity::numeric(12,3);
        END IF;

        -- Add inventory_unit column
        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'cabinet_medicines'
              AND column_name = 'inventory_unit'
        ) THEN
            ALTER TABLE cabinet_medicines ADD COLUMN inventory_unit varchar(30);
        END IF;

        -- Add nonnegative stock check constraint
        IF NOT EXISTS (
            SELECT FROM information_schema.table_constraints
            WHERE table_schema = current_schema()
              AND table_name = 'cabinet_medicines'
              AND constraint_name = 'chk_cabinet_medicines_quantity_nonnegative'
        ) THEN
            ALTER TABLE cabinet_medicines
                ADD CONSTRAINT chk_cabinet_medicines_quantity_nonnegative
                CHECK (quantity >= 0);
        END IF;

        -- Add inventory_unit check constraint for valid enum values
        IF NOT EXISTS (
            SELECT FROM information_schema.table_constraints
            WHERE table_schema = current_schema()
              AND table_name = 'cabinet_medicines'
              AND constraint_name = 'chk_cabinet_medicines_inventory_unit'
        ) THEN
            ALTER TABLE cabinet_medicines
                ADD CONSTRAINT chk_cabinet_medicines_inventory_unit
                CHECK (inventory_unit IS NULL OR inventory_unit IN (
                    'TABLET', 'CAPSULE', 'ML', 'MG', 'G', 'DROP', 'PUFF',
                    'SACHET', 'PIECE', 'VIAL', 'AMPOULE', 'TUBE', 'SPRAY',
                    'PATCH', 'BOTTLE', 'DOSE', 'OTHER'
                ));
        END IF;
    END IF;

    -- 2. Alter medications table
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'medications'
    ) THEN
        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'medications'
              AND column_name = 'dose_quantity'
        ) THEN
            ALTER TABLE medications ADD COLUMN dose_quantity numeric(12,3);
        END IF;

        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'medications'
              AND column_name = 'dose_unit'
        ) THEN
            ALTER TABLE medications ADD COLUMN dose_unit varchar(30);
        END IF;

        -- Check constraint for positive paired dose fields (both-or-neither)
        IF NOT EXISTS (
            SELECT FROM information_schema.table_constraints
            WHERE table_schema = current_schema()
              AND table_name = 'medications'
              AND constraint_name = 'chk_medications_dose_pairing'
        ) THEN
            ALTER TABLE medications
                ADD CONSTRAINT chk_medications_dose_pairing
                CHECK (
                    (dose_quantity IS NULL AND dose_unit IS NULL)
                    OR (dose_quantity IS NOT NULL AND dose_unit IS NOT NULL AND dose_quantity > 0)
                );
        END IF;

        -- Check constraint for valid dose_unit enum values
        IF NOT EXISTS (
            SELECT FROM information_schema.table_constraints
            WHERE table_schema = current_schema()
              AND table_name = 'medications'
              AND constraint_name = 'chk_medications_dose_unit'
        ) THEN
            ALTER TABLE medications
                ADD CONSTRAINT chk_medications_dose_unit
                CHECK (dose_unit IS NULL OR dose_unit IN (
                    'TABLET', 'CAPSULE', 'ML', 'MG', 'G', 'DROP', 'PUFF',
                    'SACHET', 'PIECE', 'VIAL', 'AMPOULE', 'TUBE', 'SPRAY',
                    'PATCH', 'BOTTLE', 'DOSE', 'OTHER'
                ));
        END IF;
    END IF;

    -- 3. Alter medication_logs table
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'medication_logs'
    ) THEN
        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'medication_logs'
              AND column_name = 'stock_cabinet_medicine_id'
        ) THEN
            ALTER TABLE medication_logs ADD COLUMN stock_cabinet_medicine_id bigint;
        END IF;

        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'medication_logs'
              AND column_name = 'stock_deducted_quantity'
        ) THEN
            ALTER TABLE medication_logs ADD COLUMN stock_deducted_quantity numeric(12,3);
        END IF;

        IF NOT EXISTS (
            SELECT FROM information_schema.columns
            WHERE table_schema = current_schema()
              AND table_name = 'medication_logs'
              AND column_name = 'stock_deducted_unit'
        ) THEN
            ALTER TABLE medication_logs ADD COLUMN stock_deducted_unit varchar(30);
        END IF;

        -- Check constraint for all-or-none snapshot
        IF NOT EXISTS (
            SELECT FROM information_schema.table_constraints
            WHERE table_schema = current_schema()
              AND table_name = 'medication_logs'
              AND constraint_name = 'chk_medication_logs_stock_snapshot'
        ) THEN
            ALTER TABLE medication_logs
                ADD CONSTRAINT chk_medication_logs_stock_snapshot
                CHECK (
                    (stock_cabinet_medicine_id IS NULL AND stock_deducted_quantity IS NULL AND stock_deducted_unit IS NULL)
                    OR (stock_cabinet_medicine_id IS NOT NULL AND stock_deducted_quantity IS NOT NULL AND stock_deducted_unit IS NOT NULL AND stock_deducted_quantity > 0)
                );
        END IF;

        -- Check constraint for valid stock_deducted_unit enum values
        IF NOT EXISTS (
            SELECT FROM information_schema.table_constraints
            WHERE table_schema = current_schema()
              AND table_name = 'medication_logs'
              AND constraint_name = 'chk_medication_logs_stock_deducted_unit'
        ) THEN
            ALTER TABLE medication_logs
                ADD CONSTRAINT chk_medication_logs_stock_deducted_unit
                CHECK (stock_deducted_unit IS NULL OR stock_deducted_unit IN (
                    'TABLET', 'CAPSULE', 'ML', 'MG', 'G', 'DROP', 'PUFF',
                    'SACHET', 'PIECE', 'VIAL', 'AMPOULE', 'TUBE', 'SPRAY',
                    'PATCH', 'BOTTLE', 'DOSE', 'OTHER'
                ));
        END IF;
    END IF;
END $$;
