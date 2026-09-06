import { PGlite } from '@electric-sql/pglite';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import { after, before, test } from 'node:test';

const database = new PGlite();
const patientId = '00000000-0000-0000-0000-000000000001';
const otherId = '00000000-0000-0000-0000-000000000002';
const clinicId = '00000000-0000-0000-0000-000000000003';

before(async () => {
  await database.exec(`
    create role anon;
    create role authenticated;
    create schema auth;
    create table auth.users (id uuid primary key, raw_user_meta_data jsonb);
    create function auth.uid() returns uuid language sql stable as
      $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
    grant usage on schema public, auth to anon, authenticated;
  `);
  await database.exec(await readFile(new URL('../migrations/20260905091724_identity_foundation.sql', import.meta.url), 'utf8'));
  const registrations = [
    [patientId, 'PATIENT', '070521-10-1234'],
    [otherId, 'PATIENT', '080101-14-5678'],
    [clinicId, 'CLINIC', 'TEST-ID'],
  ];
  for (const [userId, accountType, identityNumber] of registrations) {
    await database.query('insert into auth.users (id, raw_user_meta_data) values ($1, $2)', [userId, {
      account_type: accountType, full_name: 'Synthetic User', phone: '0123456789', identity_number: identityNumber,
      clinic_name: 'Synthetic Clinic', address: 'Test address', operating_hours: 'Mon-Fri',
      specialization: 'General', registration_number: 'TEST-LICENCE',
    }]);
  }
  await database.exec(await readFile(new URL('../migrations/20260905135938_patient_registration_and_chatbot.sql', import.meta.url), 'utf8'));

  const patient = (await database.query('select patient_id from public.patients where user_id = $1', [patientId])).rows[0];
  const consultation = (await database.query(
    "insert into public.ai_consultations (patient_id) values ($1) returning ai_consultation_id",
    [patient.patient_id],
  )).rows[0];
  await database.query(
    "insert into public.ai_consultation_messages (ai_consultation_id, sender_type, message_text, sequence_number) values ($1, 'PATIENT', 'I have a headache', 1), ($1, 'ASSISTANT', 'How long has it lasted?', 2)",
    [consultation.ai_consultation_id],
  );
  await database.query(
    "insert into public.triage_results (ai_consultation_id, symptom_summary, urgency_level, suggested_action) values ($1, 'Headache', 'LOW', 'Monitor symptoms')",
    [consultation.ai_consultation_id],
  );
});

after(async () => { await database.close(); });

async function asRole(role, userId, action) {
  await database.exec('begin');
  try {
    await database.exec(`set local role ${role}`);
    await database.query("select set_config('request.jwt.claim.sub', $1, true)", [userId]);
    await action();
  } finally {
    await database.exec('rollback');
  }
}

test('signup trigger creates profiles and pending clinic atomically', async () => {
  assert.equal((await database.query('select * from public.profiles')).rows.length, 3);
  const clinics = (await database.query('select * from public.clinics')).rows;
  assert.equal(clinics.length, 1);
  assert.equal(clinics[0].owner_id, clinicId);
  assert.equal(clinics[0].verification_status, 'PENDING');
});

test('patient records preserve a formatted IC including its leading zero', async () => {
  const rows = (await database.query('select user_id, ic_number from public.patients order by patient_id')).rows;
  assert.equal(rows.length, 2);
  assert.equal(rows[0].ic_number, '070521-10-1234');
});

test('new patient registration rejects malformed and duplicate IC values', async () => {
  const malformedId = '00000000-0000-0000-0000-000000000005';
  await assert.rejects(database.query('insert into auth.users (id, raw_user_meta_data) values ($1, $2)', [malformedId, {
    account_type: 'PATIENT', full_name: 'Malformed IC', phone: '0123456789', identity_number: '70521-10-1234',
  }]), /YYMMDD-SS-NNNN/);

  const duplicateId = '00000000-0000-0000-0000-000000000006';
  await assert.rejects(database.query('insert into auth.users (id, raw_user_meta_data) values ($1, $2)', [duplicateId, {
    account_type: 'PATIENT', full_name: 'Duplicate IC', phone: '0123456789', identity_number: '070521-10-1234',
  }]), /unique/);
});

