create table clinic_schedule_exceptions (
    id uuid primary key,
    clinic_id uuid not null references clinics(id) on delete cascade,
    exception_date date not null,
    is_open boolean not null,
    start_time time,
    end_time time,
    note varchar(200),
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint uq_clinic_schedule_exception unique (clinic_id, exception_date),
    constraint ck_clinic_schedule_exception_times check (
        (is_open = false and start_time is null and end_time is null)
        or (is_open = true and start_time is not null and end_time is not null and end_time > start_time)
    )
);

create index idx_clinic_schedule_exception_range
    on clinic_schedule_exceptions(clinic_id, exception_date);
