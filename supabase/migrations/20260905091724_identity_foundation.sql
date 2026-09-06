begin;

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

drop trigger if exists carelink_registration_created on auth.users;
drop function if exists private.create_registration_profile();

create table public.profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    account_type text not null check (account_type in ('PATIENT', 'CLINIC')),
    full_name text not null check (char_length(trim(full_name)) between 1 and 120),
    phone text not null check (char_length(trim(phone)) between 5 and 30),
    identity_number text not null check (char_length(trim(identity_number)) between 1 and 40),
    created_at timestamptz not null default now()
);

create table public.clinics (
    id uuid primary key default gen_random_uuid(),
    owner_id uuid not null unique references public.profiles(id) on delete cascade,
    name text not null check (char_length(trim(name)) between 1 and 160),
    address text not null check (char_length(trim(address)) between 1 and 500),
    operating_hours text not null check (char_length(trim(operating_hours)) between 1 and 500),
    specialization text not null check (char_length(trim(specialization)) between 1 and 160),
    registration_number text not null check (char_length(trim(registration_number)) between 1 and 100),
    verification_status text not null default 'PENDING'
        check (verification_status in ('PENDING', 'APPROVED', 'REJECTED')),
    created_at timestamptz not null default now()
);

alter table public.profiles enable row level security;
alter table public.clinics enable row level security;
revoke all on public.profiles, public.clinics from anon, authenticated;
grant select on public.profiles, public.clinics to authenticated;
grant update (full_name, phone) on public.profiles to authenticated;
grant update (operating_hours) on public.clinics to authenticated;

create policy profiles_read_own on public.profiles for select to authenticated
    using ((select auth.uid()) = id);
create policy profiles_update_own on public.profiles for update to authenticated
    using ((select auth.uid()) = id) with check ((select auth.uid()) = id);
create policy clinics_read_own on public.clinics for select to authenticated
    using ((select auth.uid()) = owner_id);
create policy clinics_update_own on public.clinics for update to authenticated
    using ((select auth.uid()) = owner_id) with check ((select auth.uid()) = owner_id);

create function private.create_registration_profile()
returns trigger language plpgsql security definer set search_path = '' as $$
declare
    requested_type text := new.raw_user_meta_data ->> 'account_type';
begin
    if requested_type is null or requested_type not in ('PATIENT', 'CLINIC') then
        raise exception 'Invalid registration account type';
    end if;
    insert into public.profiles (id, account_type, full_name, phone, identity_number)
    values (new.id, requested_type, trim(new.raw_user_meta_data ->> 'full_name'),
        trim(new.raw_user_meta_data ->> 'phone'), trim(new.raw_user_meta_data ->> 'identity_number'));
    if requested_type = 'CLINIC' then
        insert into public.clinics (owner_id, name, address, operating_hours, specialization, registration_number)
        values (new.id, trim(new.raw_user_meta_data ->> 'clinic_name'),
            trim(new.raw_user_meta_data ->> 'address'), trim(new.raw_user_meta_data ->> 'operating_hours'),
            trim(new.raw_user_meta_data ->> 'specialization'), trim(new.raw_user_meta_data ->> 'registration_number'));
    end if;
    return new;
end;
$$;
revoke all on function private.create_registration_profile() from public, anon, authenticated;
create trigger carelink_registration_created after insert on auth.users
    for each row execute function private.create_registration_profile();

commit;
