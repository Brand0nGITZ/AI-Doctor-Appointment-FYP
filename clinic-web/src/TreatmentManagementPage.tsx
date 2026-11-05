import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import axios from 'axios'
import { api } from './api'
import { DoctorLayout } from './DoctorLayout'
import type { ApiErrorBody, DoctorMedicalReport, ExtractedMedicalValue, MedicationOption, Treatment, TreatmentCatalog, TreatmentInput } from './types'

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

function extractedValues(report: DoctorMedicalReport): ExtractedMedicalValue[] {
  if (!report.extractedData) return []
  try {
    const parsed = JSON.parse(report.extractedData) as { values?: ExtractedMedicalValue[] }
    return Array.isArray(parsed.values) ? parsed.values : []
  } catch { return [] }
}

function displaySize(bytes: number) {
  return bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.ceil(bytes / 1024))} KB`
}

function MedicalReportsPanel({ reports, reportError, openingReport, onOpen }: {
  reports: DoctorMedicalReport[]
  reportError: string
  openingReport: string
  onOpen: (report: DoctorMedicalReport) => void
}) {
  return <section className="consultation-card patient-medical-reports consultation-reports-card">
    <div className="card-heading"><div><span className="eyebrow">Patient uploads</span><h2>Medical reports</h2></div><strong>{reports.length} report{reports.length === 1 ? '' : 's'}</strong></div>
    <p className="report-access-note">Available only to you while this consultation is active. Clinic administrators cannot view these files.</p>
    {reportError ? <div className="alert error">{reportError}</div> : null}
    {!reportError && reports.length === 0 ? <div className="report-empty"><strong>No uploaded medical reports</strong><span>This patient has not shared a report through the mobile app.</span></div> : null}
    <div className="consultation-reports">{reports.map(report => {
      const values = extractedValues(report)
      return <article className="consultation-report" key={report.id}>
        <div className="report-title"><div><strong>{report.title}</strong><span>{report.provider} · {report.reportDate} · {report.category} · {displaySize(report.fileSize)}</span></div><button type="button" className="secondary compact-button" disabled={openingReport === report.id} onClick={() => onOpen(report)}>{openingReport === report.id ? 'Opening…' : 'Open original'}</button></div>
        {report.status === 'PROCESSING' ? <p className="report-processing">OCR processing is still in progress.</p> : null}
        {report.status === 'FAILED' ? <p className="report-failed">{report.errorMessage || 'OCR processing failed. The original file is still available.'}</p> : null}
        {values.length ? <div className="medical-values">{values.map((value, index) => <div key={`${value.name}-${index}`}><span>{value.name}</span><strong>{value.value} {value.unit || ''}</strong><small>{value.referenceRange ? `Reference ${value.referenceRange}` : 'No reference range'}</small>{value.flag ? <em className={`value-flag ${value.flag.toLowerCase()}`}>{value.flag}</em> : null}</div>)}</div> : null}
        {report.extractedText ? <details><summary>View extracted OCR text</summary><pre>{report.extractedText}</pre></details> : null}
      </article>
    })}</div>
  </section>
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
    prescriptions[index] = { ...prescriptions[index], [field]: value }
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
    if (!form || form.prescriptions.length === 1) { setError('A treatment requires at least one medication.'); return }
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
      const url = URL.createObjectURL(response.data)
      const opened = window.open(url, '_blank', 'noopener,noreferrer')
      if (!opened) setReportError('Allow pop-ups to open the original medical report.')
      window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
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
        <div className="prescription-list">{form.prescriptions.map((item, index) => {
          const medication = medicineByCode.get(item.medicationCode) as MedicationOption | undefined
          return <article className="prescription-row" key={`${index}-${item.medicationCode}`}>
            <span className="medicine-number">{index + 1}</span>
            <label className="medicine-field"><span>Medication</span><select value={item.medicationCode} onChange={event => changeMedication(index, event.target.value)}>{catalog.medications.map(option => <option key={option.code} value={option.code}>{option.name} — {money.format(option.unitPrice)}/{option.unit}</option>)}</select></label>
            <label><span>Dosage</span><select value={item.dosage} onChange={event => changePrescription(index, 'dosage', event.target.value)}>{medication?.dosages.map(dosage => <option key={dosage}>{dosage}</option>)}</select></label>
            <label className="quantity-field"><span>Quantity</span><input type="number" min="1" max="500" required value={item.quantity} onChange={event => changePrescription(index, 'quantity', Number(event.target.value))} /></label>
            <div className="line-price"><span>Price</span><strong>{money.format((medication?.unitPrice || 0) * item.quantity)}</strong></div>
            <button className="remove-medicine" type="button" onClick={() => removeMedication(index)} aria-label={`Remove ${medication?.name || 'medication'}`}>×</button>
          </article>
        })}</div>
      </section>

      <MedicalReportsPanel reports={reports} reportError={reportError} openingReport={openingReport} onOpen={report => void openReport(report)} />

      <aside className="consultation-card price-card"><span className="eyebrow">Treatment summary</span><h2>Final treatment price</h2>
        <label><span>Consultation fee (RM)</span><input type="number" min="0" max="99999.99" step="0.01" required value={form.consultationFee} onChange={event => setForm({ ...form, consultationFee: Number(event.target.value) })} /></label>
        <dl><div><dt>Medication subtotal</dt><dd>{money.format(medicationSubtotal)}</dd></div><div className="grand-total"><dt>Total amount</dt><dd>{money.format(total)}</dd></div></dl>
        <p>Completing this consultation closes the queue entry and updates clinic analytics.</p>
        <button className="primary complete-treatment" disabled={busy}>{busy ? 'Completing…' : 'Complete consultation'}</button>
      </aside>
    </form>}
  </section></DoctorLayout>
}
