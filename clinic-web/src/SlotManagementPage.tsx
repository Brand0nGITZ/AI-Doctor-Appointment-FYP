import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import { ClinicLayout } from './ClinicLayout'
import { WalkInRegistrationModal } from './WalkInRegistrationModal'
import { BatchSlotModal } from './BatchSlotModal'
import { useAuth } from './AuthContext'
import { SLOT_MINUTES, addSlotLength, hoursForDate, hoursLabel, slotStartTimes } from './scheduleHours'
import type { ApiErrorBody, AppointmentSlot, AppointmentSlotInput, ClinicScheduleException, DoctorAccount, QueueAppointment } from './types'

const weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
const defaultForm: AppointmentSlotInput = {
  date: '', startTime: '09:00', endTime: '09:20', doctorId: '', doctorName: '', capacity: 1,
  appointmentType: 'General consultation', available: true,
}

function isoDate(date: Date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function monthRange(month: Date) {
  return { from: isoDate(new Date(month.getFullYear(), month.getMonth(), 1)), to: isoDate(new Date(month.getFullYear(), month.getMonth() + 1, 0)) }
}

function calendarDays(month: Date) {
  const first = new Date(month.getFullYear(), month.getMonth(), 1)
  const mondayOffset = (first.getDay() + 6) % 7
  const start = new Date(first)
  start.setDate(first.getDate() - mondayOffset)
  return Array.from({ length: 42 }, (_, index) => {
    const date = new Date(start); date.setDate(start.getDate() + index); return date
  })
}

function displayTime(value: string) {
  const [hour, minute] = value.slice(0, 5).split(':').map(Number)
  const period = hour >= 12 ? 'pm' : 'am'
  return `${hour % 12 || 12}:${String(minute).padStart(2, '0')} ${period}`
}

function errorMessage(caught: unknown) {
  return axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'The slot request could not be completed.' : 'The slot request could not be completed.'
}

/** The reasons a clinic can give when it cancels a booking. Must match AppointmentService.CANCELLATION_REASONS. */
const CANCELLATION_REASONS = ['Doctor unavailable', 'Clinic emergency closure', 'Staff meeting or training',
  'Equipment or facility problem', 'Schedule change', 'Other']

/** Clinics may cancel an online booking only until 1 hour before it starts. Returned as "HH:MM". */
function cancelCutoff(appointment: QueueAppointment) {
  const [hour, minute] = appointment.startTime.slice(0, 5).split(':').map(Number)
  const total = hour * 60 + minute - 60
  return `${String(Math.floor(Math.max(0, total) / 60)).padStart(2, '0')}:${String(Math.max(0, total) % 60).padStart(2, '0')}`
}

function clinicCancelState(appointment: QueueAppointment): 'open' | 'closed' | 'none' {
  if ((appointment.status !== 'WAITING' && appointment.status !== 'PENDING_REVIEW') || appointment.attendanceCheckedInAt) return 'none'
  if (appointment.bookingSource !== 'ONLINE') return 'open'
  const start = new Date(`${appointment.date}T${appointment.startTime.slice(0, 5)}:00`)
  return Date.now() < start.getTime() - 60 * 60 * 1000 ? 'open' : 'closed'
}

export function SlotManagementPage() {
  const { profile } = useAuth()
  const today = useMemo(() => new Date(), [])
  const todayKey = useMemo(() => isoDate(today), [today])
  const [month, setMonth] = useState(() => new Date(today.getFullYear(), today.getMonth(), 1))
  const [selectedDate, setSelectedDate] = useState(() => isoDate(today))
  const [slots, setSlots] = useState<AppointmentSlot[]>([])
  const [appointments, setAppointments] = useState<QueueAppointment[]>([])
  const [scheduleExceptions, setScheduleExceptions] = useState<ClinicScheduleException[]>([])
  const [doctors, setDoctors] = useState<DoctorAccount[]>([])
  const [loading, setLoading] = useState(true)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [mode, setMode] = useState<'create' | 'edit' | 'delete' | null>(null)
  const [selectedSlot, setSelectedSlot] = useState<AppointmentSlot | null>(null)
  const [form, setForm] = useState<AppointmentSlotInput>({ ...defaultForm, date: selectedDate })
  const [busy, setBusy] = useState(false)
  const [walkInOpen, setWalkInOpen] = useState(false)
  const [batchOpen, setBatchOpen] = useState(false)
  const [reviewing, setReviewing] = useState<{ appointment: QueueAppointment; action: 'approve' | 'reject' | 'cancel' } | null>(null)
  const [decisionReason, setDecisionReason] = useState('')
  const [cancelCategory, setCancelCategory] = useState('')
  const range = useMemo(() => monthRange(month), [month])

  const loadDoctors = useCallback(async () => {
    try {
      const response = await api.get<DoctorAccount[]>('/api/clinic/doctors')
      setDoctors(response.data.filter(doctor => doctor.active))
    } catch (caught) { setError(errorMessage(caught)) }
  }, [])

  const loadSlots = useCallback(async (showLoading = true) => {
    if (showLoading) setLoading(true)
    setError('')
    try {
      const [slotResponse, appointmentResponse, scheduleResponse] = await Promise.all([
        api.get<AppointmentSlot[]>('/api/clinic-slots', { params: range }),
        api.get<QueueAppointment[]>('/api/appointments', { params: range }),
        api.get<ClinicScheduleException[]>('/api/clinic-schedule-exceptions', { params: range }),
      ])
      setSlots(slotResponse.data); setAppointments(appointmentResponse.data); setScheduleExceptions(scheduleResponse.data)
    } catch (caught) { setError(errorMessage(caught)) }
    finally { setLoading(false) }
  }, [range])

  useEffect(() => {
    void loadSlots(); void loadDoctors()
    const refresh = () => { if (document.visibilityState === 'visible') { void loadSlots(false); void loadDoctors() } }
    const refreshDoctors = () => { void loadDoctors() }
    const timer = window.setInterval(refresh, 5000)
    window.addEventListener('focus', refresh)
    window.addEventListener('storage', refreshDoctors)
    window.addEventListener('carelink:doctors-updated', refreshDoctors)
    document.addEventListener('visibilitychange', refresh)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener('focus', refresh)
      window.removeEventListener('storage', refreshDoctors)
      window.removeEventListener('carelink:doctors-updated', refreshDoctors)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [loadSlots, loadDoctors])

  useEffect(() => {
    if (mode !== 'create' || doctors.length === 0) return
    const selectedDoctor = doctors.find(doctor => doctor.staffId === form.doctorId)
    if (!selectedDoctor) setForm(current => ({ ...current, doctorId: doctors[0].staffId, doctorName: doctors[0].fullName }))
  }, [doctors, form.doctorId, mode])

  const cells = useMemo(() => calendarDays(month), [month])
  const countByDate = useMemo(() => {
    const counts = new Map<string, number>()
    for (const slot of slots) counts.set(slot.date, (counts.get(slot.date) || 0) + 1)
    return counts
  }, [slots])
  const dailySlots = useMemo(() => slots.filter(slot => slot.date === selectedDate), [slots, selectedDate])
  const dailyAppointments = useMemo(() => appointments.filter(appointment => appointment.date === selectedDate), [appointments, selectedDate])
  const orderedDailyAppointments = useMemo(() => [...dailyAppointments].sort((left, right) =>
    left.startTime.localeCompare(right.startTime) || left.queueNumber - right.queueNumber), [dailyAppointments])
  const selectedDateIsPast = selectedDate < todayKey
  const selectedHours = hoursForDate(selectedDate, profile?.operatingHours, profile?.breakHours, scheduleExceptions)
  const selectedDateIsClosed = !selectedHours
  const formStarts = slotStartTimes(hoursForDate(form.date || selectedDate, profile?.operatingHours, profile?.breakHours, scheduleExceptions))

  function changeMonth(offset: number) {
    const next = new Date(month.getFullYear(), month.getMonth() + offset, 1)
    setMonth(next); setSelectedDate(isoDate(next)); setNotice('')
  }

  function openCreate() {
    if (selectedDateIsPast || selectedDateIsClosed) return
    const startTime = slotStartTimes(selectedHours)[0] || '09:00'
    setSelectedSlot(null); setForm({ ...defaultForm, date: selectedDate, startTime, endTime: addSlotLength(startTime),
      doctorId: doctors[0]?.staffId || '', doctorName: doctors[0]?.fullName || '' }); setError(''); setMode('create')
  }
  function openEdit(slot: AppointmentSlot) {
    setSelectedSlot(slot)
    setForm({ date: slot.date, startTime: slot.startTime.slice(0, 5), endTime: slot.endTime.slice(0, 5), doctorId: slot.doctorId || '', doctorName: slot.doctorName, capacity: slot.capacity, appointmentType: slot.appointmentType, available: slot.available })
    setError(''); setMode('edit')
  }
  function openDelete(slot: AppointmentSlot) { setSelectedSlot(slot); setError(''); setMode('delete') }
  function closeEditor() { if (!busy) { setMode(null); setSelectedSlot(null); setError('') } }

  async function save(event: FormEvent) {
    event.preventDefault()
    if (form.date < todayKey) { setError('Past dates are view-only. Choose today or a future date.'); return }
    if (!formStarts.includes(form.startTime)) {
      setError(formStarts.length ? 'Choose a start time on the hour or half hour, within opening hours and outside lunch.' : 'The clinic is closed on this date.')
      return
    }
    setBusy(true); setError(''); setNotice('')
    try {
      const publishedSlot = { ...form, endTime: addSlotLength(form.startTime) }
      if (mode === 'edit' && selectedSlot) await api.put(`/api/clinic-slots/${selectedSlot.id}`, publishedSlot)
      else await api.post('/api/clinic-slots', publishedSlot)
      setNotice(mode === 'edit' ? 'Slot updated successfully.' : 'Slot created successfully.')
      setMode(null); await loadSlots()
    } catch (caught) { setError(errorMessage(caught)) }
    finally { setBusy(false) }
  }

  async function remove() {
    if (!selectedSlot) return
    setBusy(true); setError(''); setNotice('')
    try {
      await api.delete(`/api/clinic-slots/${selectedSlot.id}`)
      setNotice('Slot deleted successfully.'); setMode(null); setSelectedSlot(null); await loadSlots()
    } catch (caught) { setError(errorMessage(caught)) }
    finally { setBusy(false) }
  }

  function openReview(appointment: QueueAppointment, action: 'approve' | 'reject' | 'cancel') {
    setReviewing({ appointment, action }); setDecisionReason(''); setCancelCategory(''); setError('')
  }

  async function reviewAppointment() {
    if (!reviewing) return
    const { appointment, action } = reviewing
    if (action === 'cancel' && !cancelCategory) { setError('Choose a cancellation reason.'); return }
    if (action !== 'approve' && !decisionReason.trim()) { setError('Enter a clear reason for the patient.'); return }
    setBusy(true)
    setError(''); setNotice('')
    try {
      await api.patch(`/api/appointments/${appointment.id}/${action}`, action === 'cancel'
        ? { category: cancelCategory, reason: decisionReason.trim() }
        : { reason: decisionReason.trim() })
      setNotice(action === 'approve' ? 'Appointment approved and added to the doctor queue.' : `Appointment ${action === 'reject' ? 'rejected' : 'cancelled'}.`)
      setReviewing(null); setDecisionReason(''); await loadSlots(false)
    } catch (caught) { setError(errorMessage(caught)) }
    finally { setBusy(false) }
  }

  const selectedLabel = new Intl.DateTimeFormat('en-MY', { weekday: 'long', day: 'numeric', month: 'long' }).format(new Date(`${selectedDate}T00:00:00`))

  return <ClinicLayout>
    <section className="slots-page">
      <header className="slots-header">
        <div><h1>Appointment slots</h1><p>Create, edit and remove patient appointment times.</p></div>
        <div className="slots-header-actions">{!selectedDateIsPast && !selectedDateIsClosed ? <button className="secondary" type="button" onClick={() => setWalkInOpen(true)}>Register walk-in</button> : null}<button className="secondary" type="button" onClick={() => { setNotice(''); setBatchOpen(true) }}>Batch create slots</button>{!selectedDateIsPast && !selectedDateIsClosed ? <button className="primary add-slot" type="button" onClick={openCreate}><span>+</span> Add slot</button> : null}</div>
      </header>
      {notice ? <div className="alert success slots-alert">{notice}</div> : null}
      {error && mode === null ? <div className="alert error slots-alert">{error}</div> : null}
      <div className="slot-workspace">
        <section className="calendar-card" aria-label="Appointment slot calendar">
          <header className="calendar-toolbar">
            <button type="button" onClick={() => changeMonth(-1)} aria-label="Previous month">‹</button>
            <h2>{new Intl.DateTimeFormat('en-MY', { month: 'long', year: 'numeric' }).format(month)}</h2>
            <button type="button" onClick={() => changeMonth(1)} aria-label="Next month">›</button>
          </header>
          <div className="calendar-grid weekday-row">{weekdays.map(day => <span key={day}>{day}</span>)}</div>
          <div className="calendar-grid month-grid">
            {cells.map(date => {
              const dateKey = isoDate(date); const count = countByDate.get(dateKey) || 0
              const outside = date.getMonth() !== month.getMonth(); const selected = dateKey === selectedDate
              return <button type="button" key={dateKey} onClick={() => { setSelectedDate(dateKey); setError(''); setNotice('') }} className={`${outside ? 'outside ' : ''}${selected ? 'selected' : ''}`} aria-pressed={selected}>
                <span>{date.getDate()}</span>{count ? <small>{count} slot{count > 1 ? 's' : ''}</small> : null}
              </button>
            })}
          </div>
        </section>
        <aside className="daily-panel">
          <header><div><span className="eyebrow">Selected date</span><h2>{selectedLabel}</h2></div><strong>{dailyAppointments.length} patient{dailyAppointments.length === 1 ? '' : 's'}</strong></header>
          {loading ? <div className="slot-empty"><span className="slot-loader" />Loading slots…</div>
            : dailySlots.length === 0 ? <div className="slot-empty"><span className="empty-calendar">□</span><h3>{selectedDateIsPast || selectedDateIsClosed ? 'No slots' : 'No slots yet'}</h3>{selectedDateIsClosed && !selectedDateIsPast ? <p>Clinic closed on this date. Change the schedule from Clinic profile.</p> : !selectedDateIsPast ? <><p>Open {selectedHours ? hoursLabel(selectedHours) : ''}. Create availability for this date.</p><button type="button" onClick={openCreate}>+ Add a slot</button></> : null}</div>
            : <div className="daily-list">{dailySlots.map(slot => <article className={slot.available ? '' : 'unavailable'} key={slot.id}>
                <div className="slot-time"><strong>{displayTime(slot.startTime)}</strong><span>to {displayTime(slot.endTime)}</span></div>
                <div className="slot-details"><strong>{slot.doctorName}</strong><span>{slot.appointmentType}</span><small>{slot.bookedCount}/{slot.capacity} booked · {slot.bookedCount >= slot.capacity ? 'Full' : slot.available ? 'Open for booking' : 'Booking blocked'}</small></div>
                {!selectedDateIsPast && <div className="slot-actions"><button type="button" onClick={() => openEdit(slot)}>Edit</button><button className="danger-text" type="button" onClick={() => openDelete(slot)}>Delete</button></div>}
              </article>)}</div>}
        </aside>
      </div>
      <section className="patient-queue-card">
        <header><div><span className="eyebrow">Shared appointment queue</span><h2>{selectedLabel}</h2></div><strong>{orderedDailyAppointments.length} patient{orderedDailyAppointments.length === 1 ? '' : 's'}</strong></header>
        {loading ? <div className="slot-empty"><span className="slot-loader" />Loading queue…</div>
          : orderedDailyAppointments.length === 0 ? <div className="slot-empty"><h3>No patients in this queue</h3><p>Online bookings and registered walk-ins will appear here.</p></div>
          : <div className="patient-queue-list">{orderedDailyAppointments.map(appointment => <article key={appointment.id}>
              <div className="queue-number">Q{appointment.queueNumber}</div>
              <div className="queue-time"><strong>{displayTime(appointment.startTime)}</strong><span>to {displayTime(appointment.endTime)}</span></div>
              <div className="queue-patient"><strong>{appointment.patientName}</strong><span>{appointment.visitReason}</span></div>
              <div className="queue-doctor"><strong>{appointment.doctorName}</strong><span>{appointment.attendanceCheckedInAt ? '✓ Attendance confirmed' : appointment.bookingSource === 'WALK_IN' ? 'Walk-in' : 'Awaiting QR check-in'}</span></div>
              <span className={`queue-status ${appointment.status.toLowerCase().replaceAll('_', '-')}`}>{appointment.status.replaceAll('_', ' ')}</span>
              <div className="appointment-review-actions">{(() => {
                const cancel = clinicCancelState(appointment)
                return cancel === 'open' ? <button className="appointment-action cancel" type="button" onClick={() => openReview(appointment, 'cancel')}>Cancel appointment</button>
                  : cancel === 'closed' ? <span className="cancel-closed" title="Clinics can only cancel an online booking at least 1 hour before it starts.">Cancellation closed</span> : null
              })()}</div>
            </article>)}</div>}
      </section>
    </section>

    {mode === 'create' || mode === 'edit' ? <div className="slot-modal-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget) closeEditor() }}>
      <section className="slot-modal" role="dialog" aria-modal="true" aria-labelledby="slot-editor-title">
        <header><div><span className="eyebrow">{mode === 'create' ? 'Create new slot' : 'Edit selected slot'}</span><h2 id="slot-editor-title">Manage appointment slot</h2></div><button type="button" onClick={closeEditor} aria-label="Close">×</button></header>
        {error ? <div className="alert error">{error}</div> : null}
        <form className="slot-form" onSubmit={save}>
          <label><span>Date</span><input type="date" required min={todayKey} value={form.date} onChange={e => setForm({ ...form, date: e.target.value })} /></label>
          <label><span>Doctor</span><select required value={form.doctorId} onChange={e => { const doctor = doctors.find(item => item.staffId === e.target.value); setForm({ ...form, doctorId: e.target.value, doctorName: doctor?.fullName || '' }) }}><option value="">Select doctor</option>{doctors.map(doctor => <option key={doctor.staffId} value={doctor.staffId}>{doctor.fullName} — {doctor.speciality}</option>)}</select>{doctors.length === 0 && <small>Create a doctor account first.</small>}</label>
          <label><span>Start time *</span><select required value={form.startTime} onChange={e => setForm({ ...form, startTime: e.target.value, endTime: addSlotLength(e.target.value) })}>{!formStarts.includes(form.startTime) ? <option value={form.startTime} disabled>{displayTime(form.startTime)} (choose a new time)</option> : null}{formStarts.map(time => <option key={time} value={time}>{displayTime(time)}</option>)}</select><small className="field-helper">On the hour or half hour, outside lunch.</small></label>
          <label><span>End time</span><input value={displayTime(addSlotLength(form.startTime))} readOnly aria-readonly="true" /><small className="field-helper">Every slot lasts {SLOT_MINUTES} minutes.</small></label>
          <label><span>Appointment type</span><select value={form.appointmentType} onChange={e => setForm({ ...form, appointmentType: e.target.value })}><option>General consultation</option><option>Follow-up</option><option>Health screening</option><option>Vaccination</option><option>Specialist consultation</option></select></label>
          <label className="availability-toggle allow-booking-toggle"><span><strong>Allow booking</strong><small>Untick to block this slot, for example for an emergency or a staff meeting. Patients cannot select it; anyone already booked keeps their appointment.</small></span><input type="checkbox" checked={form.available} onChange={e => setForm({ ...form, available: e.target.checked })} /></label>
          <p className="live-note">{form.available ? 'Saved slots appear straight away in the patient app.' : 'This slot will be hidden from patients until booking is allowed again.'}</p>
          <footer><button className="secondary" type="button" onClick={closeEditor}>Cancel</button><button className="primary" disabled={busy}>{busy ? 'Saving…' : mode === 'create' ? 'Create slot' : 'Save changes'}</button></footer>
        </form>
      </section>
    </div> : null}

    {mode === 'delete' && selectedSlot ? <div className="slot-modal-backdrop" role="presentation">
      <section className="slot-modal delete-modal" role="alertdialog" aria-modal="true" aria-labelledby="delete-slot-title">
        <span className="delete-symbol">!</span><h2 id="delete-slot-title">Delete appointment slot?</h2><p>{selectedLabel}, {displayTime(selectedSlot.startTime)}–{displayTime(selectedSlot.endTime)} with {selectedSlot.doctorName} will be removed permanently.</p>
        {selectedSlot.bookedCount > 0 ? <div className="alert error">This slot has {selectedSlot.bookedCount} booking{selectedSlot.bookedCount > 1 ? 's' : ''} and cannot be deleted.</div> : null}
        {error ? <div className="alert error">{error}</div> : null}
        <footer><button className="secondary" type="button" onClick={closeEditor}>Cancel</button><button className="danger-button" type="button" disabled={busy || selectedSlot.bookedCount > 0} onClick={remove}>{busy ? 'Deleting…' : 'Delete slot'}</button></footer>
      </section>
    </div> : null}
    {reviewing ? <div className="slot-modal-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget && !busy) setReviewing(null) }}>
      <section className={`slot-modal appointment-decision-modal ${reviewing.action}`} role="dialog" aria-modal="true" aria-labelledby="appointment-decision-title">
        <header><div><span className="eyebrow">Appointment review</span><h2 id="appointment-decision-title">{reviewing.action === 'approve' ? 'Approve this appointment?' : reviewing.action === 'reject' ? 'Reject this request?' : 'Cancel this appointment?'}</h2></div><button type="button" disabled={busy} onClick={() => setReviewing(null)} aria-label="Close">×</button></header>
        <div className="decision-patient-summary"><span>Q{reviewing.appointment.queueNumber}</span><div><strong>{reviewing.appointment.patientName}</strong><small>{displayTime(reviewing.appointment.startTime)}–{displayTime(reviewing.appointment.endTime)} · {reviewing.appointment.doctorName}</small><p>{reviewing.appointment.visitReason}</p></div></div>
        {reviewing.action === 'approve' ? <div className="decision-guidance approve">The patient will see the approved status and receive their attendance QR in the mobile app.</div> : <>{reviewing.action === 'cancel' ? <>
          <div className="decision-guidance cancel">The patient is notified in the app with your reason and message. Their slot reopens, and they can book another time from the app. If they paid in advance, arrange the refund at the counter.{reviewing.appointment.bookingSource === 'ONLINE' ? <> Online bookings can only be cancelled until <strong>{displayTime(cancelCutoff(reviewing.appointment))}</strong>, 1 hour before the appointment.</> : null}</div>
          <label className="decision-message"><span>Cancellation reason *</span><select required value={cancelCategory} onChange={event => { setCancelCategory(event.target.value); setError('') }}><option value="">Choose a reason</option>{CANCELLATION_REASONS.map(reason => <option key={reason} value={reason}>{reason}</option>)}</select></label>
        </> : null}<label className="decision-message"><span>Message to patient *</span><textarea autoFocus={reviewing.action !== 'cancel'} maxLength={reviewing.action === 'cancel' ? 440 : 500} required value={decisionReason} onChange={event => { setDecisionReason(event.target.value); setError('') }} placeholder={reviewing.action === 'reject' ? 'Explain why this appointment cannot be accepted and what the patient should do next.' : 'For example: The doctor is unavailable due to an emergency. Please book another time in the app.'} /><small>{decisionReason.length}/{reviewing.action === 'cancel' ? 440 : 500} · This message is shown in the patient app.</small></label></>}
        {error ? <div className="alert error">{error}</div> : null}
        <footer><button className="secondary" type="button" disabled={busy} onClick={() => setReviewing(null)}>Go back</button><button className={reviewing.action === 'approve' ? 'primary' : 'danger-button'} type="button" disabled={busy} onClick={() => void reviewAppointment()}>{busy ? 'Saving…' : reviewing.action === 'approve' ? 'Approve appointment' : reviewing.action === 'reject' ? 'Reject appointment' : 'Cancel appointment'}</button></footer>
      </section>
    </div> : null}
    {batchOpen ? <BatchSlotModal doctors={doctors} initialDate={selectedDate} operatingHours={profile?.operatingHours} breakHours={profile?.breakHours} onClose={() => setBatchOpen(false)} onSaved={() => void loadSlots()} /> : null}
    {walkInOpen ? <WalkInRegistrationModal selectedDate={selectedDate} onClose={() => setWalkInOpen(false)} onSaved={message => { setWalkInOpen(false); setNotice(message); void loadSlots() }} /> : null}
  </ClinicLayout>
}
