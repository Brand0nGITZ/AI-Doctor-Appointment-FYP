-- A patient registered at a clinic as a walk-in already has a patient record with their IC number but no login.
-- Signing up in the app with that IC used to fail on the unique IC number. Now the new account takes over that
-- record, so the patient sees their clinic visits, but only when the phone number given at sign-up matches the one a
-- clinic recorded for them: an IC number alone is not proof of who someone is.
-- Messages starting with "CareLink: " are shown to the patient (errcode PT409 makes PostgREST answer 409).
create or replace function public.register_firebase_patient(
    p_firebase_uid text, p_email text, p_full_name text, p_phone text, p_ic_number text
) returns jsonb
language plpgsql security definer set search_path = '' as $$
declare
    selected_user public.app_users;
    selected_patient public.patients;
    existing public.patients;
    wanted_phone text;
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

    select * into existing from public.patients where ic_number = trim(p_ic_number) for update;

    if found and existing.app_user_id is not null and existing.app_user_id <> selected_user.id then
        raise exception 'CareLink: This IC number is already registered to another CareLink account. Try logging in.'
            using errcode = 'PT409';
    elsif found and existing.app_user_id is null then
        -- "+60 12-345 6789", "012-3456789" and "60123456789" are the same number.
        wanted_phone := regexp_replace(regexp_replace(p_phone, '\D', '', 'g'), '^(60|0)', '');
        if not exists (
            select 1 from public.clinic_patients clinic_patient
            where (clinic_patient.patient_id = existing.patient_id or clinic_patient.ic_number = existing.ic_number)
              and regexp_replace(regexp_replace(clinic_patient.phone, '\D', '', 'g'), '^(60|0)', '') = wanted_phone
        ) then
            raise exception 'CareLink: This IC number was registered at a clinic with a different phone number. Sign up with the phone number you gave the clinic, or ask the clinic to update it first.'
                using errcode = 'PT409';
        end if;
        update public.patients set app_user_id = selected_user.id, updated_at = now()
        where patient_id = existing.patient_id
        returning * into selected_patient;
    elsif found then
        selected_patient := existing;
    else
        insert into public.patients (app_user_id, ic_number)
        values (selected_user.id, trim(p_ic_number))
        on conflict (app_user_id) where app_user_id is not null do update
            set ic_number = excluded.ic_number, updated_at = now()
        returning * into selected_patient;
    end if;

    return jsonb_build_object(
        'userId', selected_user.id, 'email', selected_user.email,
        'fullName', selected_user.full_name, 'phone', selected_user.phone,
        'role', selected_user.role, 'identityNumber', selected_patient.ic_number
    );
end;
$$;

revoke all on function public.register_firebase_patient(text, text, text, text, text) from public, anon, authenticated;
grant execute on function public.register_firebase_patient(text, text, text, text, text) to service_role;
