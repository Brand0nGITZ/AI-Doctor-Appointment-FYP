import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import axios from 'axios'
import { api } from './api'
import { DoctorLayout } from './DoctorLayout'
import { MedicalReportModal } from './MedicalReportModal'
import { refreshReportRequests, reportDueLabel, reportUrgency } from './reportRequests'
import type { ApiErrorBody, Treatment } from './types'

const money = new Intl.NumberFormat('en-MY', { style: 'currency', currency: 'MYR' })

/** Asked for and not written yet (CLI-142). */
const waiting = (record: Treatment) => Boolean(record.medicalReportRequestedAt) && !record.medicalReport

/** Requests still waiting go first, soonest due first; the rest keep their newest-visit order. */
export function requestsFirst(records: Treatment[]) {
  const asked = records.filter(waiting).sort((a, b) => (a.medicalReportDueAt || '').localeCompare(b.medicalReportDueAt || ''))
  return [...asked, ...records.filter(record => !waiting(record))]
}

export function DoctorMedicalRecordsPage() {
  const [records, setRecords] = useState<Treatment[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [reporting, setReporting] = useState<Treatment | null>(null)
  const [searchParams, setSearchParams] = useSearchParams()
  const openReportFor = searchParams.get('report')
  const showVisit = searchParams.get('visit')
  const [highlighted, setHighlighted] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    api.get<Treatment[]>('/api/treatments')
      .then(response => { if (active) setRecords(response.data) })
      .catch(caught => {
        if (!active) return
        const message = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message : undefined
        setError(message || 'Unable to load your medical prescription records.')
      })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])

  // "Write report" on the home page opens this visit's report straight away.
  useEffect(() => {
    if (!openReportFor || records.length === 0) return
    const record = records.find(item => item.id === openReportFor)
    if (record) setReporting(record)
    setSearchParams({}, { replace: true })
  }, [openReportFor, records, setSearchParams])

  // "Show visit" on a report alert: the same patient can have several visits, so mark the one the alert meant.
  useEffect(() => {
    if (!showVisit || records.length === 0) return
    setHighlighted(showVisit)
    document.getElementById(`visit-${showVisit}`)?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
    setSearchParams({}, { replace: true })
  }, [showVisit, records, setSearchParams])

  return <DoctorLayout><section className="treatment-page">
    <header className="treatment-header"><div><span className="eyebrow">Doctor medical records</span><h1>Medical prescriptions</h1><p>Only consultations and prescriptions completed under your doctor account are shown.</p></div></header>
    {error ? <div className="alert error treatment-alert">{error}</div> : null}
    {loading ? <div className="treatment-loading"><span className="slot-loader" />Loading medical records…</div>
      : records.length === 0 ? <section className="records-section records-empty"><span>Rx</span><h3>No completed prescriptions yet</h3><p>Completed consultations will appear here automatically.</p></section>
      : <section className="records-section"><div className="records-heading"><div><span className="eyebrow">Your completed consultations</span><h2>Prescription history</h2></div><strong>{records.length} record{records.length === 1 ? '' : 's'}</strong></div>
        <div className="treatment-records">{requestsFirst(records).map(record => <article key={record.id} id={`visit-${record.id}`}
          className={[waiting(record) ? `report-requested ${reportUrgency(record)}` : '', record.id === highlighted ? 'highlighted' : ''].join(' ').trim() || undefined}
          aria-current={record.id === highlighted ? 'true' : undefined}>
          <div className="record-patient"><span>{record.patientName.split(' ').map(part => part[0]).join('')}</span><div><strong>{record.patientName}</strong><small>{record.patientReference} · {record.visitDate}</small>
            {waiting(record) ? <em className="report-badge">Report requested · {reportDueLabel(record)}</em> : null}</div></div>
          <div><small>Diagnosis</small><strong>{record.diagnosis}</strong><span>{record.clinicalNotes || 'No clinical notes'}</span></div>
          <div><small>Prescription</small><strong>{record.prescriptions.length === 0 ? 'No medicine' : `${record.prescriptions.length} medication${record.prescriptions.length === 1 ? '' : 's'}`}</strong><span>{record.prescriptions.map(item => `${item.medicationName} (${item.dosage})`).join(', ')}</span></div>
          <div className="record-total"><small>Total</small><strong>{money.format(Number(record.totalAmount))}</strong><span>Completed</span></div>
          <div className="record-actions"><button type="button" className={waiting(record) ? 'primary' : undefined} onClick={() => setReporting(record)}>{record.medicalReport ? 'Edit medical report' : waiting(record) ? 'Write report' : 'Write medical report'}</button></div>
        </article>)}</div>
      </section>}
    {reporting ? <MedicalReportModal record={reporting} onClose={() => setReporting(null)}
      onSaved={saved => { setRecords(current => current.map(item => item.id === saved.id ? saved : item)); setReporting(null); void refreshReportRequests() }} /> : null}
  </section></DoctorLayout>
}
