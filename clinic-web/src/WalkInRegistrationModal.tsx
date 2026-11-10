import { useEffect, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import type { ApiErrorBody, AvailableTime, WalkInInput, WalkInOptions } from './types'

interface Props { selectedDate: string; onClose: () => void; onSaved: (message: string) => void }

function roundedArrival() {
  const now = new Date()
  const minutes = Math.ceil((now.getHours() * 60 + now.getMinutes()) / 15) * 15
  return `${String(Math.floor(minutes / 60) % 24).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`
}

function readableTime(value: string) {
  const [hour, minute] = value.slice(0, 5).split(':').map(Number)
  const period = hour >= 12 ? 'pm' : 'am'
  return `${hour % 12 || 12}:${String(minute).padStart(2, '0')} ${period}`
}

function requestMessage(caught: unknown) {
  if (!axios.isAxiosError<ApiErrorBody>(caught)) return 'The walk-in could not be registered.'
  const validation = caught.response?.data?.validationErrors
  return caught.response?.data?.message || (validation ? Object.values(validation)[0] : '') || 'The walk-in could not be registered.'
}

export function WalkInRegistrationModal({ selectedDate, onClose, onSaved }: Props) {
  const [form, setForm] = useState<WalkInInput>({
    fullName: '', phone: '', icNumber: '', dateOfBirth: '', gender: '', emergencyContact: '',
    knownAllergies: '', appointmentDate: selectedDate, arrivalTime: roundedArrival(), visitReason: '',
    doctorName: '', slotId: null, startTime: '',
  })
  const [options, setOptions] = useState<WalkInOptions | null>(null)
  const [loadingOptions, setLoadingOptions] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [noPreference, setNoPreference] = useState(true)

  useEffect(() => {
    let active = true
    setLoadingOptions(true); setError('')
    api.get<WalkInOptions>('/api/appointments/walk-in-options', {
      params: { date: form.appointmentDate, arrivalTime: form.arrivalTime },
    }).then(response => {
      if (!active) return
      setOptions(response.data)
      const firstDoctor = response.data.doctors.find(doctor => doctor.available)
      const firstTime = firstDoctor?.availableTimes[0]
      setForm(current => ({ ...current, doctorName: firstDoctor?.doctorName || '', slotId: firstTime?.slotId ?? null, startTime: firstTime?.startTime || '' }))
    }).catch(caught => { if (active) setError(requestMessage(caught)) })
      .finally(() => { if (active) setLoadingOptions(false) })
    return () => { active = false }
  }, [form.appointmentDate, form.arrivalTime])

  const selectedDoctor = options?.doctors.find(doctor => doctor.doctorName === form.doctorName)

  function chooseDoctor(doctorName: string) {
    if (doctorName === '__ANY__') {
      const available = options?.doctors.filter(item => item.available)
        .flatMap(item => item.availableTimes.map(time => ({ doctor: item, time })))
        .sort((left, right) => left.time.startTime.localeCompare(right.time.startTime))[0]
      setNoPreference(true)
      setForm({ ...form, doctorName: available?.doctor.doctorName || '', slotId: available?.time.slotId ?? null, startTime: available?.time.startTime || '' })
      return
    }
    setNoPreference(false)
    const doctor = options?.doctors.find(item => item.doctorName === doctorName)
    const time = doctor?.availableTimes[0]
    setForm({ ...form, doctorName, slotId: time?.slotId ?? null, startTime: time?.startTime || '' })
  }

  function chooseTime(value: string) {
    const time = selectedDoctor?.availableTimes.find(item => `${item.slotId || 'walk-in'}|${item.startTime}` === value)
    if (time) setForm({ ...form, slotId: time.slotId, startTime: time.startTime })
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!form.doctorName || !form.startTime) { setError('Choose an available doctor and appointment time.'); return }
    setBusy(true); setError('')
    try {
      const response = await api.post('/api/appointments/walk-ins', form)
      onSaved(`Walk-in registered. Queue number ${response.data.queueNumber}.`)
    } catch (caught) { setError(requestMessage(caught)) }
    finally { setBusy(false) }
  }

  return <div className="slot-modal-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget && !busy) onClose() }}>
    <section className="slot-modal walk-in-modal" role="dialog" aria-modal="true" aria-labelledby="walk-in-title">
      <header><div><span className="eyebrow">Front desk check-in</span><h2 id="walk-in-title">Register walk-in patient</h2></div><button type="button" onClick={onClose} disabled={busy} aria-label="Close">×</button></header>
      <p className="walk-in-intro">Patient details are saved to the clinic patient list and the visit is added to today’s shared queue.</p>
      {error ? <div className="alert error">{error}</div> : null}
      <form className="walk-in-form" onSubmit={submit}>
        <fieldset><legend>Patient information</legend>
          <label><span>Full name</span><input required maxLength={150} value={form.fullName} onChange={e => setForm({ ...form, fullName: e.target.value })} /></label>
          <label><span>Phone number</span><input required minLength={5} maxLength={30} placeholder="012-345 6789" value={form.phone} onChange={e => setForm({ ...form, phone: e.target.value })} /></label>
          <label><span>IC number</span><input required pattern="[0-9]{6}-[0-9]{2}-[0-9]{4}" placeholder="YYMMDD-SS-NNNN" value={form.icNumber} onChange={e => setForm({ ...form, icNumber: e.target.value })} /></label>
          <label><span>Date of birth</span><input type="date" required max={new Date().toISOString().slice(0, 10)} value={form.dateOfBirth} onChange={e => setForm({ ...form, dateOfBirth: e.target.value })} /></label>
          <label><span>Gender</span><select required value={form.gender} onChange={e => setForm({ ...form, gender: e.target.value })}><option value="">Select gender</option><option value="FEMALE">Female</option><option value="MALE">Male</option><option value="OTHER">Other</option><option value="PREFER_NOT_TO_SAY">Prefer not to say</option></select></label>
          <label><span>Emergency contact</span><input minLength={5} maxLength={30} value={form.emergencyContact} onChange={e => setForm({ ...form, emergencyContact: e.target.value })} /></label>
          <label className="field-full"><span>Known allergies</span><textarea maxLength={1000} placeholder="Enter allergies, or leave blank if none are known" value={form.knownAllergies} onChange={e => setForm({ ...form, knownAllergies: e.target.value })} /></label>
        </fieldset>
        <fieldset><legend>Visit and queue</legend>
          <label><span>Arrival date</span><input type="date" required value={form.appointmentDate} onChange={e => setForm({ ...form, appointmentDate: e.target.value })} /></label>
          <label><span>Arrival time</span><input type="time" required value={form.arrivalTime} onChange={e => setForm({ ...form, arrivalTime: e.target.value })} /></label>
          <label className="field-full"><span>Reason for visit</span><textarea required maxLength={500} value={form.visitReason} onChange={e => setForm({ ...form, visitReason: e.target.value })} /></label>
          <label><span>Doctor preference</span><select required disabled={loadingOptions} value={noPreference ? '__ANY__' : form.doctorName} onChange={e => chooseDoctor(e.target.value)}><option value="__ANY__">No preference — assign earliest available doctor</option>{options?.doctors.map(doctor => <option key={doctor.doctorName} value={doctor.doctorName} disabled={!doctor.available}>{doctor.doctorName} — {doctor.available ? `${doctor.availableTimes.length} open slot${doctor.availableTimes.length === 1 ? '' : 's'}` : 'No open slots'}</option>)}</select></label>
          <label><span>Open slot</span><select required disabled={!selectedDoctor?.available} value={form.startTime ? `${form.slotId || 'walk-in'}|${form.startTime}` : ''} onChange={e => chooseTime(e.target.value)}><option value="">Select slot</option>{selectedDoctor?.availableTimes.map((time: AvailableTime) => <option key={`${time.slotId || 'walk-in'}-${time.startTime}`} value={`${time.slotId || 'walk-in'}|${time.startTime}`}>{readableTime(time.startTime)}–{readableTime(time.endTime)}</option>)}</select></label>
          {selectedDoctor?.available ? <p className="availability-note field-full">{noPreference ? <>The system will assign <strong>{selectedDoctor.doctorName}</strong>, the earliest available doctor.</> : <><strong>{selectedDoctor.doctorName}</strong> has open slots at {selectedDoctor.availableTimes.map(time => readableTime(time.startTime)).join(', ')}.</>}</p>
            : options && !loadingOptions ? <p className="availability-note field-full">No open slots for this date and arrival time. Walk-ins can only take a slot the clinic has created that no one has booked, so create one in Appointment slots first.</p> : null}
        </fieldset>
        <footer><button className="secondary" type="button" onClick={onClose} disabled={busy}>Cancel</button><button className="primary" disabled={busy || loadingOptions || !form.startTime}>{busy ? 'Registering…' : 'Register walk-in'}</button></footer>
      </form>
    </section>
  </div>
}
