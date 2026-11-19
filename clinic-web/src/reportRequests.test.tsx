import { newReportAlerts, reportDueLabel, reportUrgency } from './reportRequests'
import { requestsFirst } from './DoctorMedicalRecordsPage'
import type { Treatment } from './types'

const now = new Date('2026-11-19T10:00:00+08:00').getTime()
const day = 24 * 60 * 60 * 1000

function visit(id: string, dueInDays: number | null, written = false): Treatment {
  return {
    id, appointmentId: 'a', patientReference: 'PT', patientName: `Patient ${id}`, doctorName: 'Dr', visitDate: '2026-11-11',
    diagnosis: 'Flu', consultationFee: 50, medicationSubtotal: 0, totalAmount: 50, status: 'COMPLETED', prescriptions: [],
    medicalReport: written ? { symptoms: 's', diagnosis: 'd', treatmentReasons: 't', updatedAt: '' } : null,
    medicalReportRequestedAt: dueInDays === null ? null : new Date(now + (dueInDays - 14) * day).toISOString(),
    medicalReportDueAt: dueInDays === null ? null : new Date(now + dueInDays * day).toISOString(),
  }
}

describe('medical report requests', () => {
  it('turns amber two days before the deadline and red after it', () => {
    expect(reportUrgency(visit('a', 10), now)).toBe('normal')
    expect(reportUrgency(visit('a', 2), now)).toBe('soon')
    expect(reportUrgency(visit('a', -1), now)).toBe('overdue')
    expect(reportDueLabel(visit('a', 2), now)).toMatch(/^Due in 2 days · /)
    expect(reportDueLabel(visit('a', -1), now)).toMatch(/^Overdue since /)
  })

  it('puts waiting requests first, soonest due first', () => {
    const order = requestsFirst([visit('plain', null), visit('later', 10), visit('done', 1, true), visit('sooner', 3)])
    expect(order.map(item => item.id)).toEqual(['sooner', 'later', 'plain', 'done'])
  })

  it('pops up overdue requests at login, then new and newly due ones once each', () => {
    const seen = new Set<string>()
    const atLogin = newReportAlerts([visit('old', 10), visit('late', -1)], seen, true, now)
    expect(atLogin.map(alert => alert.id)).toEqual(['late:overdue'])

    const later = newReportAlerts([visit('old', 10), visit('late', -1), visit('fresh', 14)], seen, false, now)
    expect(later.map(alert => alert.id)).toEqual(['fresh:new'])

    const twelveDaysOn = now + 12 * day
    const due = newReportAlerts([visit('old', 10), visit('late', -1), visit('fresh', 14)], seen, false, twelveDaysOn)
    expect(due.map(alert => alert.id)).toEqual(['old:overdue', 'fresh:soon'])
    expect(newReportAlerts([visit('old', 10), visit('fresh', 14)], seen, false, twelveDaysOn)).toEqual([])
  })
})
