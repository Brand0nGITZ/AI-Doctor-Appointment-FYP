import { useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import axios from 'axios'
import { api } from './api'
import { useAuth } from './AuthContext'
import { credentialError } from './validation'
import type { ApiErrorBody } from './types'

/** Status of a clinic registration that is not yet verified, with a way to send corrected documents when asked. */
export function RegistrationStatusPage() {
  const { profile, logout, refreshProfile } = useAuth()
  const [registrationNumber, setRegistrationNumber] = useState('')
  const [businessRegistration, setBusinessRegistration] = useState<File>()
  const [practiceLicence, setPracticeLicence] = useState<File>()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [sent, setSent] = useState(false)
  if (!profile) return null
  const status = profile.verificationStatus
  const rejected = status === 'REJECTED'
  const needsInfo = status === 'ADDITIONAL_INFO'
  const reasons = (profile.rejectionReason || '').split('\n').map(line => line.trim()).filter(Boolean)

  async function resubmit(event: FormEvent) {
    event.preventDefault()
    const fileProblem = (businessRegistration && credentialError(businessRegistration)) || (practiceLicence && credentialError(practiceLicence))
    if (fileProblem) { setError(fileProblem); return }
    if (!businessRegistration && !practiceLicence && !registrationNumber.trim()) { setError('Upload at least one corrected document, or correct the SSM number.'); return }
    setBusy(true); setError('')
    try {
      const body = new FormData()
      if (registrationNumber.trim()) body.append('registrationNumber', registrationNumber.trim())
      if (businessRegistration) body.append('businessRegistration', businessRegistration)
      if (practiceLicence) body.append('practiceLicence', practiceLicence)
      await api.put('/api/clinic-registration/documents', body)
      setSent(true); setBusinessRegistration(undefined); setPracticeLicence(undefined); setRegistrationNumber('')
      await refreshProfile()
    } catch (caught) {
      setError(axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'The documents could not be sent.' : 'The documents could not be sent.')
    } finally { setBusy(false) }
  }

  const tone = rejected ? 'rejected' : needsInfo ? 'info' : 'pending'
  return <div className="portal-page status-page"><nav><Link className="brand dark" to="/"><span className="brand-mark" />CareLink</Link><div className="status-account"><span>{profile.name}</span><button className="text-button" onClick={logout}>Sign out</button></div></nav>
    <main className="status-content">
      <header className="status-header"><span className="eyebrow">Clinic verification</span><h1>Application status</h1><p>CareLink checks your documents automatically and emails you whenever the status changes.</p></header>
      <div className={`status-badge ${tone}`}>{rejected ? 'Rejected' : needsInfo ? 'Documents needed' : 'Checking documents'}</div>
      <section className={`status-card ${tone}`}>
        <div className="status-card-title"><div className="status-symbol">{rejected ? '×' : needsInfo ? '!' : '⌛'}</div><div><h2>{rejected ? 'Registration rejected' : needsInfo ? 'More documents needed' : 'Registration being checked'}</h2><p>Registration {profile.registrationNumber} · {profile.name}</p></div></div>
        {rejected ? <>
          <h3>Reason</h3><div className="reason-box"><p>{profile.rejectionReason || 'No reason was provided. Please contact the CareLink administrator.'}</p></div>
          <h3>What you can do</h3><ol className="next-steps"><li>Review the reason above.</li><li>Contact the CareLink administrator before registering again.</li></ol>
        </> : needsInfo ? <>
          {sent ? <div className="pending-message"><strong>Corrected documents received.</strong><p>CareLink is checking them now. You will get an email with the result.</p></div> : null}
          <h3>What needs fixing</h3>
          <ul className="status-reasons">{reasons.length ? reasons.map(reason => <li key={reason}>{reason}</li>) : <li>Please contact the CareLink administrator for details.</li>}</ul>
          <form className="resubmit-form" onSubmit={resubmit}>
            <h3>Send corrected documents</h3>
            <label><span>Corrected SSM number (only if it was wrong)</span><input value={registrationNumber} onChange={event => { setRegistrationNumber(event.target.value); setError('') }} placeholder={profile.registrationNumber} /></label>
            <label><span>SSM certificate or e-Info profile</span><input type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={event => { setBusinessRegistration(event.target.files?.[0]); setError('') }} /></label>
            <label><span>KKM private clinic registration certificate (Act 586)</span><input type="file" accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={event => { setPracticeLicence(event.target.files?.[0]); setError('') }} /></label>
            <small>Upload only the documents that need replacing. PDF, JPG or PNG, up to 10 MB each.</small>
            {error ? <div className="alert error" role="alert">{error}</div> : null}
            <button className="primary" disabled={busy}>{busy ? 'Sending…' : 'Send for checking'}</button>
          </form>
        </> : <>
          <div className="pending-message"><strong>Your application was received.</strong><p>CareLink is reading your SSM certificate and practice licence. This usually takes a minute or two.</p></div>
          <h3>What happens next</h3><ol className="next-steps"><li>CareLink checks the SSM number and the KKM certificate against your form.</li><li>You get an email saying the clinic is approved, or which documents are still needed.</li><li>Approved clinics get dashboard access the next time they sign in.</li></ol>
          <button className="secondary status-action" type="button" onClick={() => void refreshProfile()}>Check status again</button>
        </>}
        <button className="primary status-action" onClick={logout}>Sign out</button>
      </section>
    </main></div>
}
