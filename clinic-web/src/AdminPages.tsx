import { useEffect, useMemo, useState, type FormEvent, type ReactNode } from 'react'
import axios from 'axios'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { api } from './api'
import { useAuth } from './AuthContext'
import type { AdminClinicApplication, ApiErrorBody, VerificationStatus } from './types'

function AdminLayout({ children, detail = false }: { children: ReactNode; detail?: boolean }) {
  const { admin, logout } = useAuth()
  const location = useLocation()
  const active = (path: string) => location.pathname === path ? 'active' : ''
  return <main className="admin-shell"><aside className="admin-sidebar"><Link className="admin-brand" to="/admin/clinic-applications">CareLink</Link>{detail ? <Link className="admin-back" to="/admin/clinic-applications">← Registration queue</Link> : <><span>Administrator</span><nav><Link className={active('/admin/clinic-applications')} to="/admin/clinic-applications"><i />Registration queue</Link><Link className={active('/admin/verified-clinics')} to="/admin/verified-clinics"><i />Verified clinics</Link><Link className={active('/admin/audit-log')} to="/admin/audit-log"><i />Audit log</Link></nav><div className="admin-account"><b>{admin?.name}</b><small>{admin?.email}</small><button onClick={() => void logout()}>Sign out</button></div></>}</aside><section className="admin-content">{children}</section></main>
}

export function AdminLoginPage() {
  const { login, logout } = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError('')
    try {
      const identity = await login(email, password)
      if (!identity || !('role' in identity)) {
        await logout()
        setError('This account is not authorized for the administrator portal.')
        return
      }
      navigate('/admin/clinic-applications')
    } catch (caught) {
      const message = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message : undefined
      setError(message || 'Administrator sign in failed. Check your credentials and backend connection.')
    } finally { setBusy(false) }
  }

  return <main className="admin-login-shell"><aside className="admin-login-brand"><Link className="brand" to="/admin/login"><span className="brand-mark" /><span>CareLink</span></Link><div className="brand-copy"><h1>Govern care with confidence.</h1><p>Review clinic registrations, verify credentials and maintain a clear governance trail.</p><ul className="brand-benefits"><li>Standardized clinic verification</li><li>Central registration oversight</li><li>Complete administrative audit trail</li></ul></div></aside><section className="admin-login-content"><div className="form-wrap login-wrap"><span className="eyebrow">Administrator portal</span><h2>Administrator sign in</h2><p className="subtle">Use your authorized administrator account.</p>{error && <div className="alert error" role="alert">{error}</div>}<form onSubmit={submit}><label className="field"><span>Email address</span><input type="email" value={email} onChange={event => setEmail(event.target.value)} placeholder="admin@carelink.my" autoComplete="email" required /><small className="field-helper">Use your CareLink administrator email.</small></label><label className="field"><span>Password</span><input type="password" value={password} onChange={event => setPassword(event.target.value)} placeholder="••••••••••••" autoComplete="current-password" required /><small className="field-helper">Your account is managed by the system owner.</small></label><div className="form-meta"><Link to="/clinic/forgot-password">Forgot password?</Link></div><button className="primary" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button></form><p className="switch">Clinic staff? <Link to="/clinic/login">Go to clinic portal</Link></p><div className="access-note">Administrator access is restricted to authorized CareLink personnel.</div></div></section></main>
}

function statusLabel(status: VerificationStatus) {
  if (status === 'ADDITIONAL_INFO') return 'Updated info'
  if (status === 'VERIFIED') return 'Verified'
  if (status === 'REJECTED') return 'Rejected'
  return 'Pending review'
}

