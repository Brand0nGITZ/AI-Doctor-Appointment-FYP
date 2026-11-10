import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { BrowserCodeReader, BrowserQRCodeReader, type IScannerControls } from '@zxing/browser'
import { BarcodeFormat, DecodeHintType } from '@zxing/library'
import axios from 'axios'
import { api } from './api'
import { ClinicLayout } from './ClinicLayout'
import type { ApiErrorBody, AttendanceCheckInResult } from './types'

const CAMERA_KEY = 'carelink.checkInCamera'
/** The same code read again within this time is ignored, so one QR held up is not checked twice. */
const REPEAT_IGNORE_MS = 4000
/** After this long without a readable code, the page suggests the fallbacks. */
const SLOW_SCAN_MS = 15000

function apiMessage(caught: unknown) {
  return axios.isAxiosError<ApiErrorBody>(caught)
    ? caught.response?.data?.message || (caught.response ? 'The attendance code could not be verified.' : 'The server could not be reached. Check the connection and try again.')
    : 'The attendance code could not be verified.'
}

/** Plain-language reasons the browser refused the camera, with what to do next. */
export function cameraProblem(caught: unknown) {
  const name = caught instanceof DOMException || caught instanceof Error ? caught.name : ''
  if (!window.isSecureContext) return 'The camera only works on a secure (https) page or on localhost. Use the photo or code options below.'
  if (name === 'NotAllowedError' || name === 'SecurityError') return 'Camera permission was blocked. Allow the camera in the browser address bar, then try again, or use the options below.'
  if (name === 'NotFoundError' || name === 'OverconstrainedError') return 'No camera was found. Connect a webcam, or use the photo or code options below.'
  if (name === 'NotReadableError' || name === 'AbortError') return 'The camera is being used by another app (for example Zoom or Teams). Close it and try again, or use the options below.'
  return 'The camera could not be started. Use the photo or code options below.'
}

