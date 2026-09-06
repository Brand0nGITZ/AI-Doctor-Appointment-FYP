import { useEffect, useState, type FormEvent, type ReactNode } from 'react'
import { BrowserRouter, Link, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { createUserWithEmailAndPassword, sendPasswordResetEmail } from 'firebase/auth'
import axios from 'axios'
import { AuthProvider, useAuth } from './AuthContext'
import { auth } from './firebase'
import { api } from './api'
import { credentialError, PASSWORD_PATTERN, passwordsMatch } from './validation'
import type { ApiErrorBody } from './types'
import { ClinicLayout } from './ClinicLayout'
import { SlotManagementPage } from './SlotManagementPage'
import { TreatmentManagementPage } from './TreatmentManagementPage'
import { AnalyticsDashboardPage } from './AnalyticsDashboardPage'
import './styles.css'

function Shell({ children, compact = false }: { children: ReactNode; compact?: boolean }) {
  return <main className="app-shell"><aside className="brand-panel"><Link className="brand" to="/clinic/login"><span className="brand-mark">+</span><span>CareLink</span></Link><div className="brand-copy"><h1>Clinic care, connected.</h1><p>Manage verification, appointments, treatment and records from one clear workspace.</p><ul className="brand-benefits"><li>Verified clinic identity</li><li>Real-time appointment workflows</li><li>Traceable patient records</li></ul></div><div className="trust-note">Secure clinic access by CareLink</div></aside><section className={compact ? 'content-panel compact' : 'content-panel'}>{children}</section></main>
}

function LoadingScreen() { return <div className="loading-screen"><div className="pulse-logo">+</div><p>Checking secure access…</p></div> }

function destination(profile: ReturnType<typeof useAuth>['profile']) { return profile?.verificationStatus === 'VERIFIED' ? '/clinic/dashboard' : profile ? '/clinic/application-status' : '/clinic/register' }

function GuestRoute({ children }: { children: ReactNode }) {
  const { user, profile, loading } = useAuth(); if (loading) return <LoadingScreen />
  // A Firebase user can exist without a clinic profile when an earlier
  // registration did not finish. Let that user reach the login page instead
  // of redirecting them straight back to registration.
  return user && profile ? <Navigate to={destination(profile)} replace /> : children
}

function RegistrationRoute({ children }: { children: ReactNode }) {
  const { user, profile, loading } = useAuth(); if (loading) return <LoadingScreen />
  if (profile) return <Navigate to={destination(profile)} replace />
  return children
}

function StatusRoute({ children }: { children: ReactNode }) {
  const { user, profile, loading } = useAuth(); if (loading) return <LoadingScreen />
  if (!user) return <Navigate to="/clinic/login" replace />
  if (!profile) return <Navigate to="/clinic/register" replace />
  if (profile.verificationStatus === 'VERIFIED') return <Navigate to="/clinic/dashboard" replace />
  return children
}

function DashboardRoute({ children }: { children: ReactNode }) {
  const { user, profile, loading } = useAuth(); if (loading) return <LoadingScreen />
  if (!user) return <Navigate to="/clinic/login" replace />
  if (!profile) return <Navigate to="/clinic/register" replace />
  return profile.verificationStatus === 'VERIFIED' ? children : <Navigate to="/clinic/application-status" replace />
}

function LoginPage() {
  const { login, error: accessError } = useAuth(); const navigate = useNavigate(); const location = useLocation(); const [email, setEmail] = useState(''); const [password, setPassword] = useState(''); const [show, setShow] = useState(false); const [busy, setBusy] = useState(false); const [error, setError] = useState('')
  const registrationSubmitted = Boolean((location.state as { registrationSubmitted?: boolean } | null)?.registrationSubmitted)
  async function submit(event: FormEvent) { event.preventDefault(); setBusy(true); setError(''); try { const profile = await login(email, password); if (!profile) { setError('This account does not have a completed clinic registration yet. Return to registration and submit the clinic form before checking its status.'); return } navigate(destination(profile)) } catch (caught) { const message = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message : undefined; setError(message || (axios.isAxiosError(caught) ? 'Unable to check clinic access. Check the backend database connection and try again.' : 'Email or password is incorrect. Check your details and try again.')) } finally { setBusy(false) } }
  return <Shell compact><div className="form-wrap login-wrap"><span className="eyebrow">Clinic portal</span><h2>Welcome back</h2><p className="subtle">Sign in to check your application status or access your clinic workspace.</p>{registrationSubmitted && <div className="alert success"><strong>Registration submitted.</strong> Sign in with the email and password you just created to view your status.</div>}{(error || accessError) && <div className="alert error">{error || accessError}</div>}<form onSubmit={submit}><Field label="Email address"><input type="email" value={email} onChange={e => setEmail(e.target.value)} required autoComplete="email" placeholder="name@clinic.com" /></Field><Field label="Password"><div className="password-field"><input type={show ? 'text' : 'password'} value={password} onChange={e => setPassword(e.target.value)} required autoComplete="current-password" placeholder="Enter your password" /><button type="button" onClick={() => setShow(!show)}>{show ? 'Hide' : 'Show'}</button></div></Field><div className="form-meta"><Link to="/clinic/forgot-password">Forgot password?</Link></div><button className="primary" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button></form><p className="switch">New clinic? <Link to="/clinic/register">Register your clinic</Link></p><div className="access-note">Account and application details are available only after secure sign-in.</div></div></Shell>
}

function ForgotPasswordPage() {
  const [email, setEmail] = useState(''); const [sent, setSent] = useState(false); const [error, setError] = useState('')
  async function submit(e: FormEvent) { e.preventDefault(); setError(''); try { await sendPasswordResetEmail(auth, email); setSent(true) } catch { setError('We could not send the reset email. Check the address and try again.') } }
  return <Shell compact><div className="form-wrap"><span className="eyebrow">Account recovery</span><h2>Reset your password</h2><p className="subtle">Firebase will send a secure reset link to your clinic email.</p>{sent ? <div className="success-card"><div className="status-icon">✓</div><h3>Check your inbox</h3><p>If an account exists for {email}, a reset email is on its way.</p><Link className="primary link-button" to="/clinic/login">Return to sign in</Link></div> : <form onSubmit={submit}>{error && <div className="alert error">{error}</div>}<Field label="Clinic email"><input type="email" value={email} onChange={e => setEmail(e.target.value)} required /></Field><button className="primary">Send reset link</button></form>}</div></Shell>
}

function Field({ label, error, children, wide = false }: { label: string; error?: string; children: ReactNode; wide?: boolean }) { return <label className={wide ? 'field wide' : 'field'}><span>{label}</span>{children}{error && <small className="field-error">{error}</small>}</label> }

interface RegistrationForm { clinicName: string; registrationNumber: string; clinicEmail: string; password: string; confirmPassword: string; phoneNumber: string; address: string; city: string; state: string; postcode: string; specialities: string; description: string; operatingHours: string }
const emptyRegistration: RegistrationForm = { clinicName: '', registrationNumber: '', clinicEmail: '', password: '', confirmPassword: '', phoneNumber: '', address: '', city: '', state: '', postcode: '', specialities: '', description: '', operatingHours: '' }

function RegisterPage() {
  const { user, logout } = useAuth(); const navigate = useNavigate(); const [form, setForm] = useState(emptyRegistration); const [file, setFile] = useState<File>(); const [show, setShow] = useState(false); const [busy, setBusy] = useState(false); const [errors, setErrors] = useState<Record<string, string>>({}); const [banner, setBanner] = useState('')
  useEffect(() => { if (user?.email) setForm(current => ({ ...current, clinicEmail: current.clinicEmail || user.email || '' })) }, [user])
  const set = (key: keyof RegistrationForm) => (event: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setForm({ ...form, [key]: event.target.value })
  function validate() { const next: Record<string, string> = {}; Object.entries(form).forEach(([key, value]) => { if (!value.trim() && key !== 'description' && !(user && ['password', 'confirmPassword'].includes(key))) next[key] = 'This field is required.' }); if (!/^\S+@\S+\.\S+$/.test(form.clinicEmail)) next.clinicEmail = 'Enter a valid email address.'; if (!user && !PASSWORD_PATTERN.test(form.password)) next.password = 'Use 8+ characters with uppercase, lowercase, and a number.'; if (!user && !passwordsMatch(form.password, form.confirmPassword)) next.confirmPassword = 'Passwords do not match.'; const fileMessage = credentialError(file); if (fileMessage) next.credential = fileMessage; setErrors(next); return Object.keys(next).length === 0 }
  async function submit(event: FormEvent) { event.preventDefault(); if (!validate() || !file) return; setBusy(true); setBanner(''); try { let activeUser = user; if (!activeUser) activeUser = (await createUserWithEmailAndPassword(auth, form.clinicEmail, form.password)).user; else if (activeUser.email !== form.clinicEmail) throw new Error('signed-in-email-mismatch'); await activeUser.getIdToken(true); const { password: _password, confirmPassword: _confirmPassword, specialities, ...clinicFields } = form; const payload = { ...clinicFields, specialities: specialities.split(',').map(x => x.trim()).filter(Boolean) }; const body = new FormData(); body.append('data', new Blob([JSON.stringify(payload)], { type: 'application/json' })); body.append('credential', file); await api.post('/api/clinic-registration', body); await logout(); navigate('/clinic/login', { replace: true, state: { registrationSubmitted: true } }) } catch (caught) { const body = axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data : undefined; if (body?.validationErrors) setErrors(body.validationErrors); setBanner(body?.message || (auth.currentUser ? 'Your Firebase account is ready, but clinic setup did not finish. Stay signed in and submit this form again.' : 'Registration could not be completed. Please try again.')) } finally { setBusy(false) } }
  async function openLogin(event: React.MouseEvent<HTMLAnchorElement>) { event.preventDefault(); await logout(); navigate('/clinic/login') }
  return <Shell><div className="registration-wrap"><header className="form-header"><div><span className="eyebrow">Clinic onboarding</span><h2>Build your trusted clinic profile</h2><p className="subtle">Applications are reviewed before your clinic is listed or dashboard access is enabled.</p></div><span className="step-pill">Step 1 of 1</span></header>{banner && <div className="alert error">{banner}</div>}<form className="registration-form" onSubmit={submit}><h3 className="section-title">Clinic identity</h3><Field label="Clinic name" error={errors.clinicName}><input value={form.clinicName} onChange={set('clinicName')} /></Field><Field label="Registration number" error={errors.registrationNumber}><input value={form.registrationNumber} onChange={set('registrationNumber')} /></Field><Field label="Clinic email" error={errors.clinicEmail}><input type="email" value={form.clinicEmail} onChange={set('clinicEmail')} disabled={Boolean(user)} /></Field><Field label="Phone number" error={errors.phoneNumber}><input value={form.phoneNumber} onChange={set('phoneNumber')} placeholder="+60" /></Field>{!user && <><Field label="Password" error={errors.password}><div className="password-field"><input type={show ? 'text' : 'password'} value={form.password} onChange={set('password')} /><button type="button" onClick={() => setShow(!show)}>{show ? 'Hide' : 'Show'}</button></div></Field><Field label="Confirm password" error={errors.confirmPassword}><input type={show ? 'text' : 'password'} value={form.confirmPassword} onChange={set('confirmPassword')} /></Field></>}<h3 className="section-title">Location & services</h3><Field label="Address" error={errors.address} wide><input value={form.address} onChange={set('address')} /></Field><Field label="City" error={errors.city}><input value={form.city} onChange={set('city')} /></Field><Field label="State" error={errors.state}><input value={form.state} onChange={set('state')} /></Field><Field label="Postcode" error={errors.postcode}><input value={form.postcode} onChange={set('postcode')} /></Field><Field label="Specialities (comma separated)" error={errors.specialities}><input value={form.specialities} onChange={set('specialities')} placeholder="General Practice, Paediatrics" /></Field><Field label="Operating hours" error={errors.operatingHours} wide><textarea value={form.operatingHours} onChange={set('operatingHours')} placeholder="Monday–Friday, 9:00 AM–5:00 PM" /></Field><Field label="Clinic description (optional)" wide><textarea value={form.description} onChange={set('description')} /></Field><h3 className="section-title">Verification</h3><Field label="Credential or supporting document" error={errors.credential} wide><div className="file-input"><input type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={e => setFile(e.target.files?.[0])} /><span>{file ? `${file.name} · ${(file.size / 1024 / 1024).toFixed(2)} MB` : 'PDF, JPEG or PNG · maximum 10 MB'}</span></div></Field><div className="submit-row"><p>By submitting, you confirm that these clinic details are accurate.</p><button className="primary" disabled={busy}>{busy ? 'Submitting securely…' : 'Submit for verification'}</button></div></form><p className="switch">Already registered? <Link to="/clinic/login" onClick={openLogin}>Sign in</Link></p></div></Shell>
}

function StatusPage() {
  const { profile, logout } = useAuth(); if (!profile) return null; const rejected = profile.verificationStatus === 'REJECTED'
  return <div className="portal-page status-page"><nav><Link className="brand dark" to="/"><span className="brand-mark">+</span>CareLink</Link><div className="status-account"><span>{profile.name}</span><button className="text-button" onClick={logout}>Sign out</button></div></nav><main className="status-content"><header className="status-header"><span className="eyebrow">Clinic verification</span><h1>Application status</h1><p>Track the administrator’s decision and any required next step.</p></header><div className={`status-badge ${rejected ? 'rejected' : 'pending'}`}>{rejected ? 'Rejected' : 'Pending review'}</div><section className={`status-card ${rejected ? 'rejected' : 'pending'}`}><div className="status-card-title"><div className="status-symbol">{rejected ? '×' : '⌛'}</div><div><h2>{rejected ? 'Registration rejected' : 'Registration under review'}</h2><p>Registration {profile.registrationNumber} · {profile.name}</p></div></div>{rejected ? <><h3>Reason from administrator</h3><div className="reason-box"><p>{profile.rejectionReason || 'No reason was provided. Please contact the system administrator.'}</p></div><h3>What you can do</h3><ol className="next-steps"><li>Review the rejection reason above.</li><li>Prepare a valid replacement credential.</li><li>Contact the CareLink administrator before resubmitting.</li></ol></> : <><div className="pending-message"><strong>Your application was received successfully.</strong><p>Your clinic details and credential are waiting for administrator review. You can sign in again at any time to see the latest decision.</p></div><h3>What happens next</h3><ol className="next-steps"><li>An administrator reviews your clinic information.</li><li>Your verification status is updated.</li><li>Verified clinics receive dashboard access after their next sign-in.</li></ol></>}<button className="primary status-action" onClick={logout}>Sign out</button></section></main></div>
}

function LegacyDashboardPage() {
  const { profile, logout } = useAuth(); return <div className="portal-page"><nav><Link className="brand dark" to="/"><span className="brand-mark">+</span>CareLink</Link><div><span className="clinic-chip">Verified clinic</span><button className="text-button" onClick={logout}>Sign out</button></div></nav><section className="dashboard"><span className="eyebrow">Clinic dashboard</span><h1>Good day, {profile?.name}</h1><p className="subtle">Your clinic has been verified. Operational modules will appear here as they are completed.</p><div className="dashboard-grid"><article><span>Today</span><strong>—</strong><p>Appointments</p></article><article><span>Live</span><strong>—</strong><p>Patients waiting</p></article><article><span>Clinic</span><strong>Active</strong><p>Verification status</p></article></div></section></div>
}

function DashboardPage() {
  const { profile } = useAuth()
  return <ClinicLayout><section className="dashboard"><span className="eyebrow">Clinic dashboard</span><h1>Good day, {profile?.name}</h1><p className="subtle">Your clinic has been verified. Manage patient availability from the appointment slots workspace.</p><div className="dashboard-grid"><article><span>Today</span><strong>—</strong><p>Appointments</p></article><article><span>Live</span><strong>—</strong><p>Patients waiting</p></article><article><span>Clinic</span><strong>Active</strong><p>Verification status</p></article></div><Link className="primary link-button dashboard-cta" to="/clinic/slots">Manage appointment slots</Link></section></ClinicLayout>
}

function NotFoundPage() { return <div className="not-found"><span className="brand-mark">+</span><h1>Page not found</h1><p>The page you requested does not exist.</p><Link className="primary link-button" to="/clinic/login">Return to clinic portal</Link></div> }

export default function App() { return <AuthProvider><BrowserRouter><Routes><Route path="/" element={<Navigate to="/clinic/login" replace />} /><Route path="/clinic/login" element={<GuestRoute><LoginPage /></GuestRoute>} /><Route path="/clinic/forgot-password" element={<GuestRoute><ForgotPasswordPage /></GuestRoute>} /><Route path="/clinic/register" element={<RegistrationRoute><RegisterPage /></RegistrationRoute>} /><Route path="/clinic/application-status" element={<StatusRoute><StatusPage /></StatusRoute>} /><Route path="/clinic/dashboard" element={<DashboardRoute><AnalyticsDashboardPage /></DashboardRoute>} /><Route path="/clinic/slots" element={<DashboardRoute><SlotManagementPage /></DashboardRoute>} /><Route path="/clinic/treatments" element={<DashboardRoute><TreatmentManagementPage /></DashboardRoute>} /><Route path="*" element={<NotFoundPage />} /></Routes></BrowserRouter></AuthProvider> }
