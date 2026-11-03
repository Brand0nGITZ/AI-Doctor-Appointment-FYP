import { lazy, Suspense, useState, type FormEvent, type ReactNode } from 'react'
import { BrowserRouter, Link, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { sendPasswordResetEmail } from 'firebase/auth'
import axios from 'axios'
import { AuthProvider, useAuth } from './AuthContext'
import { auth } from './firebase'
import type { ApiErrorBody } from './types'
import { SlotManagementPage } from './SlotManagementPage'
import { TreatmentManagementPage } from './TreatmentManagementPage'
import { AnalyticsDashboardPage } from './AnalyticsDashboardPage'
import { AdminAuditPage, AdminLoginPage, AdminQueuePage, AdminReviewPage, VerifiedClinicsPage } from './AdminPages'
import { ClinicRegistrationPage } from './ClinicRegistrationPage'
import { DoctorsPage } from './DoctorsPage'
import { DoctorDashboardPage } from './DoctorDashboardPage'
import { DoctorMedicalRecordsPage } from './DoctorMedicalRecordsPage'
import { ChangeTemporaryPasswordPage } from './ChangeTemporaryPasswordPage'
import { ClinicProfilePage } from './ClinicProfilePage'
import { BillingPage } from './BillingPage'
import './styles.css'

const AttendanceCheckInPage = lazy(() => import('./AttendanceCheckInPage')
  .then(module => ({ default: module.AttendanceCheckInPage })))

function Shell({ children, compact = false }: { children: ReactNode; compact?: boolean }) {
  return <main className="app-shell"><aside className="brand-panel"><Link className="brand" to="/clinic/login"><span className="brand-mark">+</span><span>CareLink</span></Link><div className="brand-copy"><h1>Clinic care, connected.</h1><p>Manage verification, appointments, treatment and records from one clear workspace.</p><ul className="brand-benefits"><li>Verified clinic identity</li><li>Real-time appointment workflows</li><li>Traceable patient records</li></ul></div><div className="trust-note">Secure clinic access by CareLink</div></aside><section className={compact ? 'content-panel compact' : 'content-panel'}>{children}</section></main>
}

function LoadingScreen() {
  return <div className="loading-screen"><div className="pulse-logo">+</div><p>Checking secure access…</p></div>
}

function destination(profile: ReturnType<typeof useAuth>['profile']) {
  if (profile?.staffRole === 'DOCTOR') return profile.mustChangePassword ? '/account/change-temporary-password' : '/doctor/dashboard'
  return profile?.verificationStatus === 'VERIFIED' ? '/clinic/dashboard' : profile ? '/clinic/application-status' : '/clinic/register'
}

function GuestRoute({ children }: { children: ReactNode }) {
  const { user, profile, admin, loading } = useAuth()
  if (loading) return <LoadingScreen />
  if (user && admin) return <Navigate to="/admin/clinic-applications" replace />
  return user && profile ? <Navigate to={destination(profile)} replace /> : children
}

function RegistrationRoute({ children }: { children: ReactNode }) {
  const { profile, admin, loading } = useAuth()
  if (loading) return <LoadingScreen />
  if (admin) return <Navigate to="/admin/clinic-applications" replace />
  if (profile) return <Navigate to={destination(profile)} replace />
  return children
}

function StatusRoute({ children }: { children: ReactNode }) {
  const { user, profile, loading } = useAuth()
  if (loading) return <LoadingScreen />
  if (!user) return <Navigate to="/clinic/login" replace />
  if (!profile) return <Navigate to="/clinic/register" replace />
  if (profile.verificationStatus === 'VERIFIED') return <Navigate to="/clinic/dashboard" replace />
  return children
}

function DashboardRoute({ children }: { children: ReactNode }) {
  const { user, profile, loading } = useAuth()
  if (loading) return <LoadingScreen />
  if (!user) return <Navigate to="/clinic/login" replace />
  if (!profile) return <Navigate to="/clinic/register" replace />
  if (profile.staffRole !== 'ADMIN') return <Navigate to={destination(profile)} replace />
  return profile.verificationStatus === 'VERIFIED' ? children : <Navigate to="/clinic/application-status" replace />
}

function DoctorRoute({ children, passwordSetup = false }: { children: ReactNode; passwordSetup?: boolean }) {
  const { user, profile, loading } = useAuth()
  if (loading) return <LoadingScreen />
  if (!user) return <Navigate to="/clinic/login" replace />
  if (!profile || profile.staffRole !== 'DOCTOR') return <Navigate to={profile ? destination(profile) : '/clinic/register'} replace />
  if (passwordSetup) return profile.mustChangePassword ? children : <Navigate to="/doctor/dashboard" replace />
  return profile.mustChangePassword ? <Navigate to="/account/change-temporary-password" replace /> : children
}

function AdminRoute({ children }: { children: ReactNode }) {
  const { user, admin, loading } = useAuth()
  if (loading) return <LoadingScreen />
  if (!user || !admin) return <Navigate to="/admin/login" replace />
  return children
}

function AdminGuestRoute({ children }: { children: ReactNode }) {
  const { user, profile, admin, loading } = useAuth()
  if (loading) return <LoadingScreen />
  if (user && admin) return <Navigate to="/admin/clinic-applications" replace />
  if (user && profile) return <Navigate to={destination(profile)} replace />
  return children
}

function Field({ label, helper, children }: { label: string; helper?: string; children: ReactNode }) {
  return <label className="field"><span>{label}</span>{children}{helper && <small className="field-helper">{helper}</small>}</label>
}

function LoginPage() {
  const { login, logout, error: accessError } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [show, setShow] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const registrationSubmitted = Boolean((location.state as { registrationSubmitted?: boolean } | null)?.registrationSubmitted)

  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError('')
    try {
      const access = await login(email, password)
      if (!access) { setError('This account does not have a completed clinic registration yet. Return to registration and submit the clinic form before checking its status.'); return }
      if ('role' in access) { await logout(); setError('Administrator accounts must sign in through the administrator portal.'); return }
      navigate(destination(access))
    } catch (caught) {
      const message = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message : undefined
      setError(message || (axios.isAxiosError(caught) ? 'Unable to check account access. Check the backend database connection and try again.' : 'Email or password is incorrect. Check your details and try again.'))
    } finally { setBusy(false) }
  }

  return <Shell compact><div className="form-wrap login-wrap"><span className="eyebrow">Clinic portal</span><h2>Welcome back</h2><p className="subtle">Sign in with your verified clinic account.</p>{registrationSubmitted && <div className="alert success" role="status"><strong>Registration submitted.</strong> Sign in with the email and password you just created to view your status.</div>}{(error || accessError) && <div className="alert error" role="alert">{error || accessError}</div>}<form onSubmit={submit}><Field label="Email address" helper="Use the email registered for this clinic."><input type="email" value={email} onChange={event => setEmail(event.target.value)} required autoComplete="email" placeholder="name@clinic.com" /></Field><Field label="Password" helper="Enter your account password."><div className="password-field"><input type={show ? 'text' : 'password'} value={password} onChange={event => setPassword(event.target.value)} required autoComplete="current-password" placeholder="••••••••••••" /><button type="button" onClick={() => setShow(current => !current)} aria-label={show ? 'Hide password' : 'Show password'}>{show ? 'Hide' : 'Show'}</button></div></Field><div className="form-meta"><Link to="/clinic/forgot-password">Forgot password?</Link></div><button className="primary" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button></form><p className="switch">New clinic? <Link to="/clinic/register">Register your clinic</Link></p><p className="switch portal-switch">Administrator? <Link to="/admin/login">Use the administrator portal</Link></p><div className="access-note">Account access is enabled after administrator verification.</div></div></Shell>
}

