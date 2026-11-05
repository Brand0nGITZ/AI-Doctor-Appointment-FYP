import { useEffect, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import { useAuth } from './AuthContext'
import { ClinicLayout } from './ClinicLayout'
import type { ApiErrorBody, ClinicProfile, ClinicProfileUpdateInput, ClinicScheduleException } from './types'

const SPECIALITIES = [
  'General Practice', 'Paediatrics', "Women's Health", 'Dermatology', 'Cardiology',
  'ENT', 'Orthopaedics', 'Mental Health', 'Chronic Disease Management', 'Vaccination',
]
const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'] as const
type Day = typeof DAYS[number]
type Hours = Record<Day, { open: boolean; start: string; end: string }>

function parseHours(value: string): Hours {
  const result = Object.fromEntries(DAYS.map(day => [day, { open: false, start: '09:00', end: '18:00' }])) as Hours
  value.split(';').forEach(section => {
    const separator = section.indexOf(':')
    if (separator < 0) return
    const rawDay = section.slice(0, separator).trim()
    const rawValue = section.slice(separator + 1).trim()
    const day = DAYS.find(item => item === rawDay)
    if (!day || !rawValue || rawValue.toLowerCase() === 'closed') return
    const [start, end] = rawValue.split('-').map(part => part.trim())
    if (start && end) result[day] = { open: true, start, end }
  })
  return result
}

function serializeHours(hours: Hours) {
  return DAYS.map(day => `${day}: ${hours[day].open ? `${hours[day].start}-${hours[day].end}` : 'Closed'}`).join('; ')
}

function timeOptions() {
  return Array.from({ length: 48 }, (_, index) => `${String(Math.floor(index / 2)).padStart(2, '0')}:${index % 2 ? '30' : '00'}`)
}

function localIsoDate(date = new Date()) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

export function ClinicProfilePage() {
  const { profile, refreshProfile } = useAuth()
  const [form, setForm] = useState<ClinicProfileUpdateInput | null>(null)
  const [hours, setHours] = useState<Hours | null>(null)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [message, setMessage] = useState('')
  const [saved, setSaved] = useState(false)
  const [busy, setBusy] = useState(false)
  const [exceptions, setExceptions] = useState<ClinicScheduleException[]>([])
  const [exceptionForm, setExceptionForm] = useState({ date: '', open: false, startTime: '09:00', endTime: '18:00', note: '' })
  const [exceptionBusy, setExceptionBusy] = useState(false)
  const [exceptionResult, setExceptionResult] = useState<{ text: string; ok: boolean } | null>(null)

  useEffect(() => {
    if (!profile) return
    setForm({ phone: profile.phone, email: profile.email, specialities: profile.specialities,
      description: profile.description || '', operatingHours: profile.operatingHours })
    setHours(parseHours(profile.operatingHours))
  }, [profile])

  useEffect(() => {
    const today = localIsoDate()
    const end = new Date(); end.setFullYear(end.getFullYear() + 1)
    api.get<ClinicScheduleException[]>('/api/clinic-schedule-exceptions', { params: { from: today, to: localIsoDate(end) } })
      .then(response => setExceptions(response.data))
      .catch(() => undefined)
  }, [])

  function update<K extends keyof ClinicProfileUpdateInput>(key: K, value: ClinicProfileUpdateInput[K]) {
    if (!form) return
    setForm({ ...form, [key]: value }); setErrors(current => ({ ...current, [key]: '' })); setMessage(''); setSaved(false)
  }

  function toggleSpeciality(value: string) {
    if (!form) return
    update('specialities', form.specialities.includes(value)
      ? form.specialities.filter(item => item !== value) : [...form.specialities, value])
  }

  function updateHours(day: Day, value: Partial<Hours[Day]>) {
    if (!hours) return
    setHours({ ...hours, [day]: { ...hours[day], ...value } }); setErrors(current => ({ ...current, operatingHours: '' })); setMessage(''); setSaved(false)
  }

  async function save(event: FormEvent) {
    event.preventDefault()
    if (!form || !hours) return
    const nextErrors: Record<string, string> = {}
    if (!/^\+?60[\d\s-]{8,16}$/.test(form.phone)) nextErrors.phone = 'Use a valid Malaysian phone number beginning with +60.'
    if (!/^\S+@\S+\.\S+$/.test(form.email)) nextErrors.email = 'Enter a valid public email address.'
    if (!form.specialities.length) nextErrors.specialities = 'Select at least one speciality.'
    const openDays = DAYS.filter(day => hours[day].open)
    if (!openDays.length) nextErrors.operatingHours = 'Set operating hours for at least one day.'
    if (openDays.some(day => hours[day].start >= hours[day].end)) nextErrors.operatingHours = 'Closing time must be later than opening time.'
    if (Object.keys(nextErrors).length) { setErrors(nextErrors); return }
    setBusy(true); setErrors({}); setMessage(''); setSaved(false)
    try {
      const payload = { ...form, operatingHours: serializeHours(hours) }
      await api.patch<ClinicProfile>('/api/clinics/me', payload)
      await refreshProfile()
      setSaved(true)
      setMessage('Clinic profile updated successfully.')
    } catch (caught) {
      const body = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data : undefined
      setErrors(body?.validationErrors || {})
      setMessage(body?.message || 'Clinic profile could not be updated.')
    } finally { setBusy(false) }
  }

  async function saveException() {
    if (!exceptionForm.date) return
    setExceptionBusy(true); setExceptionResult(null)
    try {
      const payload = { open: exceptionForm.open, startTime: exceptionForm.open ? exceptionForm.startTime : null,
        endTime: exceptionForm.open ? exceptionForm.endTime : null, note: exceptionForm.note }
      const response = await api.put<ClinicScheduleException>(`/api/clinic-schedule-exceptions/${exceptionForm.date}`, payload)
      setExceptions(current => [...current.filter(item => item.date !== response.data.date), response.data].sort((a, b) => a.date.localeCompare(b.date)))
      setExceptionForm({ date: '', open: false, startTime: '09:00', endTime: '18:00', note: '' })
      setExceptionResult({ text: 'Special operating date saved.', ok: true })
    } catch (caught) {
      setExceptionResult({ text: axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'Special date could not be saved.' : 'Special date could not be saved.', ok: false })
    } finally { setExceptionBusy(false) }
  }

  async function removeException(date: string) {
    setExceptionBusy(true); setExceptionResult(null)
    try {
      await api.delete(`/api/clinic-schedule-exceptions/${date}`)
      setExceptions(current => current.filter(item => item.date !== date)); setExceptionResult({ text: 'Regular weekly hours restored for that date.', ok: true })
    } catch (caught) {
      setExceptionResult({ text: axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'Special date could not be removed.' : 'Special date could not be removed.', ok: false })
    } finally { setExceptionBusy(false) }
  }

  if (!profile || !form || !hours) return <ClinicLayout><div className="treatment-loading"><span className="slot-loader" />Loading clinic profile…</div></ClinicLayout>

  return <ClinicLayout><section className="clinic-profile-page">
    <header className="treatment-header"><div><span className="eyebrow">Clinic settings</span><h1>Clinic profile</h1><p>Keep the public information shown to patients accurate and up to date.</p></div></header>
    {message ? <div className={`alert ${saved ? 'success' : 'error'}`} role="status">{message}</div> : null}
    <form onSubmit={save} className="profile-form">
      <section className="profile-card"><div className="card-heading"><div><span className="eyebrow">Verified identity</span><h2>Legal clinic details</h2></div><span className="profile-verified">Verified</span></div>
        <p className="profile-note">These details were verified from your registration documents and cannot be changed here.</p>
        <div className="profile-grid"><label className="field"><span>Legal clinic name</span><input value={profile.name} disabled /></label><label className="field"><span>Registration number</span><input value={profile.registrationNumber} disabled /></label><label className="field wide"><span>Registered clinic address</span><input value={`${profile.address}, ${profile.postcode} ${profile.city}, ${profile.state}`} disabled /></label></div>
      </section>

      <section className="profile-card"><div className="card-heading"><div><span className="eyebrow">Patient contact</span><h2>Public details</h2></div></div>
        <div className="profile-grid"><label className="field"><span>Contact number *</span><input value={form.phone} onChange={event => update('phone', event.target.value)} required placeholder="+60 3-7788 2211" />{errors.phone && <small className="field-error">{errors.phone}</small>}</label>
          <label className="field"><span>Public email *</span><input type="email" value={form.email} onChange={event => update('email', event.target.value)} required />{errors.email && <small className="field-error">{errors.email}</small>}</label>
          <label className="field wide"><span>Clinic description</span><textarea value={form.description} maxLength={2000} onChange={event => update('description', event.target.value)} placeholder="Describe your clinic, care approach and facilities." /></label></div>
      </section>
      <section className="profile-card"><div className="card-heading"><div><span className="eyebrow">Holiday & one-off changes</span><h2>Special operating dates</h2></div></div>
        <p className="profile-note">Override the regular weekly hours for a public holiday or another specific date. New hours must include every upcoming booking. These are saved with the Save special date button, separately from the clinic profile.</p>
        <div className="schedule-exception-form">
          <label className="field"><span>Date</span><input type="date" min={localIsoDate()} value={exceptionForm.date} onChange={event => setExceptionForm({ ...exceptionForm, date: event.target.value })} /></label>
          <label className="availability-toggle schedule-open-toggle"><span><strong>Open with specific hours</strong><small>Overrides the normal weekday schedule.</small></span><input type="checkbox" checked={exceptionForm.open} onChange={event => setExceptionForm({ ...exceptionForm, open: event.target.checked })} /></label>
          {exceptionForm.open ? <><label className="field"><span>Opens</span><input type="time" value={exceptionForm.startTime} onChange={event => setExceptionForm({ ...exceptionForm, startTime: event.target.value })} /></label><label className="field"><span>Closes</span><input type="time" value={exceptionForm.endTime} onChange={event => setExceptionForm({ ...exceptionForm, endTime: event.target.value })} /></label></> : null}
          <label className="field wide"><span>Reason or note</span><input maxLength={200} value={exceptionForm.note} onChange={event => setExceptionForm({ ...exceptionForm, note: event.target.value })} placeholder="e.g. Hari Raya public holiday" /></label>
          <button className="secondary" type="button" disabled={exceptionBusy || !exceptionForm.date} onClick={() => void saveException()}>{exceptionBusy ? 'Saving…' : 'Save special date'}</button>
        </div>
        {exceptionResult ? <div className={`alert ${exceptionResult.ok ? 'success' : 'error'}`} role="status">{exceptionResult.text}</div> : null}
        <div className="schedule-exception-list">{exceptions.length === 0 ? <p>No special dates configured.</p> : exceptions.map(item => <article key={item.date}><div><strong>{new Intl.DateTimeFormat('en-MY', { dateStyle: 'medium' }).format(new Date(`${item.date}T00:00:00`))}</strong><span>{item.open ? `Open ${item.startTime?.slice(0, 5)}–${item.endTime?.slice(0, 5)}` : 'Closed all day'}{item.note ? ` · ${item.note}` : ''}</span></div><button className="schedule-restore-button" type="button" disabled={exceptionBusy} onClick={() => void removeException(item.date)}>Restore regular hours</button></article>)}</div>
      </section>

      <section className="profile-card"><div className="card-heading"><div><span className="eyebrow">Availability</span><h2>Services & operating hours</h2></div></div>
        <div className="speciality-picker"><b>Specialities offered *</b><div className="speciality-chips">{form.specialities.map(item => <button type="button" key={item} onClick={() => toggleSpeciality(item)}>{item}<span>×</span></button>)}<select aria-label="Add speciality" value="" onChange={event => event.target.value && toggleSpeciality(event.target.value)}><option value="">Add speciality</option>{SPECIALITIES.filter(item => !form.specialities.includes(item)).map(item => <option key={item}>{item}</option>)}</select></div>{errors.specialities && <small className="field-error">{errors.specialities}</small>}</div>
        <div className="hours-table profile-hours">{DAYS.map(day => <div className="hours-row" key={day}><b>{day}</b><label className="availability-toggle"><input type="checkbox" checked={hours[day].open} onChange={event => updateHours(day, { open: event.target.checked })} /><span>Open</span></label>{hours[day].open ? <><select aria-label={`${day} opening time`} value={hours[day].start} onChange={event => updateHours(day, { start: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select><span>to</span><select aria-label={`${day} closing time`} value={hours[day].end} onChange={event => updateHours(day, { end: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select></> : null}</div>)}</div>{errors.operatingHours && <small className="field-error">{errors.operatingHours}</small>}
      </section>
      <div className="profile-actions"><button className="primary" disabled={busy}>{busy ? 'Saving…' : 'Save clinic profile'}</button></div>
    </form>
  </section></ClinicLayout>
}
