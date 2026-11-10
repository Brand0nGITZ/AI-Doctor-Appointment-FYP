import { useCallback, useEffect, useRef, useState } from 'react'
import { api } from './api'
import type { QueueAppointment } from './types'

const POLL_INTERVAL_MS = 5000
const STORAGE_VERSION = 2
const MAX_VISIBLE_NOTIFICATIONS = 5
const RECENT_EVENT_WINDOW_MS = 10 * 60 * 1000

type AppointmentSnapshot = Record<string, QueueAppointment['status']>

interface ClinicNotification {
  id: string
  type: 'REQUESTED' | 'CANCELLED'
  patientName: string
  doctorName: string
  date: string
  startTime: string
}

interface StoredNotificationState {
  version: number
  initialized: boolean
  appointments: AppointmentSnapshot
  notifications: ClinicNotification[]
}

const emptyState = (): StoredNotificationState => ({
  version: STORAGE_VERSION,
  initialized: false,
  appointments: {},
  notifications: [],
})

function isoDate(date: Date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function pollingRange() {
  const from = new Date()
  const to = new Date()
  to.setDate(to.getDate() + 92)
  return { from: isoDate(from), to: isoDate(to) }
}

function storageKey(clinicId: string) {
  return `carelink:clinic-appointment-notifications:v${STORAGE_VERSION}:${clinicId}`
}

function readState(key: string): StoredNotificationState {
  try {
    const parsed = JSON.parse(sessionStorage.getItem(key) || '') as StoredNotificationState
    if (parsed.version === STORAGE_VERSION && parsed.appointments && Array.isArray(parsed.notifications)) return parsed
  } catch {
    // A missing or outdated session snapshot is safely replaced by a fresh baseline.
  }
  return emptyState()
}

function formatAppointmentTime(date: string, startTime: string) {
  return new Intl.DateTimeFormat('en-MY', { dateStyle: 'medium', timeStyle: 'short' })
    .format(new Date(`${date}T${startTime}`))
}

function formatAppointmentDate(date: string) {
  const [year, month, day] = date.split('-')
  return `${day}/${month}/${year}`
}

function isRecent(timestamp: string | undefined) {
  if (!timestamp) return false
  const elapsed = Date.now() - new Date(timestamp).getTime()
  return elapsed >= 0 && elapsed <= RECENT_EVENT_WINDOW_MS
}

export function ClinicAppointmentNotifications({ clinicId }: { clinicId: string }) {
  const key = storageKey(clinicId)
  const stateRef = useRef<StoredNotificationState>(readState(key))
  const [notifications, setNotifications] = useState<ClinicNotification[]>(stateRef.current.notifications)

  const persist = useCallback((next: StoredNotificationState) => {
    stateRef.current = next
    sessionStorage.setItem(key, JSON.stringify(next))
    setNotifications(next.notifications)
  }, [key])

  const poll = useCallback(async () => {
    if (document.visibilityState === 'hidden') return
    try {
      const response = await api.get<QueueAppointment[]>('/api/appointments', { params: pollingRange() })
      const previous = stateRef.current
      const appointments: AppointmentSnapshot = {}
      const additions: ClinicNotification[] = []

      for (const appointment of response.data) {
        appointments[appointment.id] = appointment.status
        const previousStatus = previous.appointments[appointment.id]
        const recentInitialEvent = !previous.initialized
          ? appointment.status === 'CANCELLED' && isRecent(appointment.updatedAt)
            ? 'CANCELLED'
            : appointment.bookingSource === 'ONLINE' && isRecent(appointment.createdAt)
              ? 'REQUESTED'
              : null
          : null
        const type = recentInitialEvent || (previous.initialized
          ? !previousStatus && appointment.bookingSource === 'ONLINE'
            ? 'REQUESTED'
            : previousStatus && previousStatus !== 'CANCELLED' && appointment.status === 'CANCELLED'
              ? 'CANCELLED'
              : null
          : null)

        if (type) additions.push({
          id: `${appointment.id}:${type}`,
          type,
          patientName: appointment.patientName,
          doctorName: appointment.doctorName,
          date: appointment.date,
          startTime: appointment.startTime,
        })
      }

      const knownIds = new Set(previous.notifications.map(notification => notification.id))
      const uniqueAdditions = additions.filter(notification => !knownIds.has(notification.id))
      const nextNotifications = uniqueAdditions.length > 0
        ? [...previous.notifications, ...uniqueAdditions].slice(-MAX_VISIBLE_NOTIFICATIONS)
        : previous.notifications
      persist({
        version: STORAGE_VERSION,
        initialized: true,
        appointments,
        notifications: nextNotifications,
      })
    } catch {
      // Appointment management remains usable if a background refresh temporarily fails.
    }
  }, [persist])

  useEffect(() => {
    void poll()
    const timer = window.setInterval(() => void poll(), POLL_INTERVAL_MS)
    const refresh = () => void poll()
    window.addEventListener('focus', refresh)
    document.addEventListener('visibilitychange', refresh)
    return () => {
      window.clearInterval(timer)
      window.removeEventListener('focus', refresh)
      document.removeEventListener('visibilitychange', refresh)
    }
  }, [poll])

  function dismiss(id: string) {
    persist({ ...stateRef.current, notifications: stateRef.current.notifications.filter(notification => notification.id !== id) })
  }

  if (notifications.length === 0) return null

  return <aside className="clinic-notification-stack" aria-label="Appointment notifications" aria-live="polite">
    {notifications.map(notification => <article className={`clinic-notification ${notification.type === 'CANCELLED' ? 'cancelled' : 'requested'}`} key={notification.id} role="status">
      <span className="clinic-notification-icon" aria-hidden="true">{notification.type === 'CANCELLED' ? '×' : '+'}</span>
      <div className="clinic-notification-copy">
        <span>CareLink</span>
        <strong>{notification.type === 'CANCELLED' ? 'Appointment cancellation' : 'New booking'}</strong>
        <p>{notification.type === 'CANCELLED' ? 'An appointment was cancelled' : 'A new appointment was booked'} for {formatAppointmentDate(notification.date)}.</p>
        <small>{notification.patientName} · {notification.doctorName} · {formatAppointmentTime(notification.date, notification.startTime)}</small>
      </div>
      <button type="button" onClick={() => dismiss(notification.id)} aria-label={`Dismiss ${notification.type === 'CANCELLED' ? 'cancellation' : 'appointment request'} from ${notification.patientName}`}>×</button>
    </article>)}
  </aside>
}