function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [sent, setSent] = useState(false)
  const [error, setError] = useState('')
  async function submit(event: FormEvent) { event.preventDefault(); setError(''); try { await sendPasswordResetEmail(auth, email); setSent(true) } catch { setError('We could not send the reset email. Check the address and try again.') } }
  return <Shell compact><div className="form-wrap"><span className="eyebrow">Account recovery</span><h2>Reset your password</h2><p className="subtle">Firebase will send a secure reset link to your account email.</p>{sent ? <div className="success-card"><div className="status-icon">✓</div><h3>Check your inbox</h3><p>If an account exists for {email}, a reset email is on its way.</p><Link className="primary link-button" to="/clinic/login">Return to sign in</Link></div> : <form onSubmit={submit}>{error && <div className="alert error">{error}</div>}<Field label="Account email"><input type="email" value={email} onChange={event => setEmail(event.target.value)} required /></Field><button className="primary">Send reset link</button></form>}</div></Shell>
}

function StatusPage() {
  const { profile, logout } = useAuth()
  if (!profile) return null
  const rejected = profile.verificationStatus === 'REJECTED'
  return <div className="portal-page status-page"><nav><Link className="brand dark" to="/"><span className="brand-mark">+</span>CareLink</Link><div className="status-account"><span>{profile.name}</span><button className="text-button" onClick={logout}>Sign out</button></div></nav><main className="status-content"><header className="status-header"><span className="eyebrow">Clinic verification</span><h1>Application status</h1><p>Track the administrator’s decision and any required next step.</p></header><div className={`status-badge ${rejected ? 'rejected' : 'pending'}`}>{rejected ? 'Rejected' : 'Pending review'}</div><section className={`status-card ${rejected ? 'rejected' : 'pending'}`}><div className="status-card-title"><div className="status-symbol">{rejected ? '×' : '⌛'}</div><div><h2>{rejected ? 'Registration rejected' : 'Registration under review'}</h2><p>Registration {profile.registrationNumber} · {profile.name}</p></div></div>{rejected ? <><h3>Reason from administrator</h3><div className="reason-box"><p>{profile.rejectionReason || 'No reason was provided. Please contact the system administrator.'}</p></div><h3>What you can do</h3><ol className="next-steps"><li>Review the rejection reason above.</li><li>Prepare a valid replacement credential.</li><li>Contact the CareLink administrator before resubmitting.</li></ol></> : <><div className="pending-message"><strong>Your application was received successfully.</strong><p>Your clinic details and credentials are waiting for administrator review.</p></div><h3>What happens next</h3><ol className="next-steps"><li>An administrator reviews your clinic information.</li><li>Your verification status is updated.</li><li>Verified clinics receive dashboard access after their next sign-in.</li></ol></>}<button className="primary status-action" onClick={logout}>Sign out</button></section></main></div>
}

