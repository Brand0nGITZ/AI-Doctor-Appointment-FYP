import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import axios from 'axios'
import { api } from './api'
import { ConsultationMedicalReports } from './ConsultationMedicalReports'
import { DoctorLayout } from './DoctorLayout'
import { openFileInNewTab } from './openFileInNewTab'
import type { ApiErrorBody, DoctorMedicalReport, MedicationOption, Treatment, TreatmentCatalog, TreatmentInput } from './types'

const money = new Intl.NumberFormat('en-MY', { style: 'currency', currency: 'MYR' })

function message(caught: unknown) {
  return axios.isAxiosError<ApiErrorBody>(caught)
    ? caught.response?.data?.message || 'The consultation could not be completed.'
    : 'The consultation could not be completed.'
}

function consultationForm(catalog: TreatmentCatalog): TreatmentInput {
  const patient = catalog.patients[0]
  const medication = catalog.medications[0]
  return {
    appointmentId: patient.appointmentId, patientReference: patient.reference, patientName: patient.name,
    doctorName: patient.doctorName, visitDate: patient.appointmentDate, diagnosis: '', clinicalNotes: '', consultationFee: 50,
    prescriptions: medication ? [{ medicationCode: medication.code, dosage: medication.dosages[0], quantity: 1 }] : [],
  }
}

/** The usual reminder times for a dosage, the same rule as MedicationSchedule.java. "When required" has none. */
export function usualReminderTimes(dosage: string): string[] {
  if (dosage.includes('three times daily')) return ['08:00', '14:00', '20:00']
  if (dosage.includes('twice daily')) return ['08:00', '20:00']
  if (dosage.includes('once daily')) return ['08:00']
  if (dosage.includes('at night')) return ['21:00']
  return []
}

/**
 * While typing, the box may be empty: turning "" into 0 straight away left a 0 that the next digits were added to
 * ("020"). Leaving the box shows the last valid quantity again, and saving refuses an empty box.
 */
export function QuantityInput({ value, onChange }: { value: number; onChange: (quantity: number) => void }) {
  const [draft, setDraft] = useState<string | null>(null)
  return <input type="number" min="1" max="500" required value={draft ?? value}
    onChange={event => { setDraft(event.target.value); if (event.target.value !== '') onChange(Number(event.target.value)) }}
    onBlur={() => setDraft(null)} />
}