test('patient can only read own profile', async () => {
  await asRole('authenticated', patientId, async () => {
    const rows = (await database.query('select * from public.profiles')).rows;
    assert.deepEqual(rows.map((row) => row.id), [patientId]);
    assert.equal((await database.query('select * from public.clinics')).rows.length, 0);
  });
});

test('patient reads only their own consultations, messages, and triage result', async () => {
  await asRole('authenticated', patientId, async () => {
    assert.equal((await database.query('select * from public.ai_consultations')).rows.length, 1);
    assert.equal((await database.query('select * from public.ai_consultation_messages')).rows.length, 2);
    assert.equal((await database.query('select * from public.triage_results')).rows.length, 1);
  });
  await asRole('authenticated', otherId, async () => {
    assert.equal((await database.query('select * from public.ai_consultations')).rows.length, 0);
    assert.equal((await database.query('select * from public.ai_consultation_messages')).rows.length, 0);
    assert.equal((await database.query('select * from public.triage_results')).rows.length, 0);
  });
});

test('patient can start own consultation but cannot create assistant messages', async () => {
  await asRole('authenticated', patientId, async () => {
    const ownPatient = (await database.query('select patient_id from public.patients')).rows[0];
    const consultation = (await database.query(
      'insert into public.ai_consultations (patient_id) values ($1) returning ai_consultation_id',
      [ownPatient.patient_id],
    )).rows[0];
    await database.query(
      "insert into public.ai_consultation_messages (ai_consultation_id, sender_type, message_text, sequence_number) values ($1, 'PATIENT', 'Test symptom', 1)",
      [consultation.ai_consultation_id],
    );
    await assert.rejects(database.query(
      "insert into public.ai_consultation_messages (ai_consultation_id, sender_type, message_text, sequence_number) values ($1, 'ASSISTANT', 'Spoofed reply', 2)",
      [consultation.ai_consultation_id],
    ), /row-level security/);
  });
});

test('patient can update own name but not another profile', async () => {
  await asRole('authenticated', patientId, async () => {
    await database.query('update public.profiles set full_name = $1 where id = $2', ['Changed Name', patientId]);
    assert.equal((await database.query('select full_name from public.profiles')).rows[0].full_name, 'Changed Name');
    const result = await database.query('update public.profiles set full_name = $1 where id = $2 returning id', ['Wrong Name', otherId]);
    assert.equal(result.rows.length, 0);
  });
});

test('account type cannot be changed by authenticated users', async () => {
  await asRole('authenticated', patientId, async () => {
    await assert.rejects(database.query("update public.profiles set account_type = 'CLINIC' where id = $1", [patientId]), /permission denied/);
  });
});

test('clinic can update hours but cannot approve itself', async () => {
  await asRole('authenticated', clinicId, async () => {
    await database.query("update public.clinics set operating_hours = '09:00-18:00'");
    assert.equal((await database.query('select operating_hours from public.clinics')).rows[0].operating_hours, '09:00-18:00');
    await assert.rejects(database.query("update public.clinics set verification_status = 'APPROVED'"), /permission denied/);
  });
});

test('anonymous users cannot read patient profiles', async () => {
  await asRole('anon', '', async () => {
    await assert.rejects(database.query('select * from public.profiles'), /permission denied/);
  });
});

test('invalid clinic registration rolls back auth and profile rows', async () => {
  const invalidId = '00000000-0000-0000-0000-000000000004';
  await assert.rejects(database.query('insert into auth.users (id, raw_user_meta_data) values ($1, $2)', [invalidId, {
    account_type: 'CLINIC', full_name: 'Test', phone: '0123456789', identity_number: 'TEST',
  }]), /null value/);
  assert.equal((await database.query('select * from auth.users where id = $1', [invalidId])).rows.length, 0);
  assert.equal((await database.query('select * from public.profiles where id = $1', [invalidId])).rows.length, 0);
});

test('changing editable signup metadata does not change persisted account type', async () => {
  await database.query("update auth.users set raw_user_meta_data = raw_user_meta_data || '{\"account_type\":\"CLINIC\"}' where id = $1", [patientId]);
  assert.equal((await database.query('select account_type from public.profiles where id = $1', [patientId])).rows[0].account_type, 'PATIENT');
});

test('registration trigger cannot be called by clients', async () => {
  await asRole('authenticated', patientId, async () => {
    await assert.rejects(database.query('select private.create_registration_profile()'), /permission denied/);
  });
});