function NotFoundPage() {
  return <div className="not-found"><span className="brand-mark">+</span><h1>Page not found</h1><p>The page you requested does not exist.</p><Link className="primary link-button" to="/clinic/login">Return to clinic portal</Link></div>
}

export default function App() {
  return <AuthProvider><BrowserRouter><Routes><Route path="/" element={<Navigate to="/clinic/login" replace />} /><Route path="/clinic/login" element={<GuestRoute><LoginPage /></GuestRoute>} /><Route path="/clinic/forgot-password" element={<GuestRoute><ForgotPasswordPage /></GuestRoute>} /><Route path="/clinic/register" element={<RegistrationRoute><ClinicRegistrationPage /></RegistrationRoute>} /><Route path="/clinic/application-status" element={<StatusRoute><StatusPage /></StatusRoute>} /><Route path="/clinic/dashboard" element={<DashboardRoute><AnalyticsDashboardPage /></DashboardRoute>} /><Route path="/clinic/slots" element={<DashboardRoute><SlotManagementPage /></DashboardRoute>} /><Route path="/clinic/treatments" element={<Navigate to="/clinic/dashboard" replace />} /><Route path="/clinic/doctors" element={<DashboardRoute><DoctorsPage /></DashboardRoute>} /><Route path="/clinic/attendance" element={<DashboardRoute><Suspense fallback={<LoadingScreen />}><AttendanceCheckInPage /></Suspense></DashboardRoute>} /><Route path="/clinic/profile" element={<DashboardRoute><ClinicProfilePage /></DashboardRoute>} /><Route path="/clinic/billing" element={<DashboardRoute><BillingPage /></DashboardRoute>} /><Route path="/account/change-temporary-password" element={<DoctorRoute passwordSetup><ChangeTemporaryPasswordPage /></DoctorRoute>} /><Route path="/doctor/dashboard" element={<DoctorRoute><DoctorDashboardPage /></DoctorRoute>} /><Route path="/doctor/consultation" element={<DoctorRoute><TreatmentManagementPage /></DoctorRoute>} /><Route path="/doctor/medical-records" element={<DoctorRoute><DoctorMedicalRecordsPage /></DoctorRoute>} /><Route path="/admin/login" element={<AdminGuestRoute><AdminLoginPage /></AdminGuestRoute>} /><Route path="/admin/clinic-applications" element={<AdminRoute><AdminQueuePage /></AdminRoute>} /><Route path="/admin/clinic-applications/:clinicId" element={<AdminRoute><AdminReviewPage /></AdminRoute>} /><Route path="/admin/verified-clinics" element={<AdminRoute><VerifiedClinicsPage /></AdminRoute>} /><Route path="/admin/audit-log" element={<AdminRoute><AdminAuditPage /></AdminRoute>} /><Route path="*" element={<NotFoundPage />} /></Routes></BrowserRouter></AuthProvider>
}
