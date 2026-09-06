begin;

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create table if not exists public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    account_type text not null check (account_type in ('PATIENT', 'CLINIC')),
    full_name text not null check (char_length(trim(full_name)) between 1 and 120),
    phone text not null check (char_length(trim(phone)) between 5 and 30),
    identity_number text not null check (char_length(trim(identity_number)) between 1 and 40),
    created_at timestamptz not null default now(),
    constraint profiles_patient_ic_format
        check (account_type <> 'PATIENT' or identity_number ~ '^[0-9]{6}-[0-9]{2}-[0-9]{4}$')
);

create unique index if not exists profiles_patient_ic_unique
    on public.profiles (identity_number)
    where account_type = 'PATIENT';

create unique index if not exists clinics_owner_id_unique
    on public.clinics (owner_id)
    where owner_id is not null;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conrelid = 'public.clinics'::regclass
          and conname = 'clinics_owner_id_fkey'
    ) then
        alter table public.clinics
            add constraint clinics_owner_id_fkey
            foreign key (owner_id) references public.profiles(id) on delete cascade;
    end if;
end;
$$;

create table if not exists public.patients (
    patient_id bigint generated always as identity primary key,
    user_id uuid not null unique references public.profiles(id) on delete cascade,
    ic_number text not null unique
        check (ic_number ~ '^[0-9]{6}-[0-9]{2}-[0-9]{4}$'),
    date_of_birth date,
    gender text check (gender in ('MALE', 'FEMALE', 'OTHER', 'PREFER_NOT_TO_SAY')),
    emergency_contact text
        check (emergency_contact is null or char_length(trim(emergency_contact)) between 5 and 30),
    known_allergies text,
    account_status text not null default 'ACTIVE'
        check (account_status in ('ACTIVE', 'SUSPENDED', 'DEACTIVATED')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create table if not exists public.ai_consultations (
    ai_consultation_id bigint generated always as identity primary key,
    patient_id bigint not null references public.patients(patient_id) on delete restrict,
    symptom_profile jsonb not null default '{}'::jsonb
        check (jsonb_typeof(symptom_profile) = 'object'),
    consultation_status text not null default 'ACTIVE'
        check (consultation_status in ('ACTIVE', 'COMPLETED', 'ABANDONED')),
    started_at timestamptz not null default now(),
    completed_at timestamptz,
    created_at timestamptz not null default now(),
    constraint ai_consultations_completion_consistent check (
        (consultation_status = 'COMPLETED' and completed_at is not null)
        or (consultation_status <> 'COMPLETED' and completed_at is null)
    )
);

create table if not exists public.ai_consultation_messages (
    message_id bigint generated always as identity primary key,
    ai_consultation_id bigint not null
        references public.ai_consultations(ai_consultation_id) on delete cascade,
    sender_type text not null check (sender_type in ('PATIENT', 'ASSISTANT', 'SYSTEM')),
    message_text text not null check (char_length(trim(message_text)) between 1 and 4000),
    sequence_number integer not null check (sequence_number > 0),
    created_at timestamptz not null default now(),
    unique (ai_consultation_id, sequence_number)
);

create table if not exists public.triage_results (
    triage_id bigint generated always as identity primary key,
    ai_consultation_id bigint not null unique
        references public.ai_consultations(ai_consultation_id) on delete cascade,
    symptom_summary text not null check (char_length(trim(symptom_summary)) > 0),
    urgency_level text not null check (urgency_level in ('LOW', 'MEDIUM', 'HIGH', 'EMERGENCY')),
    suggested_action text not null check (char_length(trim(suggested_action)) > 0),
    model_name text,
    prompt_version text,
    is_diagnosis boolean not null default false check (is_diagnosis = false),
    triage_date timestamptz not null default now()
);

create index if not exists ai_consultations_patient_started_idx
    on public.ai_consultations (patient_id, started_at desc);
create index if not exists ai_consultation_messages_consultation_sequence_idx
    on public.ai_consultation_messages (ai_consultation_id, sequence_number);

create or replace function private.create_registration_profile()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
    requested_type text := new.raw_user_meta_data ->> 'account_type';
    requested_identity text := trim(new.raw_user_meta_data ->> 'identity_number');
begin
    if requested_type is null or requested_type not in ('PATIENT', 'CLINIC') then
        raise exception 'Invalid registration account type';
    end if;

    if requested_type = 'CLINIC' then
        raise exception 'Clinic registration is pending reconciliation with the clinic schema';
    end if;

    if requested_identity !~ '^[0-9]{6}-[0-9]{2}-[0-9]{4}$' then
        raise exception 'Patient IC must use YYMMDD-SS-NNNN format';
    end if;

    insert into public.profiles (id, account_type, full_name, phone, identity_number)
    values (new.id, requested_type, trim(new.raw_user_meta_data ->> 'full_name'),
        trim(new.raw_user_meta_data ->> 'phone'), requested_identity);

    insert into public.patients (user_id, ic_number)
    values (new.id, requested_identity);
    return new;
end;
$$;

revoke all on function private.create_registration_profile() from public, anon, authenticated;
drop trigger if exists carelink_registration_created on auth.users;
create trigger carelink_registration_created after insert on auth.users
    for each row execute function private.create_registration_profile();

alter table public.profiles enable row level security;
alter table public.patients enable row level security;
alter table public.ai_consultations enable row level security;
alter table public.ai_consultation_messages enable row level security;
alter table public.triage_results enable row level security;

revoke all on public.profiles, public.patients, public.ai_consultations,
    public.ai_consultation_messages, public.triage_results from anon, authenticated;
grant select on public.profiles, public.patients, public.ai_consultations,
    public.ai_consultation_messages, public.triage_results to authenticated;
grant update (full_name, phone) on public.profiles to authenticated;
grant update (date_of_birth, gender, emergency_contact, known_allergies)
    on public.patients to authenticated;
grant insert (patient_id) on public.ai_consultations to authenticated;
grant insert (ai_consultation_id, sender_type, message_text, sequence_number)
    on public.ai_consultation_messages to authenticated;
grant usage, select on sequence public.ai_consultations_ai_consultation_id_seq to authenticated;
grant usage, select on sequence public.ai_consultation_messages_message_id_seq to authenticated;

drop policy if exists profiles_read_own on public.profiles;
create policy profiles_read_own on public.profiles for select to authenticated
    using ((select auth.uid()) = id);
drop policy if exists profiles_update_own on public.profiles;
create policy profiles_update_own on public.profiles for update to authenticated
    using ((select auth.uid()) = id) with check ((select auth.uid()) = id);

drop policy if exists patients_read_own on public.patients;
create policy patients_read_own on public.patients for select to authenticated
    using ((select auth.uid()) = user_id);
drop policy if exists patients_update_own on public.patients;
create policy patients_update_own on public.patients for update to authenticated
    using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);

drop policy if exists ai_consultations_read_own on public.ai_consultations;
create policy ai_consultations_read_own on public.ai_consultations for select to authenticated
    using (exists (
        select 1 from public.patients
        where patients.patient_id = ai_consultations.patient_id
          and patients.user_id = (select auth.uid())
    ));
drop policy if exists ai_consultations_create_own on public.ai_consultations;
create policy ai_consultations_create_own on public.ai_consultations for insert to authenticated
    with check (exists (
        select 1 from public.patients
        where patients.patient_id = ai_consultations.patient_id
          and patients.user_id = (select auth.uid())
    ));

drop policy if exists ai_messages_read_own on public.ai_consultation_messages;
create policy ai_messages_read_own on public.ai_consultation_messages for select to authenticated
    using (exists (
        select 1 from public.ai_consultations
        join public.patients using (patient_id)
        where ai_consultations.ai_consultation_id = ai_consultation_messages.ai_consultation_id
          and patients.user_id = (select auth.uid())
    ));
drop policy if exists ai_messages_create_patient_own on public.ai_consultation_messages;
create policy ai_messages_create_patient_own on public.ai_consultation_messages for insert to authenticated
    with check (sender_type = 'PATIENT' and exists (
        select 1 from public.ai_consultations
        join public.patients using (patient_id)
        where ai_consultations.ai_consultation_id = ai_consultation_messages.ai_consultation_id
          and patients.user_id = (select auth.uid())
    ));

drop policy if exists triage_results_read_own on public.triage_results;
create policy triage_results_read_own on public.triage_results for select to authenticated
    using (exists (
        select 1 from public.ai_consultations
        join public.patients using (patient_id)
        where ai_consultations.ai_consultation_id = triage_results.ai_consultation_id
          and patients.user_id = (select auth.uid())
    ));

commit;
