import { useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import type { ApiErrorBody, Treatment } from './types'

interface Props { record: Treatment; onClose: () => void; onSaved: (record: Treatment) => void }

function requestMessage(caught: unknown) {
  if (!axios.isAxiosError<ApiErrorBody>(caught)) return 'The medical report could not be saved.'
  const validation = caught.response?.data?.validationErrors
  return caught.response?.data?.message || (validation ? Object.values(validation)[0] : '') || 'The medical report could not be saved.'
}

/** The treating doctor's formal report for one visit. The patient's insurance claim stays locked until it exists. */
export function MedicalReportModal({ record, onClose, onSaved }: Props) {
  const report = record.medicalReport
  const [form, setForm] = useState({
    symptoms: report?.symptoms ?? record.clinicalNotes ?? '',
    diagnosis: report?.diagnosis ?? record.diagnosis,
    treatmentReasons: report?.treatmentReasons ?? '',
  })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true); setError('')
    try { onSaved((await api.put<Treatment>(`/api/treatments/${record.id}/medical-report`, form)).data) }
    catch (caught) { setError(requestMessage(caught)); setBusy(false) }
  }

  return <div className="slot-modal-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget && !busy) onClose() }}>
    <section className="slot-modal" role="dialog" aria-modal="true" aria-labelledby="medical-report-title">
      <header><div><span className="eyebrow">{record.patientName} · {record.visitDate}</span><h2 id="medical-report-title">{report ? 'Edit medical report' : 'Write medical report'}</h2></div><button type="button" onClick={onClose} disabled={busy} aria-label="Close">×</button></header>
      <p className="walk-in-intro">The patient's insurance claim includes this report and unlocks once it is saved.</p>
      {error ? <div className="alert error">{error}</div> : null}
      <form className="slot-form medical-report-form" onSubmit={submit}>
        <label><span>Symptoms</span><textarea required maxLength={4000} rows={4} value={form.symptoms} onChange={event => setForm({ ...form, symptoms: event.target.value })} /></label>
        <label><span>Diagnosis</span><input required maxLength={300} value={form.diagnosis} onChange={event => setForm({ ...form, diagnosis: event.target.value })} /></label>
        <label><span>Reasons for treatment</span><textarea required maxLength={4000} rows={4} placeholder="Why the medication and care given were needed" value={form.treatmentReasons} onChange={event => setForm({ ...form, treatmentReasons: event.target.value })} /></label>
        <footer><button className="secondary" type="button" onClick={onClose} disabled={busy}>Cancel</button><button className="primary" disabled={busy}>{busy ? 'Saving…' : 'Save report'}</button></footer>
      </form>
    </section>
  </div>
}
