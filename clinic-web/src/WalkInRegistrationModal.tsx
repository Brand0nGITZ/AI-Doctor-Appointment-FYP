import { useEffect, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import { formatIc, icDateOfBirth, icGender, isCompleteIc } from './malaysianIc'
import type { ApiErrorBody, KnownWalkInPatient, WalkInDoctor, WalkInInput, WalkInOptions } from './types'

interface Props { onClose: () => void; onSaved: (message: string) => void }

function readableTime(value: string) {
  const [hour, minute] = value.slice(0, 5).split(':').map(Number)
  return `${hour % 12 || 12}:${String(minute).padStart(2, '0')} ${hour >= 12 ? 'pm' : 'am'}`
}

function readableDate(iso: string) {
  return new Intl.DateTimeFormat('en-MY', { dateStyle: 'medium' }).format(new Date(`${iso}T00:00:00`))
}

function requestMessage(caught: unknown) {
  if (!axios.isAxiosError<ApiErrorBody>(caught)) return 'The walk-in could not be registered.'
  const validation = caught.response?.data?.validationErrors
  return caught.response?.data?.message || (validation ? Object.values(validation)[0] : '') || 'The walk-in could not be registered.'
}

/** "Free now", or when the doctor can see the walk-in and how many patients are before them. */
function queueLabel(doctor: WalkInDoctor, now: string) {
  if (!doctor.available || !doctor.estimatedStart) return 'Full until closing'
  const ahead = doctor.patientsAhead ? ` · ${doctor.patientsAhead} ahead` : ''
  if (doctor.estimatedStart.slice(0, 5) <= now.slice(0, 5) || (!doctor.inConsultation && !doctor.patientsAhead)) return `Free now${ahead}`
  return `${doctor.inConsultation ? 'In consultation · ' : ''}about ${readableTime(doctor.estimatedStart)}${ahead}`
}

/**
 * Registers a patient who is at the counter. The IC number fills in the date of birth and gender (and a returning
 * patient's name and phone). The patient joins a doctor's queue now, whether or not the day has open slots, and is
 * checked in straight away.
 */
export function WalkInRegistrationModal({ onClose, onSaved }: Props) {
  const [form, setForm] = useState<WalkInInput>({ fullName: '', phone: '', icNumber: '', gender: '', visitReason: '', doctorName: '' })
  const [options, setOptions] = useState<WalkInOptions | null>(null)
  const [loadingOptions, setLoadingOptions] = useState(true)
  const [returning, setReturning] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    const load = () => api.get<WalkInOptions>('/api/appointments/walk-in-options')
      .then(response => { if (active) setOptions(response.data) })
      .catch(caught => { if (active) setError(requestMessage(caught)) })
      .finally(() => { if (active) setLoadingOptions(false) })
    void load()
    // Queues move as consultations start and finish, so keep the estimates current.
    const timer = window.setInterval(() => void load(), 30000)
    return () => { active = false; window.clearInterval(timer) }
  }, [])

  const dateOfBirth = icDateOfBirth(form.icNumber)
  const icProblem = isCompleteIc(form.icNumber) && !dateOfBirth ? 'The first six digits are not a valid date of birth (YYMMDD).' : ''

  async function changeIc(value: string) {
    const icNumber = formatIc(value)
    const gender = icGender(icNumber)
    setForm(current => ({ ...current, icNumber, gender: gender || current.gender }))
    setReturning(false)
    if (!isCompleteIc(icNumber) || !icDateOfBirth(icNumber)) return
    try {
      const { data } = await api.get<KnownWalkInPatient>('/api/appointments/walk-in-patient', { params: { icNumber } })
      if (data.found) {
        setReturning(true)
        setForm(current => current.icNumber === icNumber
          ? { ...current, fullName: data.fullName || current.fullName, phone: data.phone || current.phone } : current)
      }
    } catch { /* A failed lookup only means the details are typed in. */ }
  }

  const assigned = options?.doctors.find(doctor => doctor.doctorName === (form.doctorName || options.recommendedDoctor))

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!isCompleteIc(form.icNumber) || !dateOfBirth) { setError('Enter a valid IC number (YYMMDD-SS-NNNN).'); return }
    if (!form.gender) { setError('Choose the patient’s gender.'); return }
    setBusy(true); setError('')
    try {
      const { data } = await api.post<{ queueNumber: number; doctorName: string; startTime: string }>('/api/appointments/walk-ins', form)
      onSaved(`Walk-in registered and checked in: queue number ${data.queueNumber} with ${data.doctorName}, about ${readableTime(data.startTime)}.`)
    } catch (caught) { setError(requestMessage(caught)) }
    finally { setBusy(false) }
  }

  const closed = options && !options.open
  const nobody = options?.open && !options.recommendedDoctor
  return <div className="slot-modal-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget && !busy) onClose() }}>
    <section className="slot-modal walk-in-modal" role="dialog" aria-modal="true" aria-labelledby="walk-in-title">
      <header><div><span className="eyebrow">Front desk check-in</span><h2 id="walk-in-title">Register walk-in patient</h2></div><button type="button" onClick={onClose} disabled={busy} aria-label="Close">×</button></header>
      <p className="walk-in-intro">Start with the IC number. The patient joins a doctor’s queue now and is checked in automatically, even if no appointment slots were created today.</p>
      {error ? <div className="alert error">{error}</div> : null}
      {closed || nobody ? <div className="alert error" role="alert">{options?.message}</div> : null}
      <form className="walk-in-form" onSubmit={submit}>
        <fieldset><legend>Patient information</legend>
          <label><span>IC number</span><input required autoFocus inputMode="numeric" placeholder="YYMMDD-SS-NNNN" value={form.icNumber} onChange={e => void changeIc(e.target.value)} />{icProblem ? <small className="field-error">{icProblem}</small> : returning ? <small className="field-helper">Returning patient: name and phone filled in from the clinic’s records.</small> : null}</label>
          <label><span>Date of birth</span><input readOnly tabIndex={-1} value={dateOfBirth ? readableDate(dateOfBirth) : ''} placeholder="Filled in from the IC number" /></label>
          <label><span>Full name</span><input required maxLength={150} value={form.fullName} onChange={e => setForm({ ...form, fullName: e.target.value })} /></label>
          <label><span>Phone number</span><input required minLength={5} maxLength={30} placeholder="012-345 6789" value={form.phone} onChange={e => setForm({ ...form, phone: e.target.value })} /></label>
          <label><span>Gender</span><select required value={form.gender} onChange={e => setForm({ ...form, gender: e.target.value })}><option value="">Filled in from the IC number</option><option value="FEMALE">Female</option><option value="MALE">Male</option></select></label>
        </fieldset>
        <fieldset><legend>Visit and queue</legend>
          <label><span>Arrival</span><input readOnly tabIndex={-1} value={options ? `Now · ${readableDate(options.date)}, ${readableTime(options.now)}` : 'Now'} /></label>
          <label><span>Reason for visit (optional)</span><input maxLength={500} value={form.visitReason} onChange={e => setForm({ ...form, visitReason: e.target.value })} placeholder="e.g. fever, follow-up" /></label>
          <label className="field-full"><span>Doctor</span><select disabled={loadingOptions || Boolean(closed)} value={form.doctorName} onChange={e => setForm({ ...form, doctorName: e.target.value })}>
            <option value="">No preference — {options?.recommendedDoctor ? `${options.recommendedDoctor} can see the patient soonest` : 'soonest available doctor'}</option>
            {options?.doctors.map(doctor => <option key={doctor.doctorName} value={doctor.doctorName} disabled={!doctor.available}>{doctor.doctorName} — {queueLabel(doctor, options.now)}</option>)}
          </select></label>
          {assigned?.available && assigned.estimatedStart && assigned.estimatedEnd ? <p className="availability-note field-full">
            <strong>{assigned.doctorName}</strong> · estimated {readableTime(assigned.estimatedStart)}–{readableTime(assigned.estimatedEnd)}
            {assigned.patientsAhead ? `, ${assigned.patientsAhead} patient${assigned.patientsAhead === 1 ? '' : 's'} ahead` : ', no one ahead'}.
            The patient is checked in as soon as you register them.</p> : null}
        </fieldset>
        <footer><button className="secondary" type="button" onClick={onClose} disabled={busy}>Cancel</button><button className="primary" disabled={busy || loadingOptions || Boolean(closed) || Boolean(nobody) || Boolean(icProblem)}>{busy ? 'Registering…' : 'Register and check in'}</button></footer>
      </form>
    </section>
  </div>
}
