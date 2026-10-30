import { useEffect, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import { ClinicLayout } from './ClinicLayout'
import type { ApiErrorBody, DoctorAccount, MmcRegistrationType, MmcVerification } from './types'

const empty = {
  fullName: '', email: '', phone: '', registrationType: 'FULL' as MmcRegistrationType,
  registrationNumber: '', speciality: '',
}

const MALAYSIAN_MOBILE_PATTERN = String.raw`(?:\+?60|0)1\d(?:[ -]?\d){7,8}`
const MALAYSIAN_MOBILE_REGEX = /^(?:\+?60|0)1\d(?:[ -]?\d){7,8}$/
const SPECIALTIES = [
  'General Practice', 'Family Medicine', 'Internal Medicine', 'Paediatrics',
  'Obstetrics & Gynaecology', 'Dermatology', 'Cardiology', 'Orthopaedics', 'Psychiatry',
]

function verificationKey(form: typeof empty) {
  return `${form.fullName.trim().toLowerCase()}|${form.registrationType}|${form.registrationNumber.trim().toLowerCase()}`
}

function registrationLabel(type: MmcRegistrationType) {
  if (type === 'FULL') return 'Full Registration'
  if (type === 'PROVISIONAL') return 'Provisional Registration'
  return 'Temporary Practising Certificate (TPC)'
}

export function DoctorsPage() {
  const [doctors, setDoctors] = useState<DoctorAccount[]>([])
  const [form, setForm] = useState(empty)
  const [verification, setVerification] = useState<MmcVerification | null>(null)
  const [verifiedKey, setVerifiedKey] = useState('')
  const [created, setCreated] = useState<DoctorAccount | null>(null)
  const [visiblePasswords, setVisiblePasswords] = useState<Set<string>>(() => new Set())
  const [busy, setBusy] = useState(false)
  const [verifying, setVerifying] = useState(false)
  const [error, setError] = useState('')
  const [phoneTouched, setPhoneTouched] = useState(false)
  const phoneInvalid = form.phone.trim().length > 0 && !MALAYSIAN_MOBILE_REGEX.test(form.phone.trim())

  async function load() {
    try { setDoctors((await api.get<DoctorAccount[]>('/api/clinic/doctors')).data) }
    catch { setError('Unable to load doctor accounts.') }
  }
  useEffect(() => { void load() }, [])

  function updateForm<K extends keyof typeof empty>(field: K, value: (typeof empty)[K]) {
    setForm(current => ({ ...current, [field]: value }))
    if (field === 'fullName' || field === 'registrationType' || field === 'registrationNumber') {
      setVerification(null)
      setVerifiedKey('')
    }
  }

  async function verifyMmc() {
    setError(''); setCreated(null)
    if (!form.fullName.trim() || !form.registrationNumber.trim()) {
      setError('Enter the doctor’s registered name and MMC registration number first.')
      return
    }
    setVerifying(true)
    try {
      const result = (await api.post<MmcVerification>('/api/clinic/doctors/mmc-verification', {
        fullName: form.fullName,
        registrationType: form.registrationType,
        registrationNumber: form.registrationNumber,
      })).data
      setVerification(result)
      setVerifiedKey(result.verified ? verificationKey(form) : '')
    } catch (caught) {
      setVerification(null); setVerifiedKey('')
      setError(axios.isAxiosError<ApiErrorBody>(caught)
        ? caught.response?.data?.message || 'MMC verification could not be completed.'
        : 'MMC verification could not be completed.')
    } finally { setVerifying(false) }
  }

  async function submit(event: FormEvent) {
    event.preventDefault(); setError(''); setCreated(null)
    if (!verification?.verified || verifiedKey !== verificationKey(form)) {
      setError('Verify this doctor’s identity with MMC before creating the account.')
      return
    }
    setBusy(true)
    try {
      const response = await api.post<DoctorAccount>('/api/clinic/doctors', form)
      setCreated(response.data); setForm(empty); setVerification(null); setVerifiedKey(''); setPhoneTouched(false)
      setDoctors(current => [...current.filter(doctor => doctor.staffId !== response.data.staffId), response.data]
        .sort((left, right) => left.fullName.localeCompare(right.fullName)))
      localStorage.setItem('carelink-doctors-updated-at', String(Date.now()))
      window.dispatchEvent(new Event('carelink:doctors-updated'))
    } catch (caught) {
      setError(axios.isAxiosError<ApiErrorBody>(caught)
        ? caught.response?.data?.message || 'Doctor account creation failed.'
        : 'Doctor account creation failed.')
    } finally { setBusy(false) }
  }

  async function resetTemporaryPassword(doctor: DoctorAccount) {
    if (!window.confirm(`Generate a new temporary password for ${doctor.fullName}? Their previous password will stop working.`)) return
    setBusy(true); setError('')
    try {
      const updated = (await api.post<DoctorAccount>(`/api/clinic/doctors/${doctor.staffId}/temporary-password/reset`)).data
      setDoctors(current => current.map(item => item.staffId === updated.staffId ? updated : item))
      setVisiblePasswords(current => new Set(current).add(updated.staffId))
    } catch (caught) {
      setError(axios.isAxiosError<ApiErrorBody>(caught)
        ? caught.response?.data?.message || 'Temporary password reset failed.'
        : 'Temporary password reset failed.')
    } finally { setBusy(false) }
  }

  return <ClinicLayout><section className="slots-page doctors-page">
    <header className="slots-header"><div><h1>Doctor accounts</h1><p>Create a separate, MMC-verified dashboard login for every doctor.</p></div></header>
    {error && <div className="alert error">{error}</div>}
    {created?.temporaryPassword && <div className="temporary-password" role="status"><strong>Doctor account created</strong><p>The temporary password remains available below until {created.fullName} sets a private password.</p><button type="button" className="secondary" onClick={() => setCreated(null)}>Dismiss</button></div>}
    <div className="doctor-grid">
      <form className="doctor-form" onSubmit={submit}>
        <h2>Add doctor</h2>
        <p className="doctor-form-intro">Enter the identity exactly as it appears in the Malaysian Medical Register.</p>
        <label><span>Full registered name</span><input required maxLength={150} placeholder="E.G. DR NUR AISYAH BINTI AHMAD" value={form.fullName} onChange={event => updateForm('fullName', event.target.value.toUpperCase())} /></label>
        <label><span>MMC registration type</span><select required value={form.registrationType} onChange={event => updateForm('registrationType', event.target.value as MmcRegistrationType)}><option value="FULL">Full Registration</option><option value="PROVISIONAL">Provisional Registration</option><option value="TPC">Temporary Practising Certificate (TPC)</option></select></label>
        <label><span>MMC registration number</span><input required maxLength={100} placeholder="E.G. 31473" value={form.registrationNumber} onChange={event => updateForm('registrationNumber', event.target.value)} /></label>
        <button type="button" className="secondary mmc-verify-button" disabled={verifying || busy} onClick={() => void verifyMmc()}>{verifying ? 'Checking MMC…' : 'Verify with MMC'}</button>

        {verification && <section className={`mmc-verification-card ${verification.verified ? 'verified' : 'not-verified'}`} aria-live="polite">
          <strong>{verification.verified ? '✓ MMC identity verified' : verification.status === 'NAME_MISMATCH' ? 'Name does not match' : verification.status === 'NOT_FOUND' ? 'Registration not found' : 'MMC temporarily unavailable'}</strong>
          <p>{verification.message}</p>
          {verification.registeredName && <dl><div><dt>Official name</dt><dd>{verification.registeredName}</dd></div>{verification.qualification && <div><dt>Qualification</dt><dd>{verification.qualification}</dd></div>}{verification.graduatedFrom && <div><dt>Graduated from</dt><dd>{verification.graduatedFrom}</dd></div>}{verification.latestApcYear && <div><dt>Latest APC shown</dt><dd>{verification.latestApcYear}</dd></div>}{verification.principalPlaceOfPractice && <div><dt>Principal practice</dt><dd>{verification.principalPlaceOfPractice}</dd></div>}</dl>}
          <div className="mmc-verification-actions">{verification.status === 'NAME_MISMATCH' && verification.registeredName && <button type="button" className="text-button" onClick={() => updateForm('fullName', verification.registeredName || '')}>Use official name</button>}{verification.sourceUrl && <a href={verification.sourceUrl} target="_blank" rel="noreferrer">Open MMC record ↗</a>}{verification.status === 'UNAVAILABLE' && <a href="https://merits.mmc.gov.my/search" target="_blank" rel="noreferrer">Open MMC search ↗</a>}</div>
        </section>}

        <label><span>Email</span><input required type="email" placeholder="doctor@clinic.com" value={form.email} onChange={event => updateForm('email', event.target.value)} /></label>
        <label className={phoneTouched && phoneInvalid ? 'field-invalid' : undefined}><span>Malaysian mobile number</span><input className={phoneTouched && phoneInvalid ? 'invalid' : undefined} type="tel" inputMode="tel" maxLength={30} pattern={MALAYSIAN_MOBILE_PATTERN} aria-invalid={phoneTouched && phoneInvalid} aria-describedby="doctor-phone-help" title="Use a Malaysian mobile number such as +6012 345 6789 or 012-3456789." placeholder="E.G. +6012 345 6789" value={form.phone} onBlur={() => setPhoneTouched(true)} onInvalid={event => { event.currentTarget.setCustomValidity('Enter a valid Malaysian mobile number, for example +6012 345 6789.'); setPhoneTouched(true) }} onInput={event => event.currentTarget.setCustomValidity('')} onChange={event => updateForm('phone', event.target.value)} /><small id="doctor-phone-help" className={phoneTouched && phoneInvalid ? 'field-error' : undefined}>{phoneTouched && phoneInvalid ? 'Enter a valid Malaysian number, for example +6012 345 6789 or 012-3456789.' : 'Optional. Use +60 or 01 format.'}</small></label>
        <label><span>Specialty</span><select required value={form.speciality} onChange={event => updateForm('speciality', event.target.value)}><option value="" disabled>Select the doctor’s specialty</option>{SPECIALTIES.map(specialty => <option key={specialty} value={specialty}>{specialty}</option>)}</select></label>
        <button className="primary" disabled={busy || verifying || !verification?.verified}>{busy ? 'Creating account…' : 'Create doctor account'}</button>
        {!verification?.verified && <small className="mmc-required-note">MMC verification is required before account creation.</small>}
      </form>

      <section className="doctor-list"><h2>Clinic doctors</h2>{doctors.length === 0 ? <p>No doctor accounts yet.</p> : doctors.map(doctor => <article key={doctor.staffId}><div className="clinic-avatar">{doctor.fullName.charAt(0)}</div><div><strong>{doctor.fullName}</strong><span>{doctor.speciality} · {registrationLabel(doctor.registrationType)} {doctor.registrationNumber}</span><small>{doctor.email}</small><small className={doctor.mmcVerificationStatus === 'VERIFIED' ? 'mmc-list-verified' : 'mmc-list-legacy'}>{doctor.mmcVerificationStatus === 'VERIFIED' ? `✓ MMC verified${doctor.mmcLatestApcYear ? ` · APC ${doctor.mmcLatestApcYear}` : ''}` : 'Existing account · MMC verification not recorded'}</small>{doctor.mustChangePassword && doctor.temporaryPassword && <div className="saved-temporary-password"><code>{visiblePasswords.has(doctor.staffId) ? doctor.temporaryPassword : '••••••••••••••••'}</code><button type="button" onClick={() => setVisiblePasswords(current => { const next = new Set(current); next.has(doctor.staffId) ? next.delete(doctor.staffId) : next.add(doctor.staffId); return next })}>{visiblePasswords.has(doctor.staffId) ? 'Hide' : 'View temporary password'}</button></div>}{doctor.mustChangePassword && <button className="text-button reset-password-button" type="button" disabled={busy} onClick={() => void resetTemporaryPassword(doctor)}>{doctor.temporaryPassword ? 'Reset temporary password' : 'Generate recoverable temporary password'}</button>}</div><em>{doctor.mustChangePassword ? 'Password setup pending' : 'Active'}</em></article>)}</section>
    </div>
  </section></ClinicLayout>
}
