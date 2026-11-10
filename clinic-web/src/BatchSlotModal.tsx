import { useMemo, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import { DAYS, SLOT_MINUTES, addSlotLength, parseHours, slotStartTimes } from './scheduleHours'
import type { ApiErrorBody, DoctorAccount, SlotBatchResult } from './types'

const APPOINTMENT_TYPES = ['General consultation', 'Follow-up', 'Health screening', 'Vaccination', 'Specialist consultation']
interface Row { key: number; doctorId: string; startTime: string; appointmentType: string }

function isoDate(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function lastDayOfMonth(date: string) {
  const [year, month] = date.split('-').map(Number)
  return isoDate(new Date(year, month, 0))
}

function displayTime(value: string) {
  const [hour, minute] = value.split(':').map(Number)
  return `${hour % 12 || 12}:${String(minute).padStart(2, '0')} ${hour >= 12 ? 'pm' : 'am'}`
}

/** Start times across the whole week: from the earliest opening to the latest closing. Each day's own hours are checked on save. */
function weekStartTimes(operatingHours?: string, breakHours?: string | null) {
  const hours = operatingHours ? parseHours(operatingHours, breakHours) : null
  const open = hours ? DAYS.filter(day => hours[day].open) : []
  if (!hours || !open.length) return slotStartTimes({ startTime: '08:00', endTime: '22:00' })
  const startTime = open.map(day => hours[day].start).sort()[0]
  const endTime = open.map(day => hours[day].end).sort().reverse()[0]
  return slotStartTimes({ startTime, endTime })
}

let nextKey = 1

/** Creates the same slots on every open day in a date range within one month. */
export function BatchSlotModal({ doctors, initialDate, operatingHours, breakHours, onClose, onSaved }: {
  doctors: DoctorAccount[]; initialDate: string; operatingHours?: string; breakHours?: string | null
  onClose: () => void; onSaved: () => void
}) {
  const today = isoDate(new Date())
  const startDate = initialDate < today ? today : initialDate
  const times = useMemo(() => weekStartTimes(operatingHours, breakHours), [operatingHours, breakHours])
  const activeDoctors = doctors.filter(doctor => doctor.active)
  const newRow = (): Row => ({ key: nextKey++, doctorId: activeDoctors[0]?.staffId || '', startTime: times[0] || '09:00', appointmentType: APPOINTMENT_TYPES[0] })
  const [from, setFrom] = useState(startDate)
  const [to, setTo] = useState(lastDayOfMonth(startDate))
  const [rows, setRows] = useState<Row[]>(() => [newRow()])
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [result, setResult] = useState<SlotBatchResult | null>(null)
  const [showAllSkipped, setShowAllSkipped] = useState(false)

  function changeFrom(value: string) {
    setFrom(value); setError('')
    if (!to || to < value || to.slice(0, 7) !== value.slice(0, 7)) setTo(lastDayOfMonth(value))
  }

  function updateRow(key: number, value: Partial<Row>) {
    setRows(current => current.map(row => row.key === key ? { ...row, ...value } : row)); setError('')
  }

  function problem() {
    if (!from || !to) return 'Choose a start and end date.'
    if (to < from) return 'The end date must be on or after the start date.'
    if (from.slice(0, 7) !== to.slice(0, 7)) return 'Choose dates within one month, for example 1 to 31 December.'
    if (rows.some(row => !row.doctorId)) return 'Choose a doctor for every slot.'
    const seen = new Set<string>()
    for (const row of rows) {
      const key = `${row.doctorId} ${row.startTime}`
      if (seen.has(key)) {
        const name = activeDoctors.find(doctor => doctor.staffId === row.doctorId)?.fullName || 'A doctor'
        return `${name} has the ${displayTime(row.startTime)} slot twice. Remove one of them.`
      }
      seen.add(key)
    }
    return ''
  }

  async function save(event: FormEvent) {
    event.preventDefault()
    const issue = problem()
    if (issue) { setError(issue); return }
    setBusy(true); setError('')
    try {
      const response = await api.post<SlotBatchResult>('/api/clinic-slots/batch', {
        from, to, slots: rows.map(({ doctorId, startTime, appointmentType }) => ({ doctorId, startTime, appointmentType })),
      })
      setResult(response.data)
      onSaved()
    } catch (caught) {
      setError(axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'The slots could not be created.' : 'The slots could not be created.')
    } finally { setBusy(false) }
  }

  const skippedShown = result ? (showAllSkipped ? result.skippedReasons : result.skippedReasons.slice(0, 8)) : []
  const dayCount = from && to && to >= from ? Math.round((new Date(`${to}T00:00:00`).getTime() - new Date(`${from}T00:00:00`).getTime()) / 86400000) + 1 : 0
  return <div className="slot-modal-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget && !busy) onClose() }}>
    <section className="slot-modal batch-slot-modal" role="dialog" aria-modal="true" aria-labelledby="batch-slot-title">
      <header><div><span className="eyebrow">Batch create</span><h2 id="batch-slot-title">Create slots for many days</h2><p className="batch-subtitle">Each slot is repeated on every open day in the range. Slots last {SLOT_MINUTES} minutes.</p></div><button type="button" onClick={onClose} disabled={busy} aria-label="Close">×</button></header>
      {result ? <div className="batch-result">
        <div className="batch-result-summary" role="status"><strong>{result.created}</strong><span>slot{result.created === 1 ? '' : 's'} created</span>{result.skipped ? <><strong className="muted">{result.skipped}</strong><span>skipped</span></> : null}</div>
        {result.skippedReasons.length ? <div className="batch-skipped"><p>Skipped because the clinic is closed or the time does not fit that day's hours:</p>
          <ul>{skippedShown.map(reason => <li key={reason}>{reason}</li>)}</ul>
          {result.skippedReasons.length > 8 ? <button type="button" className="text-button" onClick={() => setShowAllSkipped(!showAllSkipped)}>{showAllSkipped ? 'Show fewer' : `Show all ${result.skippedReasons.length}`}</button> : null}</div> : null}
        <footer><button className="primary" type="button" onClick={onClose}>Done</button></footer>
      </div> : <form className="batch-slot-form" onSubmit={save}>
        <section className="batch-section">
          <h3>Dates</h3>
          <div className="batch-dates">
            <label><span>From *</span><input type="date" required min={today} value={from} onChange={event => changeFrom(event.target.value)} /></label>
            <label><span>To *</span><input type="date" required min={from} max={from ? lastDayOfMonth(from) : undefined} value={to} onChange={event => { setTo(event.target.value); setError('') }} /></label>
          </div>
          <p className="batch-hint">Both dates must be in the same month. Days the clinic is closed, including special dates, are skipped, and so is any slot outside that day's hours or during lunch.</p>
        </section>
        <section className="batch-section">
          <h3>Slots to repeat each day</h3>
          <div className="batch-table" role="table" aria-label="Slots to repeat">
            <div className="batch-row batch-row-head" role="row"><span role="columnheader">#</span><span role="columnheader">Doctor *</span><span role="columnheader">Time *</span><span role="columnheader">Appointment type *</span><span role="columnheader"><span className="sr-only">Remove</span></span></div>
            {rows.map((row, index) => <div className="batch-row" role="row" key={row.key}>
              <span className="batch-index" role="cell">{index + 1}</span>
              <select role="cell" aria-label={`Slot ${index + 1} doctor`} required value={row.doctorId} onChange={event => updateRow(row.key, { doctorId: event.target.value })}>
                <option value="">Select doctor</option>{activeDoctors.map(doctor => <option key={doctor.staffId} value={doctor.staffId}>{doctor.fullName}</option>)}
              </select>
              <select role="cell" aria-label={`Slot ${index + 1} time`} value={row.startTime} onChange={event => updateRow(row.key, { startTime: event.target.value })}>
                {times.map(time => <option key={time} value={time}>{displayTime(time)} – {displayTime(addSlotLength(time))}</option>)}
              </select>
              <select role="cell" aria-label={`Slot ${index + 1} appointment type`} value={row.appointmentType} onChange={event => updateRow(row.key, { appointmentType: event.target.value })}>
                {APPOINTMENT_TYPES.map(type => <option key={type}>{type}</option>)}
              </select>
              <button type="button" role="cell" className="batch-remove" aria-label={`Remove slot ${index + 1}`} title="Remove this slot" disabled={rows.length === 1} onClick={() => setRows(current => current.filter(item => item.key !== row.key))}>×</button>
            </div>)}
            <button type="button" className="batch-add" onClick={() => setRows(current => [...current, newRow()])}><span aria-hidden="true">+</span> Add another slot</button>
          </div>
        </section>
        {error ? <div className="alert error" role="alert">{error}</div> : null}
        <footer>
          <p className="batch-summary">{dayCount ? <>{rows.length} slot{rows.length === 1 ? '' : 's'} × {dayCount} day{dayCount === 1 ? '' : 's'} · up to <strong>{rows.length * dayCount}</strong> slots</> : 'Choose the dates'}</p>
          <button className="secondary" type="button" onClick={onClose} disabled={busy}>Cancel</button>
          <button className="primary" disabled={busy || !activeDoctors.length}>{busy ? 'Creating…' : 'Create slots'}</button>
        </footer>
      </form>}
    </section>
  </div>
}