function formatDate(value: string) {
  return new Intl.DateTimeFormat('en-MY', { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' }).format(new Date(value))
}

function useApplications() {
  const [applications, setApplications] = useState<AdminClinicApplication[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  useEffect(() => {
    api.get<AdminClinicApplication[]>('/api/v1/admin/clinic-applications')
      .then(({ data }) => setApplications(data))
      .catch(caught => setError(axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'Unable to load clinic applications.' : 'Unable to load clinic applications.'))
      .finally(() => setLoading(false))
  }, [])
  return { applications, loading, error }
}

export function AdminQueuePage() {
  const { applications, loading, error } = useApplications()
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState('ALL')
  const visible = useMemo(() => applications.filter(application => (status === 'ALL' || application.verificationStatus === status) && `${application.name} ${application.registrationNumber}`.toLowerCase().includes(query.toLowerCase())), [applications, query, status])
  const month = new Date().getMonth()
  const count = (target: VerificationStatus) => applications.filter(application => application.verificationStatus === target).length
  const thisMonth = (target: VerificationStatus) => applications.filter(application => application.verificationStatus === target && new Date(application.updatedAt).getMonth() === month).length
  return <AdminLayout><header className="admin-header"><div><h1>Clinic registrations</h1><p>Review submitted credentials and record a clear verification decision.</p></div><span className="admin-avatar">●</span></header><section className="admin-kpis"><article><span>Pending review</span><strong>{count('PENDING')}</strong><small>Awaiting a decision</small></article><article><span>Additional info</span><strong>{count('ADDITIONAL_INFO')}</strong><small>Clinic action required</small></article><article><span>Verified this month</span><strong>{thisMonth('VERIFIED')}</strong><small>Approved applications</small></article><article><span>Rejected this month</span><strong>{thisMonth('REJECTED')}</strong><small>Reasons recorded</small></article></section><div className="admin-filters"><input value={query} onChange={event => setQuery(event.target.value)} placeholder="Search clinic or registration ID" /><select value={status} onChange={event => setStatus(event.target.value)}><option value="ALL">Status: All</option><option value="PENDING">Status: Pending</option><option value="ADDITIONAL_INFO">Status: Additional info</option><option value="VERIFIED">Status: Verified</option><option value="REJECTED">Status: Rejected</option></select><span>Newest first</span></div>{error && <div className="alert error" role="alert">{error}</div>}<ApplicationTable applications={visible} loading={loading} empty="No clinic registrations match these filters." action="Review" /></AdminLayout>
}

export function VerifiedClinicsPage() {
  const { applications, loading, error } = useApplications()
  const [query, setQuery] = useState('')
  const visible = useMemo(() => applications.filter(application => application.verificationStatus === 'VERIFIED' && `${application.name} ${application.registrationNumber}`.toLowerCase().includes(query.toLowerCase())), [applications, query])
  return <AdminLayout><header className="admin-header"><div><h1>Verified clinics</h1><p>View active clinic accounts and monitor their registered details.</p></div><span className="admin-avatar">●</span></header><div className="admin-filters verified-filters"><input value={query} onChange={event => setQuery(event.target.value)} placeholder="Search verified clinic or registration ID" /><span>Status: Verified</span><span>Newest first</span></div>{error && <div className="alert error" role="alert">{error}</div>}<ApplicationTable applications={visible} loading={loading} empty="No verified clinics match this search." action="View" dateLabel="Verified" /></AdminLayout>
}

export function AdminAuditPage() {
  const { applications, loading, error } = useApplications()
  const [query, setQuery] = useState('')
  const activity = useMemo(() => applications.filter(application => `${application.name} ${application.registrationNumber} ${statusLabel(application.verificationStatus)}`.toLowerCase().includes(query.toLowerCase())).sort((left, right) => new Date(right.updatedAt).getTime() - new Date(left.updatedAt).getTime()), [applications, query])
  return <AdminLayout><header className="admin-header"><div><h1>Administrative audit log</h1><p>Trace the latest recorded state for every clinic application.</p></div><span className="admin-avatar">●</span></header><div className="admin-filters"><input value={query} onChange={event => setQuery(event.target.value)} placeholder="Search clinic, registration ID or outcome" /><span>Action: All</span><span>Latest activity</span></div>{error && <div className="alert error" role="alert">{error}</div>}<section className="admin-table audit-table"><div className="admin-table-head"><span>Clinic</span><span>Recorded action</span><span>Date & time</span><span>Outcome</span><span>Record</span></div>{loading ? <p className="admin-empty">Loading activity…</p> : activity.length === 0 ? <p className="admin-empty">No activity matches this search.</p> : activity.map(application => <article key={application.clinicId}><b>{application.name}</b><span>{auditAction(application.verificationStatus)}</span><span>{formatDate(application.updatedAt)}</span><span className={`admin-status ${application.verificationStatus.toLowerCase()}`}>{statusLabel(application.verificationStatus)}</span><Link to={`/admin/clinic-applications/${application.clinicId}`}>Inspect</Link></article>)}</section><p className="audit-note">This view reflects the latest persisted application state. Immutable event history can be added when the backend audit table is introduced.</p></AdminLayout>
}

function auditAction(status: VerificationStatus) {
  if (status === 'VERIFIED') return 'Application approved'
  if (status === 'REJECTED') return 'Application rejected'
  if (status === 'ADDITIONAL_INFO') return 'Information requested'
  return 'Application submitted'
}

function ApplicationTable({ applications, loading, empty, action, dateLabel = 'Submitted' }: { applications: AdminClinicApplication[]; loading: boolean; empty: string; action: string; dateLabel?: string }) {
  return <section className="admin-table"><div className="admin-table-head"><span>Clinic</span><span>Registration ID</span><span>{dateLabel}</span><span>Status</span><span>Action</span></div>{loading ? <p className="admin-empty">Loading applications…</p> : applications.length === 0 ? <p className="admin-empty">{empty}</p> : applications.map(application => <article key={application.clinicId}><b>{application.name}</b><span>{application.registrationNumber}</span><span>{formatDate(dateLabel === 'Verified' ? application.updatedAt : application.submittedAt)}</span><span className={`admin-status ${application.verificationStatus.toLowerCase()}`}>{statusLabel(application.verificationStatus)}</span><Link to={`/admin/clinic-applications/${application.clinicId}`}>{action}</Link></article>)}</section>
}

type Decision = '' | 'VERIFIED' | 'ADDITIONAL_INFO' | 'REJECTED'

const CHECK_LABEL = { RUNNING: 'Checking documents…', PASSED: 'Passed — approved automatically', FAILED: 'Held — clinic asked for documents', UNAVAILABLE: 'Could not run — review manually' } as const

/** What the system read from the SSM certificate and practice licence, and why it approved or held the application. */
function AutomaticCheck({ application }: { application: AdminClinicApplication }) {
  if (!application.autoCheckStatus) return null
  let ssm: Record<string, string | null> = {}
  try { ssm = application.ssmDetails ? JSON.parse(application.ssmDetails) : {} } catch { ssm = {} }
  const read: [string, string | null | undefined][] = [['SSM number', ssm.registrationNumber || ssm.oldRegistrationNumber], ['Name on SSM', ssm.entityName],
    ['Address on SSM', [ssm.address, ssm.postcode, ssm.city, ssm.state].filter(Boolean).join(', ')], ['Owner / director', ssm.ownerName], ['SSM expiry', ssm.expiryDate]]
  return <section className={`admin-card auto-check ${application.autoCheckStatus.toLowerCase()}`}>
    <header><h2>Automatic document check</h2><span>{CHECK_LABEL[application.autoCheckStatus]}</span></header>
    {application.autoCheckNotes?.length ? <ul>{application.autoCheckNotes.map(note => <li key={note}>{note}</li>)}</ul> : null}
    {read.some(([, value]) => value) ? <dl>{read.filter(([, value]) => value).map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl> : null}
    {application.autoCheckedAt ? <small>Checked {formatDate(application.autoCheckedAt)}. You can still change the decision; the clinic is emailed either way.</small> : null}
  </section>
}

export function AdminReviewPage() {
  const { clinicId } = useParams()
  const navigate = useNavigate()
  const [application, setApplication] = useState<AdminClinicApplication>()
  const [decision, setDecision] = useState<Decision>('')
  const [reason, setReason] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  useEffect(() => { api.get<AdminClinicApplication>(`/api/v1/admin/clinic-applications/${clinicId}`).then(({ data }) => setApplication(data)).catch(() => setError('Unable to load this clinic application.')) }, [clinicId])
  async function openCredential(type: 'BUSINESS_REGISTRATION' | 'PRACTICE_LICENCE') { try { const response = await api.get(`/api/v1/admin/clinic-applications/${clinicId}/credential`, { params: { type }, responseType: 'blob' }); const url = URL.createObjectURL(response.data); window.open(url, '_blank', 'noopener,noreferrer'); window.setTimeout(() => URL.revokeObjectURL(url), 60000) } catch { setError('The selected credential could not be opened.') } }
  async function confirmDecision() { if (!decision) { setError('Select a verification decision.'); return } if (decision !== 'VERIFIED' && !reason.trim()) { setError('Enter the reason shown to the clinic.'); return } setBusy(true); setError(''); try { await api.patch(`/api/v1/admin/clinic-applications/${clinicId}/decision`, { decision, rejectionReason: reason }); navigate('/admin/clinic-applications') } catch (caught) { setError(axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'The decision could not be saved.' : 'The decision could not be saved.') } finally { setBusy(false) } }
  if (!application) return <AdminLayout detail><p className="admin-empty">{error || 'Loading application…'}</p></AdminLayout>
  return <AdminLayout detail><header className="review-header"><div><h1>Review clinic application</h1><p>{application.registrationNumber} · Submitted {formatDate(application.submittedAt)}</p></div><span className={`admin-status ${application.verificationStatus.toLowerCase()}`}>{statusLabel(application.verificationStatus)}</span></header>{error && <div className="alert error" role="alert">{error}</div>}<div className="review-layout"><div className="review-main"><section className="admin-card clinic-detail-card"><h2>Clinic details</h2><dl><div><dt>Clinic name</dt><dd>{application.name}</dd></div><div><dt>Registration no.</dt><dd>{application.registrationNumber}</dd></div><div><dt>Email</dt><dd>{application.email}</dd></div><div><dt>Phone</dt><dd>{application.phone}</dd></div><div><dt>Address</dt><dd>{application.address}, {application.postcode} {application.city}, {application.state}</dd></div><div><dt>Specialities</dt><dd>{application.specialities.join(', ')}</dd></div><div className="detail-wide"><dt>Operating hours</dt><dd>{application.operatingHours}</dd></div><div><dt>Owner / person in charge</dt><dd>{application.ownerName || 'Not recorded'}</dd></div><div><dt>Owner contact</dt><dd>{application.ownerEmail || '—'}{application.ownerPhone ? ` · ${application.ownerPhone}` : ''}</dd></div></dl></section><AutomaticCheck application={application} /><section className="admin-card credentials-review"><h2>Submitted credentials</h2><article className={!application.credentialAvailable ? 'missing' : ''}><strong>PDF</strong><div><b>Business registration certificate</b><span>{application.credentialAvailable ? 'Document uploaded' : 'Missing document'}</span></div><button disabled={!application.credentialAvailable} onClick={() => void openCredential('BUSINESS_REGISTRATION')}>Open document</button></article><article className={!application.practiceLicenceAvailable ? 'missing' : ''}><strong>PDF</strong><div><b>Medical practice licence</b><span>{application.practiceLicenceAvailable ? 'Document uploaded' : 'Missing document'}</span></div><button disabled={!application.practiceLicenceAvailable} onClick={() => void openCredential('PRACTICE_LICENCE')}>Open document</button></article></section></div><aside className="admin-card decision-card"><h2>Verification decision</h2><p>Choose one independent outcome.</p><label className="approve"><input type="radio" name="decision" checked={decision === 'VERIFIED'} onChange={() => setDecision('VERIFIED')} /><span><b>Approve</b><small>Credentials are valid</small></span></label><label className="information"><input type="radio" name="decision" checked={decision === 'ADDITIONAL_INFO'} onChange={() => setDecision('ADDITIONAL_INFO')} /><span><b>Request information</b><small>Clinic can update the application</small></span></label><label className="reject"><input type="radio" name="decision" checked={decision === 'REJECTED'} onChange={() => setDecision('REJECTED')} /><span><b>Reject</b><small>Application is not accepted</small></span></label>{decision !== 'VERIFIED' && <label className="decision-reason"><b>{decision === 'REJECTED' ? 'Rejection reason' : 'Information required'} *</b><textarea value={reason} onChange={event => setReason(event.target.value)} placeholder="Explain the next step clearly." /><small>This reason is shown to the clinic.</small></label>}<div className="decision-actions"><button className={decision === 'REJECTED' ? 'danger-button' : 'primary'} disabled={busy} onClick={() => void confirmDecision()}>{busy ? 'Saving…' : decision === 'REJECTED' ? 'Confirm rejection' : decision === 'ADDITIONAL_INFO' ? 'Send request' : 'Confirm approval'}</button><button className="secondary" onClick={() => navigate('/admin/clinic-applications')}>Cancel</button></div></aside></div></AdminLayout>
}
