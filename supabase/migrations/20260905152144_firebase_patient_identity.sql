begin;

drop trigger if exists carelink_registration_created on auth.users;

alter table public.patients
    alter column user_id drop not null,
    add column if not exists app_user_id uuid;

do $$
begin
    if not exists (
        select 1 from pg_constraint
        where conrelid = 'public.patients'::regclass
          and conname = 'patients_app_user_id_fkey'
    ) then
        alter table public.patients
            add constraint patients_app_user_id_fkey
            foreign key (app_user_id) references public.app_users(id) on delete cascade;
    end if;
end;
$$;

create unique index if not exists patients_app_user_id_unique
    on public.patients (app_user_id)
    where app_user_id is not null;

create or replace function public.register_firebase_patient(
    p_firebase_uid text, p_email text, p_full_name text, p_phone text, p_ic_number text
) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    selected_user public.app_users;
    selected_patient public.patients;
begin
    if nullif(trim(p_firebase_uid), '') is null or nullif(trim(p_email), '') is null then
        raise exception 'Firebase identity is required';
    end if;
    if p_ic_number !~ '^[0-9]{6}-[0-9]{2}-[0-9]{4}$' then
        raise exception 'Patient IC must use YYMMDD-SS-NNNN format';
    end if;

    insert into public.app_users (id, firebase_uid, email, full_name, phone, role)
    values (gen_random_uuid(), trim(p_firebase_uid), lower(trim(p_email)),
            trim(p_full_name), trim(p_phone), 'PATIENT')
    on conflict (firebase_uid) do update
        set email = excluded.email, full_name = excluded.full_name,
            phone = excluded.phone, updated_at = now()
    returning * into selected_user;

    if selected_user.role <> 'PATIENT' then
        raise exception 'This Firebase account is not a patient account';
    end if;

    insert into public.patients (app_user_id, ic_number)
    values (selected_user.id, trim(p_ic_number))
    on conflict (app_user_id) where app_user_id is not null do update
        set ic_number = excluded.ic_number, updated_at = now()
    returning * into selected_patient;

    return jsonb_build_object(
        'userId', selected_user.id, 'email', selected_user.email,
        'fullName', selected_user.full_name, 'phone', selected_user.phone,
        'role', selected_user.role, 'identityNumber', selected_patient.ic_number
    );
end;
$$;

create or replace function public.get_firebase_patient_profile(p_firebase_uid text)
returns jsonb
language sql security definer set search_path = '' stable as $$
    select jsonb_build_object(
        'userId', app_users.id, 'email', app_users.email,
        'fullName', app_users.full_name, 'phone', app_users.phone,
        'role', app_users.role, 'identityNumber', patients.ic_number
    )
    from public.app_users
    join public.patients on patients.app_user_id = app_users.id
    where app_users.firebase_uid = trim(p_firebase_uid)
      and app_users.is_active = true and app_users.role = 'PATIENT';
$$;

create or replace function public.update_firebase_patient_profile(
    p_firebase_uid text, p_full_name text, p_phone text
) returns jsonb
language plpgsql security definer set search_path = '' as $$
begin
    update public.app_users
    set full_name = trim(p_full_name), phone = trim(p_phone), updated_at = now()
    where firebase_uid = trim(p_firebase_uid)
      and is_active = true and role = 'PATIENT';
    if not found then raise exception 'Patient profile not found'; end if;
    return public.get_firebase_patient_profile(p_firebase_uid);
end;
$$;

revoke all on function public.register_firebase_patient(text, text, text, text, text) from public, anon, authenticated;
revoke all on function public.get_firebase_patient_profile(text) from public, anon, authenticated;
revoke all on function public.update_firebase_patient_profile(text, text, text) from public, anon, authenticated;
grant execute on function public.register_firebase_patient(text, text, text, text, text) to service_role;
grant execute on function public.get_firebase_patient_profile(text) to service_role;
grant execute on function public.update_firebase_patient_profile(text, text, text) to service_role;

revoke all on public.profiles, public.patients, public.ai_consultations,
    public.ai_consultation_messages, public.triage_results from anon, authenticated;

commit;
