import { useEffect, useMemo, useState, type ChangeEvent, type ReactNode } from 'react'
import { createUserWithEmailAndPassword, deleteUser, type User } from 'firebase/auth'
import axios from 'axios'
import { Link, useNavigate } from 'react-router-dom'
import { api } from './api'
import { auth } from './firebase'
import { useAuth } from './AuthContext'
import { credentialError, PASSWORD_PATTERN, passwordsMatch } from './validation'
import type { ApiErrorBody, SsmExtraction } from './types'
import { DAYS, dayProblem, hoursProblem, serializeBreaks, serializeHours, timeOptions, type Day, type Hours } from './scheduleHours'
import { LunchPicker } from './LunchPicker'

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

const weekday = { open: true, start: '09:00', end: '18:00', lunch: true, lunchStart: '13:00', lunchEnd: '14:00' }
/** Same rules as the clinic profile: weekdays with a lunch break, a short Saturday, closed on Sunday. */
const defaultHours: Hours = {
  Monday: { ...weekday }, Tuesday: { ...weekday }, Wednesday: { ...weekday }, Thursday: { ...weekday }, Friday: { ...weekday },
  Saturday: { open: true, start: '09:00', end: '13:00', lunch: false, lunchStart: '13:00', lunchEnd: '14:00' },
  Sunday: { open: false, start: '09:00', end: '13:00', lunch: false, lunchStart: '13:00', lunchEnd: '14:00' },
}

/** "2027-03-11" -> "11 Mar 2027" */
function displayDate(iso: string) {
  const date = new Date(`${iso}T00:00:00`)
  return Number.isNaN(date.getTime()) ? iso : new Intl.DateTimeFormat('en-MY', { dateStyle: 'medium' }).format(date)
}

function isExpired(iso: string) {
  return Boolean(iso) && iso < new Date().toLocaleDateString('en-CA')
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
  ownerName: string
  ownerEmail: string
  ownerPhone: string
  /** The SSM business expiry date (yyyy-mm-dd) read from the SSM document. Empty for a company, which has none. */
  ssmExpiryDate: string
}
type TextFieldKey = Exclude<keyof RegistrationForm, 'specialities'>

const emptyRegistration: RegistrationForm = {
  clinicName: '', registrationNumber: '', clinicEmail: '', password: '', confirmPassword: '',
  phoneNumber: '', addressSearch: '', address: '', city: '', state: '', postcode: '',
  specialities: [], description: '', ownerName: '', ownerEmail: '', ownerPhone: '', ssmExpiryDate: '',
}

