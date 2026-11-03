import { describe, expect, it } from 'vitest'
import { analyticsCsvContent } from './analyticsExport'
import type { AnalyticsDashboard } from './types'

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
}

describe('analyticsCsvContent', () => {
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
