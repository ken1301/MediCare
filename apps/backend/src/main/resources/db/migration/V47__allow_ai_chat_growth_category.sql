-- AI chat PROFILE mode may also share the latest growth measurements
-- (date, weight, height, head circumference, BMI) of the consented profile.
ALTER TABLE ai_chat_consents
    DROP CONSTRAINT chk_ai_chat_consents_allowed_categories;

ALTER TABLE ai_chat_consents
    ADD CONSTRAINT chk_ai_chat_consents_allowed_categories CHECK (
        data_categories <@ '["BASIC_HEALTH", "MEDICATION_SCHEDULE", "VACCINATION_SCHEDULE", "GROWTH_RECORD"]'::jsonb
    );
