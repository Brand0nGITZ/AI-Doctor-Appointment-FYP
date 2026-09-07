# Administrator setup

The platform administrator is a separate Firebase account and must not be linked to `clinic_staff`.

1. Create the administrator in Firebase Authentication.
2. Copy its Firebase UID and email.
3. Insert the matching application identity in Supabase using a reviewed SQL change:

```sql
insert into public.app_users (
    id, firebase_uid, email, full_name, role, is_active, created_at, updated_at
) values (
    gen_random_uuid(), '<FIREBASE_UID>', '<ADMIN_EMAIL>', '<ADMIN_NAME>',
    'ADMINISTRATOR', true, now(), now()
);
```

Do not promote a clinic staff account. The backend rejects administrators that are linked to a clinic.

Admin clinic-review endpoints:

- `GET /api/v1/admin/clinic-applications?status=PENDING`
- `GET /api/v1/admin/clinic-applications/{clinicId}`
- `GET /api/v1/admin/clinic-applications/{clinicId}/credential`
- `PATCH /api/v1/admin/clinic-applications/{clinicId}/decision`

Decision body examples:

```json
{"decision":"VERIFIED"}
```

```json
{"decision":"REJECTED","rejectionReason":"The uploaded registration document is unreadable."}
```
