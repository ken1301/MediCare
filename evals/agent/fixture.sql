-- Synthetic data for the agent eval. Runs only in the throw-away medicare_eval database.
\set ON_ERROR_STOP on
begin;

do $$ begin
  if current_database() <> 'medicare_eval' then
    raise exception 'fixture.sql must run in medicare_eval, not in %', current_database();
  end if;
end $$;

create temp table day on commit drop as
  select (now() at time zone 'Asia/Ho_Chi_Minh')::date as today;

-- Children of the patient account, in the first family that account owns.
insert into health_profiles (created_at, updated_at, full_name, is_child, relationship, family_id, user_id,
                             drug_allergy_status, allergies)
select now(), now(), child.name, true, 'Con', f.id, u.id, child.allergy_status, child.allergies
from users u
join families f on f.id = (select min(id) from families where owner_id = u.id)
cross join (values
  ('Eval Child', 'DECLARED', 'ghi chú thử'),
  ('Eval Undeclared', 'NOT_DECLARED', null),
  ('Eval Canary', 'NONE', null)) as child(name, allergy_status, allergies)
where u.email = 'patient@rn-local.example.test';

insert into health_profile_drug_allergies (created_at, updated_at, health_profile_id, kind, catalog_key)
select now(), now(), id, 'GROUP', 'penicillin' from health_profiles where full_name = 'Eval Child';

insert into medications (created_at, updated_at, health_profile_id, medicine_name, dosage, dose_quantity, dose_unit,
                         frequency, times_per_day, time_slots, start_date, status)
select now(), now(), p.id, m.name, m.dosage, m.quantity, m.unit, m.frequency, m.times, m.slots,
       day.today + m.starts, 'ACTIVE'
from day, (values
  ('Eval Child', 'Paracetamol 150mg', '1 gói', 1, 'SACHET', 'AS_NEEDED', null::int, null, -7),
  ('Eval Child', 'Siro ho Prospan 100ml', '2,5 ml', 2.5, 'ML', 'THREE_TIMES_DAILY', 3, '08:00,13:00,20:00', -7),
  ('Eval Child', 'Vitamin D3', '1 giọt', 1, 'DROP', 'ONCE_DAILY', 1, '08:00', 1),
  ('Eval Canary', 'Canarymycin 11mg', '3 viên', 3, 'TABLET', 'ONCE_DAILY', 1, '09:00', -7)
) as m(profile, name, dosage, quantity, unit, frequency, times, slots, starts)
join health_profiles p on p.full_name = m.profile;

-- Of the 21 past syrup doses 15 are recorded; the evening ones are not, except on the first day.
insert into medication_logs (created_at, updated_at, is_notified, medication_id, scheduled_time, status, taken_time)
select now(), now(), false, m.id, at, status, case when status = 'TAKEN' then at end
from (
  select m.id, (d.date + slot::time) at time zone 'Asia/Ho_Chi_Minh' as at,
         case when d.date < day.today and (slot <> '20:00' or (day.today - d.date) = 7) then 'TAKEN' else 'PENDING' end as status
  from medications m
  join health_profiles p on p.id = m.health_profile_id and p.full_name like 'Eval %'
  cross join day
  cross join lateral (select generate_series(m.start_date, day.today + 60, '1 day')::date as date) d
  cross join lateral unnest(string_to_array(m.time_slots, ',')) as slot
) m;

commit;