/** "KLINIK AMY FAMILY SDN. BHD." -> "Klinik Amy Family Sdn. Bhd." */
function titleCase(value: string) {
  return value.toLowerCase().replace(/(^|[\s(/-])([a-z])/g, (_, before: string, letter: string) => before + letter.toUpperCase())
}

const STATE_NAMES = new Set(MALAYSIA_STATES)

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
  const [ssmReading, setSsmReading] = useState(false)
  const [ssmMessage, setSsmMessage] = useState<{ tone: 'success' | 'error'; text: string } | null>(null)
  const [autoFilled, setAutoFilled] = useState<Set<string>>(new Set())
  const matchedAddress = useMemo(() => ADDRESS_SUGGESTIONS.find(option => option.label === form.addressSearch), [form.addressSearch])

  useEffect(() => { if (user?.email) setForm(current => ({ ...current, clinicEmail: current.clinicEmail || user.email || '' })) }, [user])

  function setField(key: TextFieldKey) {
    return (event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
      setForm(current => ({ ...current, [key]: event.target.value }))
      setErrors(current => ({ ...current, [key]: '' }))
      setAutoFilled(current => { if (!current.has(key)) return current; const next = new Set(current); next.delete(key); return next })
    }
  }

  /** Reads the SSM document and fills in the fields it could read. The file is also used as the step 3 upload. */
  async function readSsm(file?: File) {
    if (!file) return
    const problem = credentialError(file)
    if (problem) { setSsmMessage({ tone: 'error', text: problem }); return }
    setBusinessRegistration(file); setSsmReading(true); setSsmMessage(null)
    try {
      const body = new FormData()
      body.append('file', file)
      const { data } = await api.post<SsmExtraction>('/api/clinic-registration/ssm-extract', body, { timeout: 180000 })
      const updates: Partial<RegistrationForm> = {}
      if (data.registrationNumber || data.oldRegistrationNumber) updates.registrationNumber = data.registrationNumber || data.oldRegistrationNumber || ''
      if (data.entityName) updates.clinicName = titleCase(data.entityName)
      if (data.address) { updates.address = titleCase(data.address); updates.addressSearch = updates.address }
      if (data.city) updates.city = titleCase(data.city)
      if (data.state && STATE_NAMES.has(data.state)) updates.state = data.state
      if (data.postcode) updates.postcode = data.postcode
      if (data.ownerName) updates.ownerName = titleCase(data.ownerName)
      if (data.expiryDate) updates.ssmExpiryDate = data.expiryDate
      setForm(current => ({ ...current, ...updates }))
      setAutoFilled(new Set(Object.keys(updates).filter(key => key !== 'addressSearch')))
      setErrors(current => { const next = { ...current }; Object.keys(updates).forEach(key => { next[key] = '' }); return next })
      const filled = Object.keys(updates).filter(key => key !== 'addressSearch').length
      setSsmMessage(data.expiryDate && isExpired(data.expiryDate)
        ? { tone: 'error', text: `This SSM registration expired on ${displayDate(data.expiryDate)}. An application with an expired registration is rejected. Renew it with SSM and upload the new business profile.` }
        : filled
        ? { tone: 'success', text: `${data.message} ${filled} field${filled === 1 ? '' : 's'} filled in and marked below.` }
        : { tone: 'error', text: data.message })
    } catch (caught) {
      const message = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message : undefined
      setSsmMessage({ tone: 'error', text: message || 'The SSM document could not be read. Fill in the details yourself.' })
    } finally { setSsmReading(false) }
  }

  const fromSsm = (key: string) => autoFilled.has(key) ? 'Filled in from your SSM document. Check it.' : undefined

  function matchAddress(value: string) {
    const match = ADDRESS_SUGGESTIONS.find(option => option.label === value)
    setForm(current => match ? { ...current, addressSearch: value, address: match.address, city: match.city, state: match.state, postcode: match.postcode } : { ...current, addressSearch: value, address: value })
    setErrors(current => ({ ...current, address: '', city: '', state: '', postcode: '' }))
  }

  function validateDetails() {
    const next: Record<string, string> = {}
    for (const key of ['clinicName', 'registrationNumber', 'clinicEmail', 'phoneNumber', 'address', 'city', 'state', 'postcode', 'ownerName', 'ownerEmail', 'ownerPhone'] as const) if (!form[key].trim()) next[key] = 'This field is required.'
    if (!/^\S+@\S+\.\S+$/.test(form.clinicEmail)) next.clinicEmail = 'Enter a valid email address.'
    if (form.ownerEmail.trim() && !/^\S+@\S+\.\S+$/.test(form.ownerEmail)) next.ownerEmail = 'Enter a valid email address.'
    if (form.ownerPhone.trim() && !/^\+?60[\d\s-]{8,16}$/.test(form.ownerPhone)) next.ownerPhone = 'Use a valid Malaysian phone number beginning with +60.'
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
    const hoursIssue = hoursProblem(hours)
    if (hoursIssue) next.operatingHours = hoursIssue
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
    let createdUser: User | undefined
    try {
      let activeUser = user
      if (!activeUser) activeUser = createdUser = (await createUserWithEmailAndPassword(auth, form.clinicEmail, form.password)).user
      else if (activeUser.email !== form.clinicEmail) throw new Error('signed-in-email-mismatch')
      await activeUser.getIdToken(true)
      const payload = {
        clinicName: form.clinicName, registrationNumber: form.registrationNumber, clinicEmail: form.clinicEmail,
        phoneNumber: form.phoneNumber, address: form.address, city: form.city, state: form.state,
        postcode: form.postcode, specialities: form.specialities, description: form.description,
        operatingHours: serializeHours(hours), breakHours: serializeBreaks(hours),
        ownerName: form.ownerName, ownerEmail: form.ownerEmail, ownerPhone: form.ownerPhone,
        ssmExpiryDate: form.ssmExpiryDate || null,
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
      // Remove the login made by this submit, so a refused registration leaves no account without a clinic.
      if (createdUser) await deleteUser(createdUser).catch(() => undefined)
      if (response?.validationErrors) setErrors(response.validationErrors)
      setBanner(response?.message || (auth.currentUser ? 'Your Firebase account is ready, but clinic setup did not finish. Submit the form again.' : 'Registration could not be completed. Please try again.'))
    } finally { setBusy(false) }
  }

  const subtitles = ['Identify your clinic', 'Standardize services and availability', 'Upload verification credentials', 'Confirm standardized details']

  return <RegistrationShell step={step}><header className="registration-page-header"><h1>Register clinic</h1><p>Step {step} of 4 · {subtitles[step - 1]}</p></header>{banner && <div className="alert error" role="alert">{banner}</div>}
    {step === 1 && <section className="registration-card clinic-details-card"><div className="registration-card-heading"><h2>Clinic details</h2><p>Use official registration details. Structured fields reduce verification delays.</p></div><form className="registration-form" onSubmit={event => { event.preventDefault(); nextStep() }}>
      <div className="ssm-reader wide">
        <div><b>Start with your SSM business profile</b><small>Upload the SSM e-Info business profile (PDF, JPG or PNG). CareLink reads the clinic name, SSM number, address, owner and business expiry date and fills them in for you. It is also used as your business registration document in step 3.</small></div>
        <label className={`secondary ssm-reader-button ${ssmReading ? 'busy' : ''}`}>{ssmReading ? 'Reading document…' : businessRegistration ? 'Read another file' : 'Upload SSM document'}<input type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" disabled={ssmReading} onChange={event => { void readSsm(event.target.files?.[0]); event.target.value = '' }} /></label>
        {businessRegistration && !ssmReading ? <span className="ssm-reader-file">{businessRegistration.name}</span> : null}
        {ssmMessage ? <p className={`ssm-reader-message ${ssmMessage.tone}`} role="status">{ssmMessage.text}</p> : null}
      </div>
      <p className="required-note"><span>*</span> Compulsory field</p>
      <Field label="Clinic name" error={errors.clinicName} helper={fromSsm('clinicName')} required><input className={autoFilled.has('clinicName') ? 'auto-filled' : ''} required value={form.clinicName} onChange={setField('clinicName')} autoComplete="organization" /></Field>
      <Field label="SSM registration number" error={errors.registrationNumber} helper={fromSsm('registrationNumber') || 'The 12-digit number, e.g. 202101012345, or the old format such as 1412345-A.'} required><input className={autoFilled.has('registrationNumber') ? 'auto-filled' : ''} required value={form.registrationNumber} onChange={setField('registrationNumber')} /></Field>
      <Field label="SSM business expiry date" error={errors.ssmExpiryDate} helper={form.ssmExpiryDate && isExpired(form.ssmExpiryDate) ? `Expired on ${displayDate(form.ssmExpiryDate)}. This application will be rejected.` : fromSsm('ssmExpiryDate') || 'Filled in from the SSM business profile. Leave empty for a Sdn. Bhd. company, which has no expiry.'}><input className={`${autoFilled.has('ssmExpiryDate') ? 'auto-filled' : ''} ${form.ssmExpiryDate && isExpired(form.ssmExpiryDate) ? 'invalid' : ''}`} type="date" value={form.ssmExpiryDate} onChange={setField('ssmExpiryDate')} /></Field>
      <Field label="Clinic email" error={errors.clinicEmail} helper="Used to sign in to CareLink and shown to patients as the clinic's contact email." required><input required type="email" value={form.clinicEmail} onChange={setField('clinicEmail')} disabled={Boolean(user)} autoComplete="email" /></Field>
      <Field label="Contact number" error={errors.phoneNumber} required><input required value={form.phoneNumber} onChange={setField('phoneNumber')} placeholder="+60 3-7788 2211" autoComplete="tel" /></Field>
      {!user && <><Field label="Password" error={errors.password} helper="Minimum 8 characters with uppercase, lowercase and a number." required><div className="password-field"><input required type={showPassword ? 'text' : 'password'} value={form.password} onChange={setField('password')} autoComplete="new-password" /><button type="button" onClick={() => setShowPassword(current => !current)} aria-label={showPassword ? 'Hide password' : 'Show password'}>{showPassword ? 'Hide' : 'Show'}</button></div></Field><Field label="Confirm password" error={errors.confirmPassword} required><div className="password-field"><input required type={showConfirmPassword ? 'text' : 'password'} value={form.confirmPassword} onChange={setField('confirmPassword')} autoComplete="new-password" /><button type="button" onClick={() => setShowConfirmPassword(current => !current)} aria-label={showConfirmPassword ? 'Hide confirmation password' : 'Show confirmation password'}>{showConfirmPassword ? 'Hide' : 'Show'}</button></div></Field></>}
      <Field label="Search registered address" error={errors.address} helper="Choose a suggestion when available; the structured fields remain editable." wide required><input required list="clinic-addresses" value={form.addressSearch} onChange={event => matchAddress(event.target.value)} placeholder="Start typing the full clinic address" autoComplete="street-address" /><datalist id="clinic-addresses">{ADDRESS_SUGGESTIONS.map(option => <option key={option.label} value={option.label} />)}</datalist></Field>
      {matchedAddress && <div className="address-match wide"><b>Address matched</b><span>{matchedAddress.label}</span></div>}
      <Field label="Address line" error={errors.address} helper={fromSsm('address')} wide required><input className={autoFilled.has('address') ? 'auto-filled' : ''} required value={form.address} onChange={setField('address')} /></Field>
      <Field label="City" error={errors.city} helper={fromSsm('city')} required><input className={autoFilled.has('city') ? 'auto-filled' : ''} required value={form.city} onChange={setField('city')} /></Field>
      <Field label="State" error={errors.state} helper={fromSsm('state')} required><select className={autoFilled.has('state') ? 'auto-filled' : ''} required value={form.state} onChange={setField('state')}><option value="">Select state</option>{MALAYSIA_STATES.map(state => <option key={state}>{state}</option>)}</select></Field>
      <Field label="Postcode" error={errors.postcode} helper={fromSsm('postcode')} required><input className={autoFilled.has('postcode') ? 'auto-filled' : ''} required value={form.postcode} onChange={setField('postcode')} inputMode="numeric" maxLength={5} /></Field>
      <Field label="Clinic description (optional)" wide><textarea value={form.description} onChange={setField('description')} maxLength={2000} /></Field>
      <div className="form-section-heading wide"><b>Owner or person in charge</b><small>CareLink contacts this person about the registration and emails them every status update.</small></div>
      <Field label="Full name" error={errors.ownerName} helper={fromSsm('ownerName') || 'As shown on their IC.'} required><input className={autoFilled.has('ownerName') ? 'auto-filled' : ''} required value={form.ownerName} onChange={setField('ownerName')} autoComplete="name" /></Field>
      <Field label="Owner email" error={errors.ownerEmail} helper="The approval or rejection email is sent here and to the clinic email." required><input required type="email" value={form.ownerEmail} onChange={setField('ownerEmail')} autoComplete="email" /></Field>
      <Field label="Mobile number" error={errors.ownerPhone} required><input required value={form.ownerPhone} onChange={setField('ownerPhone')} placeholder="+60 12-345 6789" autoComplete="tel" /></Field>
    </form></section>}
    {step === 2 && <section className="registration-card services-card"><div className="registration-card-heading"><h2>Services and operating hours</h2><p>Choose from approved options so patients can filter clinics reliably.</p></div><div className="speciality-picker"><b>Specialities offered</b><div className="speciality-chips">{form.specialities.map(item => <button type="button" key={item} onClick={() => toggleSpeciality(item)}>{item}<span>×</span></button>)}<select aria-label="Add speciality" value="" onChange={event => event.target.value && toggleSpeciality(event.target.value)}><option value="">Select specialities</option>{SPECIALITY_OPTIONS.filter(option => !form.specialities.includes(option)).map(option => <option key={option}>{option}</option>)}</select></div>{errors.specialities && <small className="field-error">{errors.specialities}</small>}</div><div className="hours-heading"><b>Operating hours</b><button type="button" className="secondary compact-button" onClick={applyWeekdays}>Apply Mon–Fri</button></div><p className="profile-note">A lunch break lasts 30 minutes to 2 hours inside opening hours, and patients cannot book during it. You can change these hours later in the clinic profile.</p><div className="weekly-hours" role="group" aria-label="Weekly operating hours">{DAYS.map(day => { const value = hours[day]; return <div className={`weekly-day ${value.open ? '' : 'closed'}`} key={day}>
      <b className="weekly-day-name">{day}</b>
      <label className="day-switch"><input type="checkbox" checked={value.open} onChange={event => updateHours(day, { open: event.target.checked })} /><span>{value.open ? 'Open' : 'Closed'}</span></label>
      {value.open ? <div className="weekly-day-times">
        <div className="time-pair"><span className="time-pair-label">Hours</span><select aria-label={`${day} opening time`} value={value.start} onChange={event => updateHours(day, { start: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select><span>to</span><select aria-label={`${day} closing time`} value={value.end} onChange={event => updateHours(day, { end: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select></div>
        <div className="lunch-pair"><LunchPicker label={day} start={value.start} end={value.end} value={value} onChange={lunch => updateHours(day, lunch)} /></div>
      </div> : <span className="weekly-day-closed">Closed all day</span>}
      {dayProblem(value) ? <small className="field-error weekly-day-error" role="alert">{dayProblem(value)}</small> : null}
    </div> })}</div>{errors.operatingHours && <small className="field-error">{errors.operatingHours}</small>}</section>}
    {step === 3 && <section className="registration-card credentials-card"><div className="registration-card-heading"><h2>Clinic credentials</h2><p>CareLink reads both documents automatically after you submit and emails the result to the clinic and owner emails.</p></div><CredentialUpload id="business-registration" label="SSM e-Info business profile" file={businessRegistration} error={errors.businessRegistration} onChange={file => { setBusinessRegistration(file); setErrors(current => ({ ...current, businessRegistration: '' })) }} /><CredentialUpload id="practice-licence" label="KKM Borang B: Certificate of Registration of a Private Medical Clinic (Act 586)" file={practiceLicence} error={errors.practiceLicence} onChange={file => { setPracticeLicence(file); setErrors(current => ({ ...current, practiceLicence: '' })) }} /><div className="credential-warning"><b>How the documents are checked</b><br />Approved: the SSM registration is current and the clinic name, SSM number and address match on both documents and this form.<br />Rejected: the SSM registration has expired, or the details do not match. The reason is emailed to you.<br />Re-upload needed: a document is blurry, cut off or unclear. Sign in and upload a clearer copy.</div></section>}
    {step === 4 && <form onSubmit={event => { event.preventDefault(); void submit() }}><section className="registration-card final-review-card"><div className="registration-card-heading"><h2>Review and submit</h2><p>Confirm the summary before submitting it for automatic verification.</p></div><ReviewSection title="Clinic details" onEdit={() => setStep(1)}><p>{form.clinicName} · {form.registrationNumber}{form.ssmExpiryDate ? ` · SSM expires ${displayDate(form.ssmExpiryDate)}` : ''}</p><p>{form.phoneNumber} · {form.clinicEmail}</p><p>{form.address}, {form.city}, {form.state} {form.postcode}</p><p>Owner: {form.ownerName} · {form.ownerEmail} · {form.ownerPhone}</p></ReviewSection><ReviewSection title="Services and hours" onEdit={() => setStep(2)}><p>{form.specialities.join(' · ')}</p><p>{serializeHours(hours)}</p>{serializeBreaks(hours) ? <p>Lunch: {serializeBreaks(hours)}</p> : null}</ReviewSection><ReviewSection title="Verification documents" onEdit={() => setStep(3)}><p>Business registration certificate · {businessRegistration?.name}</p><p>Medical practice licence · {practiceLicence?.name}</p></ReviewSection><div className="address-match"><b>Ready for verification</b><span>After you submit, CareLink checks your documents automatically and emails {form.clinicEmail}{form.ownerEmail && form.ownerEmail !== form.clinicEmail ? ` and ${form.ownerEmail}` : ''} whether the clinic is approved, rejected with the reasons (the application is then removed so you can register again), or needs a clearer copy of a document.</span></div><label className="final-confirm"><input type="checkbox" checked={confirmed} onChange={event => { setConfirmed(event.target.checked); setErrors(current => ({ ...current, confirmed: '' })) }} />I confirm the information is accurate and matches the uploaded documents. *</label>{errors.confirmed && <small className="field-error">{errors.confirmed}</small>}<label className="final-confirm"><input type="checkbox" checked={acceptedPolicies} onChange={event => { setAcceptedPolicies(event.target.checked); setErrors(current => ({ ...current, policies: '' })) }} />I agree to the CareLink Terms of Use and Privacy Notice. *</label>{errors.policies && <small className="field-error">{errors.policies}</small>}</section></form>}
    <div className="registration-footer">{step === 1 ? <button className="secondary" type="button" onClick={saveDraft}>Save & exit</button> : <button className="secondary" type="button" onClick={() => setStep(current => current - 1)}>Back</button>}{step < 4 ? <button className="primary" type="button" onClick={nextStep}>Continue</button> : <button className="primary" type="button" disabled={busy} onClick={() => void submit()}>{busy ? 'Submitting securely…' : 'Submit'}</button>}</div>
  </RegistrationShell>
}

function ReviewSection({ title, onEdit, children }: { title: string; onEdit: () => void; children: ReactNode }) {
  return <section className="review-summary"><header><b>{title}</b><button type="button" onClick={onEdit}>Edit</button></header>{children}</section>
}
