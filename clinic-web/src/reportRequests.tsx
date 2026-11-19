import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from './api'
import type { Treatment } from './types'

/**
 * CLI-142: medical reports patients asked this doctor for and are still waiting on. One shared copy for the
 * sidebar count, the dashboard card, the records page and the pop-up alerts. It lives outside React because each
 * doctor page mounts its own layout, so state kept in the layout would reset on every page change.
 */
const POLL_MS = 30_000
const DAY_MS = 24 * 60 * 60 * 1000
export const DUE_SOON_DAYS = 2

/** Null until the first answer arrives for the doctor now logged in. */
let latest: Treatment[] | null = null
let timer: number | undefined
const listeners = new Set<(requests: Treatment[] | null) => void>()

export async function refreshReportRequests() {
  try {
    latest = (await api.get<Treatment[]>('/api/treatments/report-requests')).data
    listeners.forEach(listener => listener(latest))
  } catch {
    // The pages still work; the next poll tries again.
  }
}

/** On sign-out, so the next doctor on this browser never sees these requests. */
export function resetReportRequests() {
  latest = null
  alertOwner = ''
  showAlerts([])
}

export function useReportRequests() { return useSharedRequests() ?? [] }

function useSharedRequests() {
  const [requests, setRequests] = useState<Treatment[] | null>(latest)
  useEffect(() => {
    listeners.add(setRequests)
    if (listeners.size === 1) {
      void refreshReportRequests()
      timer = window.setInterval(() => void refreshReportRequests(), POLL_MS)
    }
    return () => {
      listeners.delete(setRequests)
      if (listeners.size === 0) window.clearInterval(timer)
    }
  }, [])
  return requests
}

export type ReportUrgency = 'overdue' | 'soon' | 'normal'

export function reportUrgency(request: Pick<Treatment, 'medicalReportDueAt'>, now = Date.now()): ReportUrgency {
  const due = new Date(request.medicalReportDueAt || '').getTime()
  if (Number.isNaN(due)) return 'normal'
  if (now > due) return 'overdue'
  return due - now <= DUE_SOON_DAYS * DAY_MS ? 'soon' : 'normal'
}

const money = new Intl.NumberFormat('en-MY', { style: 'currency', currency: 'MYR' })

const shortDate = (value?: string | null) =>
  value ? new Date(value).toLocaleDateString('en-MY', { day: 'numeric', month: 'short', year: 'numeric' }) : ''

/** "Due by 3 Dec 2026", "Due in 2 days · 3 Dec 2026" or "Overdue since 3 Dec 2026". */
export function reportDueLabel(request: Pick<Treatment, 'medicalReportDueAt'>, now = Date.now()) {
  const urgency = reportUrgency(request, now)
  const due = shortDate(request.medicalReportDueAt)
  if (urgency === 'overdue') return `Overdue since ${due}`
  if (urgency === 'soon') {
    const days = Math.max(0, Math.ceil((new Date(request.medicalReportDueAt!).getTime() - now) / DAY_MS))
    return days <= 0 ? `Due today · ${due}` : `Due in ${days} day${days === 1 ? '' : 's'} · ${due}`
  }
  return `Due by ${due}`
}

export const requestedLabel = (request: Pick<Treatment, 'medicalReportRequestedAt'>) =>
  `Requested ${shortDate(request.medicalReportRequestedAt)}`

interface ReportAlert { id: string; kind: 'new' | 'soon' | 'overdue'; request: Treatment }

/**
 * Which pop-ups to add for this poll. Requests already there on the first poll after login are not "new", but
 * an overdue or due-soon one still pops up, so overdue reports nag at every login until written.
 */
export function newReportAlerts(requests: Treatment[], seen: Set<string>, firstPoll: boolean, now = Date.now()) {
  const alerts: ReportAlert[] = []
  for (const request of requests) {
    const urgency = reportUrgency(request, now)
    const kind = urgency !== 'normal' ? urgency : firstPoll ? null : 'new'
    const key = `${request.id}:${kind}`
    if (!seen.has(`${request.id}:seen`)) {
      seen.add(`${request.id}:seen`)
      if (kind && !seen.has(key)) { seen.add(key); alerts.push({ id: key, kind, request }) }
    } else if (urgency !== 'normal' && !seen.has(key)) {
      seen.add(key); alerts.push({ id: key, kind: urgency, request })
    }
  }
  return alerts
}

// Reset when another doctor logs in, so their overdue reports pop up too.
let alertOwner = ''
let seen = new Set<string>()
let firstPoll = true
let visible: ReportAlert[] = []
const alertListeners = new Set<(alerts: ReportAlert[]) => void>()

function showAlerts(next: ReportAlert[]) {
  visible = next
  alertListeners.forEach(listener => listener(visible))
}

export function DoctorReportAlerts({ owner }: { owner: string }) {
  const requests = useSharedRequests()
  const [alerts, setAlerts] = useState<ReportAlert[]>(visible)

  useEffect(() => {
    alertListeners.add(setAlerts)
    return () => { alertListeners.delete(setAlerts) }
  }, [])

  useEffect(() => {
    if (owner !== alertOwner) { alertOwner = owner; seen = new Set(); firstPoll = true; showAlerts([]) }
    if (requests === null) return
    const added = newReportAlerts(requests, seen, firstPoll)
    firstPoll = false
    if (added.length) showAlerts([...visible, ...added].slice(-5))
  }, [requests, owner])

  if (alerts.length === 0) return null
  return <aside className="clinic-notification-stack" aria-label="Medical report requests" aria-live="polite">
    {alerts.map(alert => <article key={alert.id} role="status"
      className={`clinic-notification ${alert.kind === 'overdue' ? 'cancelled' : alert.kind === 'soon' ? 'report-soon' : 'requested'}`}>
      <span className="clinic-notification-icon" aria-hidden="true">{alert.kind === 'new' ? '+' : '!'}</span>
      <div className="clinic-notification-copy">
        <span>Medical report</span>
        <strong>{alert.kind === 'new' ? 'New report request' : alert.kind === 'soon' ? 'Report due soon' : 'Report overdue'}</strong>
        {/* A patient can have several visits on one day, so the alert names the visit and links to it. */}
        <p>{alert.request.patientName} ({alert.request.patientReference}) asked for the medical report for their visit on {shortDate(alert.request.visitDate)}: {alert.request.diagnosis}, {money.format(Number(alert.request.totalAmount))}.</p>
        <small>{reportDueLabel(alert.request)}</small>
        <Link className="clinic-notification-link" to={`/doctor/medical-records?visit=${alert.request.id}`}
          onClick={() => showAlerts(visible.filter(item => item.id !== alert.id))}>Show visit</Link>
      </div>
      <button type="button" onClick={() => showAlerts(visible.filter(item => item.id !== alert.id))}
        aria-label={`Dismiss report alert for ${alert.request.patientName}`}>×</button>
    </article>)}
  </aside>
}
