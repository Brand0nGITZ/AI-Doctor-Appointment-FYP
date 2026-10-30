import { useEffect, useMemo, useState, type ChangeEvent, type ReactNode } from 'react'
import { createUserWithEmailAndPassword } from 'firebase/auth'
import axios from 'axios'
import { Link, useNavigate } from 'react-router-dom'
import { api } from './api'
import { auth } from './firebase'
import { useAuth } from './AuthContext'
import { credentialError, PASSWORD_PATTERN, passwordsMatch } from './validation'
import type { ApiErrorBody } from './types'

const SPECIALITY_OPTIONS = [
  'General Practice', 'Paediatrics', "Women's Health", 'Dermatology', 'Cardiology',
  'ENT', 'Orthopaedics', 'Mental Health', 'Chronic Disease Management', 'Vaccination',
]

const MALAYSIA_STATES = [
  'Johor', 'Kedah', 'Kelantan', 'Kuala Lumpur', 'Labuan', 'Melaka', 'Negeri Sembilan',
  'Pahang', 'Penang', 'Perak', 'Perlis', 'Putrajaya', 'Sabah', 'Sarawak', 'Selangor', 'Terengganu',
]

const ADDRESS_SUGGESTIONS = [
  { label: '18 Jalan SS 2/55, Petaling Jaya, Selangor 47300', address: '18 Jalan SS 2/55', city: 'Petaling Jaya', state: 'Selangor', postcode: '47300' },
  { label: '12 Jalan Telawi 3, Bangsar, Kuala Lumpur 59100', address: '12 Jalan Telawi 3, Bangsar', city: 'Kuala Lumpur', state: 'Kuala Lumpur', postcode: '59100' },
  { label: '25 Jalan Burma, George Town, Penang 10050', address: '25 Jalan Burma', city: 'George Town', state: 'Penang', postcode: '10050' },
]

const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'] as const
type Day = typeof DAYS[number]
type Hours = Record<Day, { open: boolean; start: string; end: string }>

const defaultHours: Hours = {
  Monday: { open: true, start: '09:00', end: '18:00' },
  Tuesday: { open: true, start: '09:00', end: '18:00' },
  Wednesday: { open: true, start: '09:00', end: '18:00' },
  Thursday: { open: true, start: '09:00', end: '18:00' },
  Friday: { open: true, start: '09:00', end: '18:00' },
  Saturday: { open: true, start: '09:00', end: '13:00' },
  Sunday: { open: false, start: '09:00', end: '13:00' },
}

interface RegistrationForm {
  clinicName: string
  registrationNumber: string
  clinicEmail: string
  password: string
  confirmPassword: string
  phoneNumber: string
  addressSearch: string
  address: string
  city: string
  state: string
  postcode: string
  specialities: string[]
  description: string
}
type TextFieldKey = Exclude<keyof RegistrationForm, 'specialities'>

const emptyRegistration: RegistrationForm = {
  clinicName: '', registrationNumber: '', clinicEmail: '', password: '', confirmPassword: '',
  phoneNumber: '', addressSearch: '', address: '', city: '', state: '', postcode: '',
  specialities: [], description: '',
}

const DRAFT_KEY = 'carelink-clinic-registration-draft'

function Field({ label, error, helper, children, wide = false, required = false }: { label: string; error?: string; helper?: string; children: ReactNode; wide?: boolean; required?: boolean }) {
  return <label className={wide ? 'field wide' : 'field'}><span>{label}{required && <b className="required-mark" aria-label="required"> *</b>}</span>{children}{error ? <small className="field-error">{error}</small> : helper ? <small className="field-helper">{helper}</small> : null}</label>
}

function RegistrationShell({ step, children }: { step: number; children: ReactNode }) {
  const labels = ['Clinic details', 'Services & hours', 'Credentials', 'Review & submit']
  return <main className="registration-shell"><aside className="registration-sidebar"><Link to="/clinic/login" className="registration-brand">CareLink</Link><span>Clinic registration</span><ol>{labels.map((label, index) => {
    const number = index + 1
    const status = number < step ? 'Complete' : number === step ? 'Current' : 'Next'
    return <li key={label} className={number < step ? 'complete' : number === step ? 'current' : ''}><strong>{number < step ? '✓' : number}</strong><div><b>{label}</b><small>{status}</small></div></li>
  })}</ol></aside><section className="registration-content">{children}</section></main>
}

