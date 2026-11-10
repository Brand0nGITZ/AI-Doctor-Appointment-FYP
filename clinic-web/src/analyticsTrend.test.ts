import { describe, expect, it } from 'vitest'
import { axisTicks, defaultGrouping, groupTrend } from './analyticsTrend'

// 1 Nov 2026 is a Sunday, so the first week holds one day and the next starts on Monday 2 Nov.
const days = Array.from({ length: 40 }, (_, index) => {
  const date = new Date(2026, 10, 1 + index)
  return { date: `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`, count: 1 }
})

describe('analytics trend grouping', () => {
  it('chooses days, weeks or months from the length of the range', () => {
    expect(defaultGrouping(14)).toBe('day')
    expect(defaultGrouping(31)).toBe('week')
    expect(defaultGrouping(90)).toBe('month')
  })

  it('groups Monday-to-Sunday weeks and cuts the first and last to the range', () => {
    const weeks = groupTrend(days, 'week')
    expect(weeks[0]).toMatchObject({ label: '1 Nov', count: 1 })
    expect(weeks[1]).toMatchObject({ label: '2–8 Nov', count: 7 })
    expect(weeks.find(week => week.from === '2026-11-30')).toMatchObject({ label: '30 Nov–6 Dec', count: 7 })
    expect(weeks.reduce((sum, week) => sum + week.count, 0)).toBe(40)
  })

  it('groups calendar months', () => {
    expect(groupTrend(days, 'month')).toEqual([
      { label: 'Nov 2026', from: '2026-11-01', to: '2026-11-30', count: 30 },
      { label: 'Dec 2026', from: '2026-12-01', to: '2026-12-10', count: 10 },
    ])
  })

  it('labels single days', () => {
    expect(groupTrend(days.slice(0, 2), 'day').map(day => day.label)).toEqual(['1 Nov', '2 Nov'])
  })

  it('picks round axis steps', () => {
    expect(axisTicks(7)).toEqual([0, 2, 4, 6, 8])
    expect(axisTicks(30)).toEqual([0, 10, 20, 30])
    expect(axisTicks(0)).toEqual([0, 1])
  })
})
