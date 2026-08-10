-- Keep one logical medicine per cabinet at the database boundary.
CREATE UNIQUE INDEX idx_cabinet_medicines_cabinet_medicine_name_unique
    ON public.cabinet_medicines (cabinet_id, LOWER(medicine_name));