/** e.g. "Mon, 9 Nov 2026 · 9:00–9:20 AM" */
function appointmentLabel(date: string, start: string, end: string) {
  const day = new Intl.DateTimeFormat('en-MY', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' }).format(new Date(`${date}T00:00:00`))
  const time = (value: string) => { const [hour, minute] = value.split(':').map(Number); return `${hour % 12 || 12}:${String(minute).padStart(2, '0')}` }
  return `${day} · ${time(start)}–${time(end)} ${Number(end.slice(0, 2)) >= 12 ? 'PM' : 'AM'}`
}

function readStoredCamera() {
  try { return localStorage.getItem(CAMERA_KEY) || '' } catch { return '' }
}

function newReader() {
  // Try harder on each frame: patient phone screens are often dim, small or tilted.
  const hints = new Map<DecodeHintType, unknown>([[DecodeHintType.POSSIBLE_FORMATS, [BarcodeFormat.QR_CODE]], [DecodeHintType.TRY_HARDER, true]])
  return new BrowserQRCodeReader(hints, { delayBetweenScanAttempts: 150, delayBetweenScanSuccess: 600 })
}

export function AttendanceCheckInPage() {
  const videoRef = useRef<HTMLVideoElement | null>(null)
  const controlsRef = useRef<IScannerControls | null>(null)
  const validatingRef = useRef(false)
  const lastCodeRef = useRef<{ code: string; at: number } | null>(null)
  const manualRef = useRef<HTMLInputElement | null>(null)
  const [manualCode, setManualCode] = useState('')
  const [scanning, setScanning] = useState(false)
  const [slowScan, setSlowScan] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [cameraError, setCameraError] = useState('')
  const [result, setResult] = useState<AttendanceCheckInResult | null>(null)
  const [cameras, setCameras] = useState<MediaDeviceInfo[]>([])
  const [cameraId, setCameraId] = useState(readStoredCamera)

  function stopCamera() {
    controlsRef.current?.stop()
    controlsRef.current = null
    setScanning(false); setSlowScan(false)
  }

  useEffect(() => () => controlsRef.current?.stop(), [])

  // Offer a hint once the camera has been looking for a while without reading anything.
  useEffect(() => {
    if (!scanning) return
    const timer = window.setTimeout(() => setSlowScan(true), SLOW_SCAN_MS)
    return () => window.clearTimeout(timer)
  }, [scanning])

  async function loadCameras() {
    try {
      const devices = await BrowserCodeReader.listVideoInputDevices()
      setCameras(devices)
      if (cameraId && !devices.some(device => device.deviceId === cameraId)) setCameraId('')
    } catch { setCameras([]) }
  }

  async function verify(payload: string, source: 'camera' | 'manual' | 'photo') {
    const code = payload.trim()
    if (!code || validatingRef.current) return
    const last = lastCodeRef.current
    if (source === 'camera' && last && last.code === code && Date.now() - last.at < REPEAT_IGNORE_MS) return
    lastCodeRef.current = { code, at: Date.now() }
    validatingRef.current = true; setBusy(true); setError(''); setResult(null)
    try {
      const response = await api.post<AttendanceCheckInResult>('/api/attendance/check-in', { payload: code })
      setResult(response.data); setManualCode(''); stopCamera()
    } catch (caught) {
      // Keep the camera running after a refused code so the next patient can be scanned straight away.
      setError(apiMessage(caught))
    } finally { validatingRef.current = false; setBusy(false) }
  }

  async function startCamera(deviceId = cameraId) {
    stopCamera(); setError(''); setCameraError(''); setResult(null)
    if (!navigator.mediaDevices?.getUserMedia) { setCameraError(cameraProblem(new DOMException('', 'NotSupportedError'))); return }
    try {
      const reader = newReader()
      const preview = videoRef.current || undefined
      controlsRef.current = deviceId
        ? await reader.decodeFromVideoDevice(deviceId, preview, decoded => { if (decoded) void verify(decoded.getText(), 'camera') })
        // No saved choice: ask for the back camera on phones and tablets, any camera on a laptop.
        : await reader.decodeFromConstraints({ video: { facingMode: 'environment' } }, preview, decoded => { if (decoded) void verify(decoded.getText(), 'camera') })
      setScanning(true)
      void loadCameras() // device names are only available once permission is granted
    } catch (caught) {
      stopCamera(); setCameraError(cameraProblem(caught))
    }
  }

  function chooseCamera(event: ChangeEvent<HTMLSelectElement>) {
    const id = event.target.value
    setCameraId(id)
    try { if (id) localStorage.setItem(CAMERA_KEY, id); else localStorage.removeItem(CAMERA_KEY) } catch { /* private window */ }
    if (scanning) void startCamera(id)
  }

  async function readPhoto(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setError(''); setResult(null)
    const url = URL.createObjectURL(file)
    try {
      const decoded = await newReader().decodeFromImageUrl(url)
      await verify(decoded.getText(), 'photo')
    } catch {
      setError('No QR code could be read from that photo. Take a sharper, closer photo of the QR, or type the code under it.')
    } finally { URL.revokeObjectURL(url) }
  }

  function submitManual(event: FormEvent) { event.preventDefault(); void verify(manualCode, 'manual') }

  function nextPatient() { setResult(null); setError(''); manualRef.current?.focus() }

  return <ClinicLayout><section className="attendance-page">
    <header className="slots-header"><div><span className="eyebrow">Front desk attendance</span><h1>Scan patient attendance QR</h1><p>Appointment codes work from 30 minutes before the appointment until it ends. For a 9:00–9:20 AM booking, that is 8:30–9:20 AM.</p></div></header>
    <div className="attendance-grid">
      <section className="attendance-scanner-card">
        <div className={`scanner-preview ${scanning ? 'active' : ''}`}><video ref={videoRef} muted playsInline /><div className="scanner-frame" aria-hidden="true" /><span>{busy ? 'Checking code…' : scanning ? 'Hold the patient’s QR inside the frame' : 'Camera scanner is stopped'}</span></div>
        {cameraError ? <div className="alert error scanner-alert" role="alert">{cameraError}</div> : null}
        {slowScan && !busy ? <p className="scanner-hint">Not reading? Ask the patient to turn up screen brightness and hold the phone 15–25 cm away, or use a photo or the code below.</p> : null}
        <div className="scanner-actions">
          <button className="primary" type="button" disabled={busy || scanning} onClick={() => void startCamera()}>{scanning ? 'Scanning…' : 'Start camera'}</button>
          {scanning ? <button className="secondary" type="button" onClick={stopCamera}>Stop camera</button> : null}
          {cameras.length > 1 ? <select className="camera-select" value={cameraId} onChange={chooseCamera} aria-label="Camera">
            <option value="">Default camera</option>
            {cameras.map((camera, index) => <option key={camera.deviceId} value={camera.deviceId}>{camera.label || `Camera ${index + 1}`}</option>)}
          </select> : null}
        </div>
        <div className="scanner-fallbacks">
          <label className="qr-upload"><span>Camera not working? Read a photo of the QR</span><input type="file" accept="image/*" capture="environment" disabled={busy} onChange={event => void readPhoto(event)} /></label>
          <form className="manual-code-form" onSubmit={submitManual}><label><span>Check-in code or handheld scanner</span><input ref={manualRef} value={manualCode} onChange={event => setManualCode(event.target.value)} placeholder="e.g. CL-1A2B3C4D" autoComplete="off" spellCheck={false} /><small>Type the code shown under the patient’s QR, or click here and scan with a USB barcode scanner. Confirm the patient’s identity before checking in.</small></label><button className="secondary" disabled={busy || !manualCode.trim()}>{busy ? 'Checking…' : 'Verify code'}</button></form>
        </div>
      </section>
      <aside className="attendance-result-card" aria-live="polite">
        {error ? <div className="attendance-state invalid"><span>×</span><h2>Check-in unavailable</h2><p>{error}</p>{scanning ? <p className="scanner-hint">The camera is still on. Scan another code when ready.</p> : null}<button type="button" className="secondary" onClick={() => setError('')}>Dismiss</button></div>
          : result ? <div className="attendance-state valid"><span>✓</span><h2>Attendance confirmed</h2><p>{result.message}</p><dl><div><dt>Patient</dt><dd>{result.patientName}</dd></div><div><dt>Clinic</dt><dd>{result.clinicName}</dd></div><div><dt>Appointment</dt><dd>{appointmentLabel(result.date, result.startTime, result.endTime)}</dd></div><div><dt>Doctor</dt><dd>{result.doctorName}</dd></div><div><dt>Reference</dt><dd>{result.patientReference}</dd></div><div><dt>Queue</dt><dd>Q{result.queueNumber}</dd></div>{result.verificationHash ? <div className="attendance-hash"><dt>Verification hash (HMAC-SHA256)</dt><dd><code>{result.verificationHash}</code><small>Matches the code under the patient's QR in their app.</small></dd></div> : null}</dl><button type="button" className="primary" onClick={nextPatient}>Check in next patient</button></div>
          : <div className="attendance-state idle"><span>QR</span><h2>Ready to check in</h2><p>Use the camera, a photo of the QR, a USB scanner, or the code shown under the patient’s QR.</p></div>}
      </aside>
    </div>
  </section></ClinicLayout>
}
