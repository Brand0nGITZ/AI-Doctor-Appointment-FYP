import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import axios from 'axios'
import { api } from './api'
import { DoctorLayout } from './DoctorLayout'
import { reportDueLabel, reportUrgency, requestedLabel, useReportRequests } from './reportRequests'
import type { ApiErrorBody, DoctorDashboard } from './types'

export function DoctorDashboardPage() {
  const navigate = useNavigate()
  const [data, setData] = useState<DoctorDashboard | null>(null)
  const [error, setError] = useState('')
  const [busyId, setBusyId] = useState('')
  const reportRequests = useReportRequests()
  const load = useCallback(async () => {
    try { setData((await api.get<DoctorDashboard>('/api/doctor-dashboard/summary')).data); setError('') }
    catch { setError('Unable to load your assigned patient queue.') }
  }, [])
  useEffect(() => { void load() }, [load])

  async function start(appointmentId: string) {
    setBusyId(appointmentId); setError('')
    try {
      const updated = (await api.post<DoctorDashboard>(`/api/doctor-dashboard/appointments/${appointmentId}/start`)).data
      setData(updated)
      navigate(`/doctor/consultation?appointmentId=${updated.currentPatient?.id || appointmentId}`)
    } catch (caught) {
      setError(axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'Consultation could not be started.' : 'Consultation could not be started.')
    } finally { setBusyId('') }
  }

  const activeQueue = data?.appointments.filter(item => item.status !== 'COMPLETED') || []
  return <DoctorLayout><section className="doctor-dashboard">
    <span className="eyebrow">Doctor workspace</span><h1>{data ? `Welcome, ${data.doctorName}` : 'Patient queue'}</h1>
    <p>{data?.clinicName} · Only appointments assigned to you are shown, once the patient has checked in or arrived as a walk-in.</p>
    {error && <div className="alert error">{error}</div>}
    <div className="doctor-stats"><article><span>Total today</span><strong>{data?.total ?? '—'}</strong></article><article><span>Waiting</span><strong>{data?.waiting ?? '—'}</strong></article><article><span>Completed</span><strong>{data?.completed ?? '—'}</strong></article></div>
    <section className="current-patient-card"><span className="eyebrow">Current patient</span>{data?.currentPatient ? <><h2>{data.currentPatient.patientName}</h2><p>{data.currentPatient.visitReason}</p><small>Queue {data.currentPatient.queueNumber} · {data.currentPatient.date} at {data.currentPatient.startTime.slice(0, 5)} · {data.currentPatient.phone}</small><button type="button" className="primary" onClick={() => navigate(`/doctor/consultation?appointmentId=${data.currentPatient?.id}`)}>Continue diagnosis & prescription</button></> : <><h2>No consultation in progress</h2><p>Start the next patient from your queue below.</p></>}</section>
    {reportRequests.length > 0 ? <section className="report-request-card" aria-labelledby="report-requests-title">
      <h2 id="report-requests-title"><span aria-hidden="true">!</span>{reportRequests.length} patient{reportRequests.length === 1 ? ' is' : 's are'} waiting for a medical report</h2>
      {reportRequests.map(request => <article key={request.id} className={`report-request ${reportUrgency(request)}`}>
        <div><strong>{request.patientName}</strong><small>Visit {new Date(request.visitDate).toLocaleDateString('en-MY', { day: 'numeric', month: 'short' })} · {request.diagnosis}</small></div>
        <div><span className="report-due">{reportDueLabel(request)}</span><small>{requestedLabel(request)}</small></div>
        <button type="button" className="primary compact-button" onClick={() => navigate(`/doctor/medical-records?report=${request.id}`)}>Write report</button>
      </article>)}
    </section> : null}
    <section className="doctor-appointments"><h2>Today’s patient queue</h2>{activeQueue.length === 0 ? <p>No patients are waiting.</p> : activeQueue.map(item => <article key={item.id}><time>{item.startTime.slice(0,5)}</time><div><strong>{item.patientName}</strong><span>{item.visitReason}</span><small>Queue {item.queueNumber} · {item.phone}</small></div><em>{item.status.replace('_',' ')}</em>{item.status === 'IN_CONSULTATION' ? <button type="button" className="primary compact-button" onClick={() => navigate(`/doctor/consultation?appointmentId=${item.id}`)}>Continue consultation</button> : item.status === 'WAITING' ? <button type="button" className="primary compact-button" title={data?.currentPatient ? 'Complete the current consultation before starting another patient.' : undefined} disabled={Boolean(busyId) || Boolean(data?.currentPatient)} onClick={() => void start(item.id)}>{busyId === item.id ? 'Starting…' : data?.currentPatient ? 'Current consultation active' : 'Start consultation'}</button> : null}</article>)}</section>
  </section></DoctorLayout>
}
