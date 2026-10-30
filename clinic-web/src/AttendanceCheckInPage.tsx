import { useEffect, useRef, useState, type FormEvent } from 'react'
import { BrowserQRCodeReader, type IScannerControls } from '@zxing/browser'
import axios from 'axios'
import { api } from './api'
import { ClinicLayout } from './ClinicLayout'
import type { ApiErrorBody, AttendanceCheckInResult } from './types'

function apiMessage(caught: unknown) {
  return axios.isAxiosError<ApiErrorBody>(caught)
    ? caught.response?.data?.message || 'The attendance code could not be verified.'
    : 'The attendance code could not be verified.'
}

export function AttendanceCheckInPage() {
  const videoRef = useRef<HTMLVideoElement | null>(null)
  const controlsRef = useRef<IScannerControls | null>(null)
  const validatingRef = useRef(false)
  const [manualCode, setManualCode] = useState('')
  const [scanning, setScanning] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [result, setResult] = useState<AttendanceCheckInResult | null>(null)

  function stopCamera() {
    controlsRef.current?.stop()
    controlsRef.current = null
    setScanning(false)
  }

  useEffect(() => () => controlsRef.current?.stop(), [])

  async function verify(payload: string) {
    const code = payload.trim()
    if (!code || validatingRef.current) return
    validatingRef.current = true; setBusy(true); setError(''); setResult(null)
    try {
      const response = await api.post<AttendanceCheckInResult>('/api/attendance/check-in', { payload: code })
      setResult(response.data); setManualCode(''); stopCamera()
    } catch (caught) {
      setError(apiMessage(caught)); stopCamera()
    } finally { validatingRef.current = false; setBusy(false) }
  }

  async function startCamera() {
    stopCamera(); setError(''); setResult(null)
    try {
      const reader = new BrowserQRCodeReader(undefined, { delayBetweenScanAttempts: 250 })
      controlsRef.current = await reader.decodeFromVideoDevice(undefined, videoRef.current || undefined, decoded => {
        if (decoded) void verify(decoded.getText())
      })
      setScanning(true)
    } catch {
      setError('Camera access is unavailable. Allow camera permission, upload a QR screenshot, or paste the code below.')
    }
  }

  async function readImage(file: File | undefined) {
    if (!file) return
    setError(''); setResult(null)
    const url = URL.createObjectURL(file)
    try {
      const decoded = await new BrowserQRCodeReader().decodeFromImageUrl(url)
      await verify(decoded.getText())
    } catch {
      setError('No readable attendance QR was found in that image.')
    } finally { URL.revokeObjectURL(url) }
  }

  function submitManual(event: FormEvent) { event.preventDefault(); void verify(manualCode) }

  return <ClinicLayout><section className="attendance-page">
    <header className="slots-header"><div><span className="eyebrow">Front desk attendance</span><h1>Scan patient attendance QR</h1><p>Approved appointment codes work only during their scheduled consultation time.</p></div></header>
    <div className="attendance-grid">
      <section className="attendance-scanner-card">
        <div className={`scanner-preview ${scanning ? 'active' : ''}`}><video ref={videoRef} muted playsInline /><div className="scanner-frame" aria-hidden="true" /><span>{scanning ? 'Point the patient QR at the camera' : 'Camera scanner is stopped'}</span></div>
        <div className="scanner-actions"><button className="primary" type="button" disabled={busy || scanning} onClick={() => void startCamera()}>{scanning ? 'Scanning…' : 'Start laptop camera'}</button>{scanning ? <button className="secondary" type="button" onClick={stopCamera}>Stop camera</button> : null}</div>
        <label className="qr-upload"><span>Or upload a screenshot of the QR</span><input type="file" accept="image/*" disabled={busy} onChange={event => void readImage(event.target.files?.[0])} /></label>
        <form className="manual-code-form" onSubmit={submitManual}><label><span>Manual fallback code</span><textarea value={manualCode} onChange={event => setManualCode(event.target.value)} placeholder="Paste the attendance QR value" rows={3} /></label><button className="secondary" disabled={busy || !manualCode.trim()}>{busy ? 'Checking…' : 'Verify code'}</button></form>
      </section>
      <aside className="attendance-result-card" aria-live="polite">
        {error ? <div className="attendance-state invalid"><span>×</span><h2>Check-in unavailable</h2><p>{error}</p><button type="button" className="secondary" onClick={() => setError('')}>Scan another code</button></div>
          : result ? <div className="attendance-state valid"><span>✓</span><h2>Attendance confirmed</h2><p>{result.message}</p><dl><div><dt>Patient</dt><dd>{result.patientName}</dd></div><div><dt>Reference</dt><dd>{result.patientReference}</dd></div><div><dt>Doctor</dt><dd>{result.doctorName}</dd></div><div><dt>Queue</dt><dd>Q{result.queueNumber}</dd></div><div><dt>Appointment</dt><dd>{result.date} · {result.startTime.slice(0, 5)}–{result.endTime.slice(0, 5)}</dd></div></dl><button type="button" className="primary" onClick={() => setResult(null)}>Check in next patient</button></div>
          : <div className="attendance-state idle"><span>QR</span><h2>Ready to check in</h2><p>Use this laptop’s webcam, upload a QR screenshot, or paste its value for a presentation demo.</p></div>}
      </aside>
    </div>
  </section></ClinicLayout>
}