export function TreatmentManagementPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const appointmentId = searchParams.get('appointmentId')
  const [catalog, setCatalog] = useState<TreatmentCatalog | null>(null)
  const [form, setForm] = useState<TreatmentInput | null>(null)
  const [completed, setCompleted] = useState<Treatment | null>(null)
  const [loading, setLoading] = useState(Boolean(appointmentId))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [reports, setReports] = useState<DoctorMedicalReport[]>([])
  const [reportError, setReportError] = useState('')
  const [openingReport, setOpeningReport] = useState('')

  useEffect(() => {
    if (!appointmentId) return
    let active = true
    setLoading(true); setError('')
    Promise.allSettled([
      api.get<TreatmentCatalog>('/api/treatments/catalog', { params: { appointmentId } }),
      api.get<DoctorMedicalReport[]>(`/api/doctor-consultations/${appointmentId}/medical-reports`),
    ]).then(([catalogResult, reportResult]) => {
      if (!active) return
      if (catalogResult.status === 'fulfilled') {
        setCatalog(catalogResult.value.data); setForm(consultationForm(catalogResult.value.data))
      } else setError(message(catalogResult.reason))
      if (reportResult.status === 'fulfilled') setReports(reportResult.value.data)
      else {
        const detail = axios.isAxiosError<ApiErrorBody>(reportResult.reason) ? reportResult.reason.response?.data?.message : undefined
        setReportError(detail || 'Medical reports could not be loaded.')
      }
    }).finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [appointmentId])

  const patient = catalog?.patients[0]
  const medicineByCode = useMemo(() => new Map(catalog?.medications.map(item => [item.code, item]) || []), [catalog])
  const medicationSubtotal = useMemo(() => form?.prescriptions.reduce((total, item) => {
    const medication = medicineByCode.get(item.medicationCode)
    return total + (medication?.unitPrice || 0) * item.quantity
  }, 0) || 0, [form?.prescriptions, medicineByCode])
  const total = medicationSubtotal + (form?.consultationFee || 0)

  function changeMedication(index: number, code: string) {
    if (!form) return
    const medication = medicineByCode.get(code)
    const prescriptions = [...form.prescriptions]
    prescriptions[index] = { medicationCode: code, dosage: medication?.dosages[0] || '', quantity: prescriptions[index].quantity }
    setForm({ ...form, prescriptions })
  }

  function changePrescription(index: number, field: 'dosage' | 'quantity', value: string | number) {
    if (!form) return
    const prescriptions = [...form.prescriptions]
    // A new dosage can mean a different number of doses a day, so its times start from the usual ones.
    prescriptions[index] = { ...prescriptions[index], [field]: value, ...(field === 'dosage' ? { reminderTimes: undefined } : {}) }
    setForm({ ...form, prescriptions })
  }

  function changeReminderTime(index: number, timeIndex: number, value: string) {
    if (!form) return
    const prescriptions = [...form.prescriptions]
    const item = prescriptions[index]
    const reminderTimes = [...(item.reminderTimes ?? usualReminderTimes(item.dosage))]
    reminderTimes[timeIndex] = value
    prescriptions[index] = { ...item, reminderTimes }
    setForm({ ...form, prescriptions })
  }

  function addMedication() {
    if (!form || !catalog) return
    const unused = catalog.medications.find(option => !form.prescriptions.some(item => item.medicationCode === option.code))
    if (!unused) { setError('All available medications are already included.'); return }
    setForm({ ...form, prescriptions: [...form.prescriptions, { medicationCode: unused.code, dosage: unused.dosages[0], quantity: 1 }] })
    setError('')
  }

  function removeMedication(index: number) {
    if (!form) return
    setForm({ ...form, prescriptions: form.prescriptions.filter((_, itemIndex) => itemIndex !== index) })
  }

  async function completeConsultation(event: FormEvent) {
    event.preventDefault()
    if (!form) return
    if (new Set(form.prescriptions.map(item => item.medicationCode)).size !== form.prescriptions.length) {
      setError('Each medication can only be added once.'); return
    }
    setBusy(true); setError('')
    try { setCompleted((await api.post<Treatment>('/api/treatments', form)).data) }
    catch (caught) { setError(message(caught)) }
    finally { setBusy(false) }
  }

  async function openReport(report: DoctorMedicalReport) {
    if (!appointmentId) return
    setOpeningReport(report.id); setReportError('')
    try {
      const response = await api.get<Blob>(`/api/doctor-consultations/${appointmentId}/medical-reports/${report.id}/file`, { responseType: 'blob' })
      if (!openFileInNewTab(response.data)) setReportError('Allow pop-ups to open the original medical report.')
    } catch (caught) {
      const detail = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message : undefined
      setReportError(detail || 'The report could not be opened.')
    } finally { setOpeningReport('') }
  }

  if (!appointmentId) return <DoctorLayout><section className="treatment-page consultation-empty">
    <span className="eyebrow">Consultation flow</span><h1>No patient is currently selected</h1>
    <p>Return to your patient queue and call a patient before opening diagnosis and prescription.</p>
    <button className="primary" type="button" onClick={() => navigate('/doctor/dashboard')}>Open patient queue</button>
  </section></DoctorLayout>

  if (completed) return <DoctorLayout><section className="treatment-page consultation-complete">
    <span className="eyebrow">Consultation completed</span><h1>{completed.patientName}'s record was saved</h1>
    <p>The diagnosis, prescription, completed appointment and {money.format(completed.totalAmount)} treatment total are now included in clinic analytics.</p>
    <button className="primary" type="button" onClick={() => navigate('/doctor/dashboard')}>Return to patient queue</button>
  </section></DoctorLayout>

  return <DoctorLayout><section className="treatment-page">
    <header className="treatment-header"><div><span className="eyebrow">Active consultation</span><h1>Diagnosis & prescription</h1><p>The patient and appointment were carried over automatically from your queue.</p></div></header>
    {error ? <div className="alert error treatment-alert">{error}</div> : null}
    {loading || !catalog || !form || !patient ? <div className="treatment-loading"><span className="slot-loader" />Loading active consultation…</div> : <form className="consultation-grid" onSubmit={completeConsultation}>
      <section className="consultation-card patient-card">
        <div className="card-heading"><div><span className="eyebrow">Patient retrieved from queue</span><h2>{patient.name}</h2></div><span className="queue-number">Q{patient.queueNumber}</span></div>
        <div className="patient-summary consultation-patient-summary"><span>{patient.name.split(' ').map(part => part[0]).join('')}</span><div>
          <strong>{patient.reference} · {patient.phone}</strong>
          <small>{patient.details} · Allergies: {patient.allergies}</small>
          <small>{patient.appointmentDate} at {patient.appointmentTime} · {patient.bookingSource === 'ONLINE' ? 'Online booking' : 'Walk-in'}</small>
          <em>Reason: {patient.visitReason}</em>
        </div></div>
        <div className="consultation-fields">
          <label className="field-full"><span>Diagnosis</span><input required maxLength={300} placeholder="e.g. Acute upper respiratory infection" value={form.diagnosis} onChange={event => setForm({ ...form, diagnosis: event.target.value })} /></label>
          <label className="field-full"><span>Clinical notes</span><textarea maxLength={4000} placeholder="Symptoms, examination findings and treatment advice" value={form.clinicalNotes} onChange={event => setForm({ ...form, clinicalNotes: event.target.value })} /></label>
        </div>
      </section>

      <section className="consultation-card prescription-card">
        <div className="card-heading"><div><span className="eyebrow">Prescription</span><h2>Medication</h2></div><button className="secondary compact-button" type="button" onClick={addMedication}>+ Add medication</button></div>
        {form.prescriptions.length === 0 ? <p>No medicine for this consultation. The bill is the consultation fee only.</p> : null}
        <div className="prescription-list">{form.prescriptions.map((item, index) => {
          const medication = medicineByCode.get(item.medicationCode) as MedicationOption | undefined
          return <article className="prescription-row" key={`${index}-${item.medicationCode}`}>
            <span className="medicine-number">{index + 1}</span>
            <label className="medicine-field"><span>Medication</span><select value={item.medicationCode} onChange={event => changeMedication(index, event.target.value)}>{catalog.medications.map(option => <option key={option.code} value={option.code}>{option.name} — {money.format(option.unitPrice)}/{option.unit}</option>)}</select></label>
            <label><span>Dosage</span><select value={item.dosage} onChange={event => changePrescription(index, 'dosage', event.target.value)}>{medication?.dosages.map(dosage => <option key={dosage}>{dosage}</option>)}</select></label>
            <label className="quantity-field"><span>Quantity</span><QuantityInput value={item.quantity} onChange={quantity => changePrescription(index, 'quantity', quantity)} /></label>
            <div className="line-price"><span>Price</span><strong>{money.format((medication?.unitPrice || 0) * item.quantity)}</strong></div>
            <button className="remove-medicine" type="button" onClick={() => removeMedication(index)} aria-label={`Remove ${medication?.name || 'medication'}`}>×</button>
            {usualReminderTimes(item.dosage).length === 0
              ? <p className="reminder-times">No reminder: taken when needed.</p>
              : <div className="reminder-times" role="group" aria-label={`Reminder times for ${medication?.name || 'medication'}`}>
                <span>Reminder times</span>
                {(item.reminderTimes ?? usualReminderTimes(item.dosage)).map((time, timeIndex) =>
                  <label key={timeIndex}><span>Dose {timeIndex + 1}</span><input type="time" required value={time} onChange={event => changeReminderTime(index, timeIndex, event.target.value)} /></label>)}
              </div>}
          </article>
        })}</div>
      </section>

      <ConsultationMedicalReports reports={reports} reportError={reportError} openingReport={openingReport} onOpen={report => void openReport(report)} />

      <aside className="consultation-card price-card"><span className="eyebrow">Treatment summary</span><h2>Final treatment price</h2>
        <label><span>Consultation fee (RM)</span><input type="number" min="0" max="99999.99" step="0.01" required value={form.consultationFee} onChange={event => setForm({ ...form, consultationFee: Number(event.target.value) })} /></label>
        <dl><div><dt>Medication subtotal</dt><dd>{money.format(medicationSubtotal)}</dd></div><div className="grand-total"><dt>Total amount</dt><dd>{money.format(total)}</dd></div></dl>
        <p>Completing this consultation closes the queue entry and updates clinic analytics.</p>
        <button className="primary complete-treatment" disabled={busy}>{busy ? 'Completing…' : 'Complete consultation'}</button>
      </aside>
    </form>}
  </section></DoctorLayout>
}
