import { describe, expect, it, vi } from 'vitest'
import { analyticsCsvContent, exportAnalyticsPdf } from './analyticsExport'
import type { AnalyticsDashboard } from './types'

const pdf = vi.hoisted(() => ({ written: [] as unknown[], saved: 0 }))

vi.mock('jspdf', async importOriginal => {
  const actual = await importOriginal<typeof import('jspdf')>()
  return {
    jsPDF: function (...args: ConstructorParameters<typeof actual.jsPDF>) {
      const document = new actual.jsPDF(...args)
      const text = document.text.bind(document)
      document.text = ((value: unknown, ...rest: unknown[]) => { pdf.written.push(value); return (text as (...all: unknown[]) => unknown)(value, ...rest) }) as typeof document.text
      document.save = (() => { pdf.saved += 1; return document }) as unknown as typeof document.save
      return document
    },
  }
})

const dashboard: AnalyticsDashboard = {
  from: '2026-10-20',
  to: '2026-11-02',
  appointments: 12,
  completed: 8,
  noShow: 1,
  cancelled: 2,
  upcoming: 1,
  revenue: 620.5,
  outstanding: 45,
  completionRate: 66.7,
  dailyCompleted: [
    { date: '2026-11-01', count: 3 },
    { date: '2026-11-02', count: 5 },
  ],
  refreshedAt: '2026-11-02T10:30:00+08:00',
  hourlyDemand: [{ hour: 10, appointments: 7, noShows: 1, slotsOffered: 9 }, { hour: 11, appointments: 2, noShows: 0, slotsOffered: 4 }],
  peakHours: [10],
  weekdayDemand: [{ day: 'Monday', appointments: 9 }],
  busiestDays: ['Monday'],
  slotsOffered: 13, slotsBooked: 9, slotUtilization: 69, noShowRate: 11, cancellationRate: 17,
  checkedIn: 7, checkInDue: 8, onlineBookings: 10, walkIns: 2,
  averageWaitMinutes: 12, averageConsultationMinutes: null,
  doctorWorkload: [{ doctorName: 'Dr. Lee', appointments: 9, completed: 8, noShows: 1 }],
  topDiagnoses: [{ diagnosis: 'Flu, seasonal', count: 3 }],
}

describe('exportAnalyticsPdf', () => {
  it('groups the trend by week and notes visits outside opening hours', async () => {
    const days = Array.from({ length: 20 }, (_, index) => ({ date: `2026-11-${String(index + 1).padStart(2, '0')}`, count: 1 }))

    await exportAnalyticsPdf({ ...dashboard, dailyCompleted: days, openingHour: 9, closingHour: 17, outsideHoursAppointments: 2 }, 'BrightCare', 'week')

    for (const expected of ['Completed appointments by week', 'Week (Monday to Sunday)', '2–8 Nov', 'Hour of the day (clinic open 09:00–18:00)',
      '2 appointment(s) started outside opening hours and are not shown in this chart.']) expect(pdf.written).toContain(expected)
    // The next test counts saved reports from zero.
    pdf.saved = 0
  })

  it('builds a report with the insights, including when a period has no data', async () => {
    await exportAnalyticsPdf({ ...dashboard, dailyCompleted: Array.from({ length: 60 }, (_, day) => ({ date: `day-${day}`, count: day })) }, 'BrightCare')
    await exportAnalyticsPdf({ ...dashboard, hourlyDemand: [], peakHours: [], busiestDays: [], doctorWorkload: [], topDiagnoses: [] }, 'BrightCare')
    await exportAnalyticsPdf({ ...dashboard, completed: 0, cancelled: 0, noShow: 0, upcoming: 0 }, 'BrightCare')
    await exportAnalyticsPdf({ ...dashboard, completed: 5, cancelled: 0, noShow: 0, upcoming: 0 }, 'BrightCare')

    expect(pdf.saved).toBe(4)
    expect(pdf.written).toContain('No appointments')
    for (const expected of ['Scheduling insights', 'Appointments by hour', 'Appointments by day', 'Doctor workload', 'Most common diagnoses', 'Completed appointments by day', 'Completed', 'Peak 7', 'Hour of the day', 'Appointments', 'Peak hour', 'Other hours', 'Completed appointments', 'Monday', '10:00–11:00', 'Not enough data']) expect(pdf.written).toContain(expected)
  })
})

describe('analyticsCsvContent', () => {
  it('includes the peak time and other scheduling insights', () => {
    const csv = analyticsCsvContent(dashboard, 'BrightCare Family Clinic')

    expect(csv).toContain('Peak time,10:00–11:00')
    expect(csv).toContain('Busiest day,Monday')
    expect(csv).toContain('Slot utilisation (%),69')
    expect(csv).toContain('Average consultation,Not enough data')
    expect(csv).toContain('10:00–11:00,7,1,9')
    expect(csv).toContain('Dr. Lee,9,8,1')
    expect(csv).toContain('"Flu, seasonal",3')
  })

  it('exports summary and daily completion data in a spreadsheet-friendly CSV', () => {
    const csv = analyticsCsvContent(dashboard, 'BrightCare Family Clinic')

    expect(csv.startsWith('\uFEFFCareLink analytics report')).toBe(true)
    expect(csv).toContain('Clinic,BrightCare Family Clinic')
    expect(csv).toContain('Revenue collected (MYR),620.50')
    expect(csv).toContain('Outstanding (MYR),45.00')
    expect(csv).toContain('2026-11-02,5')
  })

  it('escapes clinic names containing commas and quotes', () => {
    const csv = analyticsCsvContent(dashboard, 'Care, "Plus" Clinic')

    expect(csv).toContain('Clinic,"Care, ""Plus"" Clinic"')
  })
})