function CredentialUpload({ id, label, file, error, onChange }: { id: string; label: string; file?: File; error?: string; onChange: (file?: File) => void }) {
  return <div className="credential-group"><div className="credential-heading"><b>{label}</b><small>PDF, JPG or PNG · max 10 MB</small></div><label className={`credential-drop ${error ? 'invalid' : ''}`} htmlFor={id}><span className="credential-icon">↑</span><span><b>{file?.name || 'Choose a file to upload'}</b><small>{file ? `${(file.size / 1024 / 1024).toFixed(1)} MB · Uploaded` : 'Select a document from your device'}</small></span><em>{file ? 'Replace' : 'Browse'}</em><input id={id} type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={event => onChange(event.target.files?.[0])} /></label>{error && <small className="field-error">{error}</small>}</div>
}

function serializeHours(hours: Hours) {
  return DAYS.map(day => `${day}: ${hours[day].open ? `${hours[day].start}-${hours[day].end}` : 'Closed'}`).join('; ')
}

export function ClinicRegistrationPage() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState<RegistrationForm>(() => {
    try {
      const draft = localStorage.getItem(DRAFT_KEY)
      return draft ? { ...emptyRegistration, ...JSON.parse(draft) } : emptyRegistration
    } catch { return emptyRegistration }
  })
  const [hours, setHours] = useState<Hours>(defaultHours)
  const [step, setStep] = useState(1)
  const [businessRegistration, setBusinessRegistration] = useState<File>()
  const [practiceLicence, setPracticeLicence] = useState<File>()
  const [confirmed, setConfirmed] = useState(false)
  const [acceptedPolicies, setAcceptedPolicies] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirmPassword, setShowConfirmPassword] = useState(false)
  const [busy, setBusy] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [banner, setBanner] = useState('')
  const matchedAddress = useMemo(() => ADDRESS_SUGGESTIONS.find(option => option.label === form.addressSearch), [form.addressSearch])

  useEffect(() => { if (user?.email) setForm(current => ({ ...current, clinicEmail: current.clinicEmail || user.email || '' })) }, [user])

  function setField(key: TextFieldKey) {
    return (event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
      setForm(current => ({ ...current, [key]: event.target.value }))
      setErrors(current => ({ ...current, [key]: '' }))
    }
  }

  function matchAddress(value: string) {
    const match = ADDRESS_SUGGESTIONS.find(option => option.label === value)
    setForm(current => match ? { ...current, addressSearch: value, address: match.address, city: match.city, state: match.state, postcode: match.postcode } : { ...current, addressSearch: value, address: value })
    setErrors(current => ({ ...current, address: '', city: '', state: '', postcode: '' }))
  }

  function validateDetails() {
    const next: Record<string, string> = {}
    for (const key of ['clinicName', 'registrationNumber', 'clinicEmail', 'phoneNumber', 'address', 'city', 'state', 'postcode'] as const) if (!form[key].trim()) next[key] = 'This field is required.'
    if (!/^\S+@\S+\.\S+$/.test(form.clinicEmail)) next.clinicEmail = 'Enter a valid email address.'
    if (!/^\+?60[\d\s-]{8,16}$/.test(form.phoneNumber)) next.phoneNumber = 'Use a valid Malaysian phone number beginning with +60.'
    if (!/^\d{5}$/.test(form.postcode)) next.postcode = 'Enter a 5-digit Malaysian postcode.'
    if (!user && !PASSWORD_PATTERN.test(form.password)) next.password = 'Use 8+ characters with uppercase, lowercase, and a number.'
    if (!user && !passwordsMatch(form.password, form.confirmPassword)) next.confirmPassword = 'Passwords do not match.'
    setErrors(next)
    return Object.keys(next).length === 0
  }

  function validateServices() {
    const next: Record<string, string> = {}
    if (form.specialities.length === 0) next.specialities = 'Select at least one speciality.'
    const openDays = DAYS.filter(day => hours[day].open)
    if (openDays.length === 0) next.operatingHours = 'Set operating hours for at least one day.'
    if (openDays.some(day => hours[day].start >= hours[day].end)) next.operatingHours = 'Closing time must be later than opening time.'
    setErrors(next)
    return Object.keys(next).length === 0
  }

  function validateCredentials() {
    const next: Record<string, string> = {}
    const businessError = credentialError(businessRegistration)
    const licenceError = credentialError(practiceLicence)
    if (businessError) next.businessRegistration = businessError
    if (licenceError) next.practiceLicence = licenceError
    setErrors(next)
    return Object.keys(next).length === 0
  }

  function nextStep() {
    const valid = step === 1 ? validateDetails() : step === 2 ? validateServices() : validateCredentials()
    if (valid) { setErrors({}); setStep(current => current + 1); window.scrollTo({ top: 0, behavior: 'smooth' }) }
  }

  function saveDraft() {
    localStorage.setItem(DRAFT_KEY, JSON.stringify(form))
    navigate('/clinic/login')
  }

  function toggleSpeciality(speciality: string) {
    setForm(current => ({ ...current, specialities: current.specialities.includes(speciality) ? current.specialities.filter(item => item !== speciality) : [...current.specialities, speciality] }))
    setErrors(current => ({ ...current, specialities: '' }))
  }

  function updateHours(day: Day, update: Partial<Hours[Day]>) {
    setHours(current => ({ ...current, [day]: { ...current[day], ...update } }))
    setErrors(current => ({ ...current, operatingHours: '' }))
  }

  function applyWeekdays() {
    const monday = hours.Monday
    setHours(current => ({ ...current, Monday: { ...monday }, Tuesday: { ...monday }, Wednesday: { ...monday }, Thursday: { ...monday }, Friday: { ...monday } }))
  }

  async function submit() {
    if (!confirmed || !acceptedPolicies) {
      setErrors({ confirmed: !confirmed ? 'Confirm that the information matches the uploaded documents.' : '', policies: !acceptedPolicies ? 'You must agree to the Terms of Use and Privacy Notice.' : '' })
      return
    }
    if (!businessRegistration || !practiceLicence) { setStep(3); validateCredentials(); return }
    setBusy(true); setBanner('')
    try {
      let activeUser = user
      if (!activeUser) activeUser = (await createUserWithEmailAndPassword(auth, form.clinicEmail, form.password)).user
      else if (activeUser.email !== form.clinicEmail) throw new Error('signed-in-email-mismatch')
      await activeUser.getIdToken(true)
      const payload = {
        clinicName: form.clinicName, registrationNumber: form.registrationNumber, clinicEmail: form.clinicEmail,
        phoneNumber: form.phoneNumber, address: form.address, city: form.city, state: form.state,
        postcode: form.postcode, specialities: form.specialities, description: form.description,
        operatingHours: serializeHours(hours),
      }
      const body = new FormData()
      body.append('data', new Blob([JSON.stringify(payload)], { type: 'application/json' }))
      body.append('businessRegistration', businessRegistration)
      body.append('practiceLicence', practiceLicence)
      await api.post('/api/clinic-registration', body)
      localStorage.removeItem(DRAFT_KEY)
      await logout()
      navigate('/clinic/login', { replace: true, state: { registrationSubmitted: true } })
    } catch (caught) {
      const response = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data : undefined
      if (response?.validationErrors) setErrors(response.validationErrors)
      setBanner(response?.message || (auth.currentUser ? 'Your Firebase account is ready, but clinic setup did not finish. Submit the form again.' : 'Registration could not be completed. Please try again.'))
    } finally { setBusy(false) }
  }

  const subtitles = ['Identify your clinic', 'Standardize services and availability', 'Upload verification credentials', 'Confirm standardized details']

  return <RegistrationShell step={step}><header className="registration-page-header"><h1>Register clinic</h1><p>Step {step} of 4 · {subtitles[step - 1]}</p></header>{banner && <div className="alert error" role="alert">{banner}</div>}
    {step === 1 && <section className="registration-card clinic-details-card"><div className="registration-card-heading"><h2>Clinic details</h2><p>Use official registration details. Structured fields reduce verification delays.</p></div><form className="registration-form" onSubmit={event => { event.preventDefault(); nextStep() }}>
      <p className="required-note"><span>*</span> Compulsory field</p>
      <Field label="Clinic name" error={errors.clinicName} required><input required value={form.clinicName} onChange={setField('clinicName')} autoComplete="organization" /></Field>
      <Field label="SSM / registration number" error={errors.registrationNumber} required><input required value={form.registrationNumber} onChange={setField('registrationNumber')} /></Field>
      <Field label="Clinic email" error={errors.clinicEmail} required><input required type="email" value={form.clinicEmail} onChange={setField('clinicEmail')} disabled={Boolean(user)} autoComplete="email" /></Field>
      <Field label="Contact number" error={errors.phoneNumber} required><input required value={form.phoneNumber} onChange={setField('phoneNumber')} placeholder="+60 3-7788 2211" autoComplete="tel" /></Field>
      {!user && <><Field label="Password" error={errors.password} helper="Minimum 8 characters with uppercase, lowercase and a number." required><div className="password-field"><input required type={showPassword ? 'text' : 'password'} value={form.password} onChange={setField('password')} autoComplete="new-password" /><button type="button" onClick={() => setShowPassword(current => !current)} aria-label={showPassword ? 'Hide password' : 'Show password'}>{showPassword ? 'Hide' : 'Show'}</button></div></Field><Field label="Confirm password" error={errors.confirmPassword} required><div className="password-field"><input required type={showConfirmPassword ? 'text' : 'password'} value={form.confirmPassword} onChange={setField('confirmPassword')} autoComplete="new-password" /><button type="button" onClick={() => setShowConfirmPassword(current => !current)} aria-label={showConfirmPassword ? 'Hide confirmation password' : 'Show confirmation password'}>{showConfirmPassword ? 'Hide' : 'Show'}</button></div></Field></>}
      <Field label="Search registered address" error={errors.address} helper="Choose a suggestion when available; the structured fields remain editable." wide required><input required list="clinic-addresses" value={form.addressSearch} onChange={event => matchAddress(event.target.value)} placeholder="Start typing the full clinic address" autoComplete="street-address" /><datalist id="clinic-addresses">{ADDRESS_SUGGESTIONS.map(option => <option key={option.label} value={option.label} />)}</datalist></Field>
      {matchedAddress && <div className="address-match wide"><b>Address matched</b><span>{matchedAddress.label}</span></div>}
      <Field label="Address line" error={errors.address} wide required><input required value={form.address} onChange={setField('address')} /></Field>
      <Field label="City" error={errors.city} required><input required value={form.city} onChange={setField('city')} /></Field>
      <Field label="State" error={errors.state} required><select required value={form.state} onChange={setField('state')}><option value="">Select state</option>{MALAYSIA_STATES.map(state => <option key={state}>{state}</option>)}</select></Field>
      <Field label="Postcode" error={errors.postcode} required><input required value={form.postcode} onChange={setField('postcode')} inputMode="numeric" maxLength={5} /></Field>
      <Field label="Clinic description (optional)" wide><textarea value={form.description} onChange={setField('description')} maxLength={2000} /></Field>
    </form></section>}
    {step === 2 && <section className="registration-card services-card"><div className="registration-card-heading"><h2>Services and operating hours</h2><p>Choose from approved options so patients can filter clinics reliably.</p></div><div className="speciality-picker"><b>Specialities offered</b><div className="speciality-chips">{form.specialities.map(item => <button type="button" key={item} onClick={() => toggleSpeciality(item)}>{item}<span>×</span></button>)}<select aria-label="Add speciality" value="" onChange={event => event.target.value && toggleSpeciality(event.target.value)}><option value="">Select specialities</option>{SPECIALITY_OPTIONS.filter(option => !form.specialities.includes(option)).map(option => <option key={option}>{option}</option>)}</select></div>{errors.specialities && <small className="field-error">{errors.specialities}</small>}</div><div className="hours-heading"><b>Operating hours</b><button type="button" className="secondary compact-button" onClick={applyWeekdays}>Apply Mon–Fri</button></div><div className="hours-table">{DAYS.map(day => <div className="hours-row" key={day}><b>{day}</b><label className="availability-toggle"><input type="checkbox" checked={hours[day].open} onChange={event => updateHours(day, { open: event.target.checked })} /><span>{hours[day].open ? 'Open' : 'Closed'}</span></label>{hours[day].open ? <><select aria-label={`${day} opening time`} value={hours[day].start} onChange={event => updateHours(day, { start: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select><span>to</span><select aria-label={`${day} closing time`} value={hours[day].end} onChange={event => updateHours(day, { end: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select></> : <span className="closed-copy">No appointments</span>}</div>)}</div>{errors.operatingHours && <small className="field-error">{errors.operatingHours}</small>}</section>}
    {step === 3 && <section className="registration-card credentials-card"><div className="registration-card-heading"><h2>Clinic credentials</h2><p>Documents are reviewed by an administrator before account access is enabled.</p></div><CredentialUpload id="business-registration" label="Business registration certificate" file={businessRegistration} error={errors.businessRegistration} onChange={file => { setBusinessRegistration(file); setErrors(current => ({ ...current, businessRegistration: '' })) }} /><CredentialUpload id="practice-licence" label="Medical practice licence" file={practiceLicence} error={errors.practiceLicence} onChange={file => { setPracticeLicence(file); setErrors(current => ({ ...current, practiceLicence: '' })) }} /><div className="credential-warning">Missing or unreadable files will be highlighted before submission.</div></section>}
    {step === 4 && <form onSubmit={event => { event.preventDefault(); void submit() }}><section className="registration-card final-review-card"><div className="registration-card-heading"><h2>Review and submit</h2><p>Confirm the generated summary before sending it for administrator verification.</p></div><ReviewSection title="Clinic details" onEdit={() => setStep(1)}><p>{form.clinicName} · {form.registrationNumber}</p><p>{form.phoneNumber} · {form.clinicEmail}</p><p>{form.address}, {form.city}, {form.state} {form.postcode}</p></ReviewSection><ReviewSection title="Services and hours" onEdit={() => setStep(2)}><p>{form.specialities.join(' · ')}</p><p>{serializeHours(hours)}</p></ReviewSection><ReviewSection title="Verification documents" onEdit={() => setStep(3)}><p>Business registration certificate · {businessRegistration?.name}</p><p>Medical practice licence · {practiceLicence?.name}</p></ReviewSection><div className="address-match"><b>Ready for verification</b><span>The administrator will review the standardized details and uploaded credentials.</span></div><label className="final-confirm"><input type="checkbox" checked={confirmed} onChange={event => { setConfirmed(event.target.checked); setErrors(current => ({ ...current, confirmed: '' })) }} />I confirm the information is accurate and matches the uploaded documents. *</label>{errors.confirmed && <small className="field-error">{errors.confirmed}</small>}<label className="final-confirm"><input type="checkbox" checked={acceptedPolicies} onChange={event => { setAcceptedPolicies(event.target.checked); setErrors(current => ({ ...current, policies: '' })) }} />I agree to the CareLink Terms of Use and Privacy Notice. *</label>{errors.policies && <small className="field-error">{errors.policies}</small>}</section></form>}
    <div className="registration-footer">{step === 1 ? <button className="secondary" type="button" onClick={saveDraft}>Save & exit</button> : <button className="secondary" type="button" onClick={() => setStep(current => current - 1)}>Back</button>}{step < 4 ? <button className="primary" type="button" onClick={nextStep}>Continue</button> : <button className="primary" type="button" disabled={busy} onClick={() => void submit()}>{busy ? 'Submitting securely…' : 'Submit'}</button>}</div>
  </RegistrationShell>
}

function ReviewSection({ title, onEdit, children }: { title: string; onEdit: () => void; children: ReactNode }) {
  return <section className="review-summary"><header><b>{title}</b><button type="button" onClick={onEdit}>Edit</button></header>{children}</section>
}

function timeOptions() {
  return Array.from({ length: 29 }, (_, index) => {
    const minutes = 7 * 60 + index * 30
    return `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`
  })
}
