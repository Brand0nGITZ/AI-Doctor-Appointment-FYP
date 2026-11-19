import { useEffect, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import { useAuth } from './AuthContext'
import { ClinicLayout } from './ClinicLayout'
import { DAYS, dayProblem, hoursProblem, lunchProblem, parseHours, serializeBreaks, serializeHours, timeOptions, type Day, type Hours } from './scheduleHours'
import { LunchPicker } from './LunchPicker'
import type { ApiErrorBody, ClinicProfile, ClinicProfileUpdateInput, ClinicScheduleException } from './types'

const SPECIALITIES = [
  'General Practice', 'Paediatrics', "Women's Health", 'Dermatology', 'Cardiology',
  'ENT', 'Orthopaedics', 'Mental Health', 'Chronic Disease Management', 'Vaccination',
]
const EMPTY_EXCEPTION = { date: '', open: false, startTime: '09:00', endTime: '18:00', lunch: false, breakStart: '13:00', breakEnd: '14:00', note: '' }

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
  const [exceptionForm, setExceptionForm] = useState(EMPTY_EXCEPTION)
  const [exceptionBusy, setExceptionBusy] = useState(false)
  const [exceptionResult, setExceptionResult] = useState<{ text: string; ok: boolean } | null>(null)

  useEffect(() => {
    if (!profile) return
    setForm({ phone: profile.phone, email: profile.email, specialities: profile.specialities,
      description: profile.description || '', operatingHours: profile.operatingHours, breakHours: profile.breakHours || '' })
    setHours(parseHours(profile.operatingHours, profile.breakHours))
  }, [profile])

  function loadExceptions() {
    const today = localIsoDate()
    const end = new Date(); end.setFullYear(end.getFullYear() + 1)
    api.get<ClinicScheduleException[]>('/api/clinic-schedule-exceptions', { params: { from: today, to: localIsoDate(end) } })
      .then(response => setExceptions(response.data))
      .catch(() => undefined)
  }

  useEffect(loadExceptions, [])

  function update<K extends keyof ClinicProfileUpdateInput>(key: K, value: ClinicProfileUpdateInput[K]) {
    if (!form) return
    setForm({ ...form, [key]: value }); setErrors(current => ({ ...current, [key]: '' })); setMessage(''); setSaved(false)
  }

  function toggleSpeciality(value: string) {
    if (!form) return
    update('specialities', form.specialities.includes(value)
      ? form.specialities.filter(item => item !== value) : [...form.specialities, value])
  }

  /** Copies Monday's hours and lunch break to Tuesday–Friday, as in registration. */
  function applyWeekdays() {
    if (!hours) return
    const monday = hours.Monday
    setHours({ ...hours, Tuesday: { ...monday }, Wednesday: { ...monday }, Thursday: { ...monday }, Friday: { ...monday } })
    setErrors(current => ({ ...current, operatingHours: '' })); setMessage(''); setSaved(false)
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
    const hoursIssue = hoursProblem(hours)
    if (hoursIssue) nextErrors.operatingHours = hoursIssue
    if (Object.keys(nextErrors).length) { setErrors(nextErrors); return }
    setBusy(true); setErrors({}); setMessage(''); setSaved(false)
    try {
      const payload = { ...form, operatingHours: serializeHours(hours), breakHours: serializeBreaks(hours) }
      const response = await api.patch<ClinicProfile>('/api/clinics/me', payload)
      await refreshProfile()
      setSaved(true)
      const removed = response.data.slotsRemoved || 0
      setMessage(`Clinic profile updated successfully.${removed ? ` ${removed} unbooked slot${removed === 1 ? ' was' : 's were'} removed because ${removed === 1 ? 'it' : 'they'} fell outside the new hours or during lunch.` : ''}`)
    } catch (caught) {
      const body = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data : undefined
      setErrors(body?.validationErrors || {})
      setMessage(body?.message || 'Clinic profile could not be updated.')
    } finally { setBusy(false) }
  }

  async function saveException() {
    if (!exceptionForm.date) return
    if (exceptionForm.open && exceptionForm.startTime >= exceptionForm.endTime) {
      setExceptionResult({ text: 'Closing time must be later than opening time.', ok: false }); return
    }
    const lunchIssue = exceptionForm.open && exceptionForm.lunch ? lunchProblem(exceptionForm.startTime, exceptionForm.endTime, exceptionForm.breakStart, exceptionForm.breakEnd) : ''
    if (lunchIssue) { setExceptionResult({ text: lunchIssue, ok: false }); return }
    setExceptionBusy(true); setExceptionResult(null)
    try {
      const withLunch = exceptionForm.open && exceptionForm.lunch
      const payload = { open: exceptionForm.open, startTime: exceptionForm.open ? exceptionForm.startTime : null,
        endTime: exceptionForm.open ? exceptionForm.endTime : null, breakStart: withLunch ? exceptionForm.breakStart : null,
        breakEnd: withLunch ? exceptionForm.breakEnd : null, note: exceptionForm.note }
      const response = await api.put<ClinicScheduleException>(`/api/clinic-schedule-exceptions/${exceptionForm.date}`, payload)
      setExceptions(current => [...current.filter(item => item.date !== response.data.date), response.data].sort((a, b) => a.date.localeCompare(b.date)))
      setExceptionForm(EMPTY_EXCEPTION)
      const removed = response.data.slotsRemoved || 0
      setExceptionResult({ text: `Special operating date saved.${removed ? ` ${removed} unbooked slot${removed === 1 ? ' on that date was' : 's on that date were'} removed because ${removed === 1 ? 'it' : 'they'} no longer fit.` : ''}`, ok: true })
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
          {exceptionForm.open ? <><label className="field"><span>Opens</span><select value={exceptionForm.startTime} onChange={event => setExceptionForm({ ...exceptionForm, startTime: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select></label><label className="field"><span>Closes</span><select value={exceptionForm.endTime} onChange={event => setExceptionForm({ ...exceptionForm, endTime: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select></label>
            <div className="field wide special-lunch"><LunchPicker label="Special date" start={exceptionForm.startTime} end={exceptionForm.endTime}
              value={{ lunch: exceptionForm.lunch, lunchStart: exceptionForm.breakStart, lunchEnd: exceptionForm.breakEnd }}
              onChange={lunch => setExceptionForm({ ...exceptionForm, lunch: lunch.lunch, breakStart: lunch.lunchStart, breakEnd: lunch.lunchEnd })} />
              {exceptionForm.lunch && lunchProblem(exceptionForm.startTime, exceptionForm.endTime, exceptionForm.breakStart, exceptionForm.breakEnd) ? <small className="field-error">{lunchProblem(exceptionForm.startTime, exceptionForm.endTime, exceptionForm.breakStart, exceptionForm.breakEnd)}</small> : null}</div></> : null}
          <label className="field wide"><span>Reason or note</span><input maxLength={200} value={exceptionForm.note} onChange={event => setExceptionForm({ ...exceptionForm, note: event.target.value })} placeholder="e.g. Hari Raya public holiday" /></label>
          <button className="secondary" type="button" disabled={exceptionBusy || !exceptionForm.date} onClick={() => void saveException()}>{exceptionBusy ? 'Saving…' : 'Save special date'}</button>
        </div>
        {exceptionResult ? <div className={`alert ${exceptionResult.ok ? 'success' : 'error'}`} role="status">{exceptionResult.text}</div> : null}
        <div className="schedule-exception-list">{exceptions.length === 0 ? <p>No special dates configured.</p> : exceptions.map(item => <article key={item.date}><div><strong>{new Intl.DateTimeFormat('en-MY', { dateStyle: 'medium' }).format(new Date(`${item.date}T00:00:00`))}</strong><span>{item.open ? `Open ${item.startTime?.slice(0, 5)}–${item.endTime?.slice(0, 5)}${item.breakStart ? `, lunch ${item.breakStart.slice(0, 5)}–${item.breakEnd?.slice(0, 5)}` : ''}` : 'Closed all day'}{item.note ? ` · ${item.note}` : ''}</span></div><button className="schedule-restore-button" type="button" disabled={exceptionBusy} onClick={() => void removeException(item.date)}>Restore regular hours</button></article>)}</div>
      </section>

      <section className="profile-card"><div className="card-heading"><div><span className="eyebrow">Availability</span><h2>Services & operating hours</h2></div></div>
        <p className="profile-note">These weekly hours apply unless a date has special hours. A lunch break lasts 30 minutes to 2 hours inside opening hours, and patients cannot book during it. Saving is refused if an upcoming booking would fall outside the new hours; unbooked slots that no longer fit are removed.</p>
        <div className="speciality-picker"><b>Specialities offered *</b><div className="speciality-chips">{form.specialities.map(item => <button type="button" key={item} onClick={() => toggleSpeciality(item)}>{item}<span>×</span></button>)}<select aria-label="Add speciality" value="" onChange={event => event.target.value && toggleSpeciality(event.target.value)}><option value="">Add speciality</option>{SPECIALITIES.filter(item => !form.specialities.includes(item)).map(item => <option key={item}>{item}</option>)}</select></div>{errors.specialities && <small className="field-error">{errors.specialities}</small>}</div>
        <div className="hours-heading"><b>Operating hours</b><button type="button" className="secondary compact-button" onClick={applyWeekdays}>Apply Mon–Fri</button></div>
        <div className="weekly-hours" role="group" aria-label="Weekly operating hours">{DAYS.map(day => { const value = hours[day]; return <div className={`weekly-day ${value.open ? '' : 'closed'}`} key={day}>
          <b className="weekly-day-name">{day}</b>
          <label className="day-switch"><input type="checkbox" checked={value.open} onChange={event => updateHours(day, { open: event.target.checked })} /><span>{value.open ? 'Open' : 'Closed'}</span></label>
          {value.open ? <div className="weekly-day-times">
            <div className="time-pair"><span className="time-pair-label">Hours</span><select aria-label={`${day} opening time`} value={value.start} onChange={event => updateHours(day, { start: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select><span>to</span><select aria-label={`${day} closing time`} value={value.end} onChange={event => updateHours(day, { end: event.target.value })}>{timeOptions().map(time => <option key={time}>{time}</option>)}</select></div>
            <div className="lunch-pair"><LunchPicker label={day} start={value.start} end={value.end} value={value} onChange={lunch => updateHours(day, lunch)} /></div>
          </div> : <span className="weekly-day-closed">Closed all day</span>}
          {dayProblem(value) ? <small className="field-error weekly-day-error" role="alert">{dayProblem(value)}</small> : null}
        </div> })}</div>{errors.operatingHours && <small className="field-error">{errors.operatingHours}</small>}
      </section>
      <div className="profile-actions"><button className="primary" disabled={busy}>{busy ? 'Saving…' : 'Save clinic profile'}</button></div>
    </form>
  </section></ClinicLayout>
}
