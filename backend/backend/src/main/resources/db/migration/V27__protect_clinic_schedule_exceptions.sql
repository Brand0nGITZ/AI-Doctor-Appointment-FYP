-- The application backend owns access to this table. Do not expose schedules
-- directly through Supabase's public Data API.
alter table clinic_schedule_exceptions enable row level security;
