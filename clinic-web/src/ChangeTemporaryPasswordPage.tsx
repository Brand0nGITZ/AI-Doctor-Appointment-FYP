import { useState, type FormEvent } from 'react'
import { updatePassword } from 'firebase/auth'
import { useNavigate } from 'react-router-dom'
import { auth } from './firebase'
import { api } from './api'
import { useAuth } from './AuthContext'

export function ChangeTemporaryPasswordPage() {
  const { refreshProfile, logout } = useAuth(); const navigate = useNavigate()
  const [password,setPassword]=useState(''); const [confirm,setConfirm]=useState(''); const [error,setError]=useState(''); const [busy,setBusy]=useState(false)
  async function submit(event:FormEvent){event.preventDefault();setError(''); if(password.length<10){setError('Use at least 10 characters.');return} if(password!==confirm){setError('Passwords do not match.');return} setBusy(true); try{if(!auth.currentUser) throw new Error(); await updatePassword(auth.currentUser,password); await api.post('/api/account/complete-password-change'); await refreshProfile(); navigate('/doctor/dashboard',{replace:true})}catch{setError('Password setup did not finish. Sign in again with your latest password and retry.')}finally{setBusy(false)}}
  return <main className="password-setup"><section><span className="eyebrow">First sign-in</span><h1>Create your private password</h1><p>The temporary password cannot be used to enter your dashboard after this step.</p>{error&&<div className="alert error">{error}</div>}<form onSubmit={submit}><label><span>New password</span><input type="password" autoComplete="new-password" required value={password} onChange={e=>setPassword(e.target.value)} /></label><label><span>Confirm password</span><input type="password" autoComplete="new-password" required value={confirm} onChange={e=>setConfirm(e.target.value)} /></label><button className="primary" disabled={busy}>{busy?'Saving…':'Set password and continue'}</button><button type="button" className="text-button" onClick={logout}>Sign out</button></form></section></main>
}
