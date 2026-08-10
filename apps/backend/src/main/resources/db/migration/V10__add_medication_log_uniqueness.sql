DO $$
BEGIN
    IF EXISTS (
        SELECT FROM information_schema.tables
        WHERE table_schema = current_schema() AND table_name = 'medication_logs'
    ) THEN
        IF EXISTS (
            SELECT 1
            FROM medication_logs
            GROUP BY medication_id, scheduled_time
            HAVING COUNT(*) > 1
        ) THEN
            RAISE EXCEPTION
                'Cannot add medication log uniqueness: duplicate medication_id and scheduled_time pairs exist';
        END IF;

        IF NOT EXISTS (
            SELECT 1
            FROM information_schema.table_constraints
            WHERE table_schema = current_schema()
              AND table_name = 'medication_logs'
              AND constraint_name = 'uk_medication_logs_medication_scheduled_time'
        ) THEN
            ALTER TABLE medication_logs
                ADD CONSTRAINT uk_medication_logs_medication_scheduled_time
                UNIQUE (medication_id, scheduled_time);
        END IF;
    END IF;
END $$;
