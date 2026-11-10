import { describe, expect, it } from 'vitest'
import { defaultLunch, hoursForDate, hoursProblem, lunchEndOptions, lunchProblem, lunchStartOptions, parseHours, serializeBreaks, slotStartTimes } from './scheduleHours'

const WEEKLY = 'Monday: 09:00-18:00; Tuesday: 09:00-18:00; Wednesday: Closed; Thursday: 09:00-18:00; Friday: 09:00-18:00; Saturday: 09:00-13:00; Sunday: Closed'
const LUNCH = 'Monday: 13:00-14:00; Tuesday: 12:30-13:30'

describe('clinic hours with lunch breaks', () => {
  it('reads and writes weekly lunch breaks', () => {
    const hours = parseHours(WEEKLY, LUNCH)
    expect(hours.Monday).toMatchObject({ open: true, lunch: true, lunchStart: '13:00', lunchEnd: '14:00' })
    expect(hours.Saturday.lunch).toBe(false)
    expect(serializeBreaks(hours)).toBe(LUNCH)
  })

  it('drops the lunch break of a day that is now closed', () => {
    const hours = parseHours(WEEKLY, LUNCH)
    hours.Monday.open = false
    expect(serializeBreaks(hours)).toBe('Tuesday: 12:30-13:30')
  })

  it('refuses a lunch break outside opening hours', () => {
    const hours = parseHours(WEEKLY, LUNCH)
    hours.Monday.lunchStart = '08:30'
    expect(hoursProblem(hours)).toBe('Monday: Lunch must start after opening and end before closing.')
    expect(hoursProblem(parseHours(WEEKLY, LUNCH))).toBe('')
  })

  it('keeps lunch between 30 minutes and 2 hours', () => {
    expect(lunchProblem('09:00', '18:00', '12:00', '15:00')).toContain('between 30 minutes and 2 hours')
    expect(lunchProblem('09:00', '18:00', '13:00', '13:30')).toBe('')
    expect(lunchProblem('09:00', '18:00', '12:00', '14:00')).toBe('')
  })

  it('only offers lunch times that fit the day', () => {
    expect(lunchStartOptions('09:00', '11:00')).toEqual(['09:30', '10:00'])
    expect(lunchEndOptions('13:00', '18:00')).toEqual(['13:30', '14:00', '14:30', '15:00'])
    expect(lunchEndOptions('16:30', '18:00')).toEqual(['17:00', '17:30'])
    expect(defaultLunch('09:00', '18:00')).toEqual({ lunchStart: '13:00', lunchEnd: '14:00' })
    expect(defaultLunch('14:00', '20:00')).toEqual({ lunchStart: '14:30', lunchEnd: '15:30' })
    expect(defaultLunch('09:00', '10:00')).toBeNull()
  })

  it('offers slot starts on the hour or half hour, skipping lunch', () => {
    expect(slotStartTimes({ startTime: '09:00', endTime: '11:00' })).toEqual(['09:00', '09:30', '10:00', '10:30'])
    expect(slotStartTimes({ startTime: '12:00', endTime: '15:00', breakStart: '13:00', breakEnd: '14:00' }))
      .toEqual(['12:00', '12:30', '14:00', '14:30'])
    expect(slotStartTimes({ startTime: '08:45', endTime: '10:00' })).toEqual(['09:00', '09:30'])
    // A 20-minute slot at 10:00 ends exactly at a 10:20 closing time.
    expect(slotStartTimes({ startTime: '09:00', endTime: '10:20' })).toEqual(['09:00', '09:30', '10:00'])
    expect(slotStartTimes(null)).toEqual([])
  })

  it('uses a special date before the weekly hours', () => {
    // 2 November 2026 is a Monday.
    expect(hoursForDate('2026-11-02', WEEKLY, LUNCH, [])).toEqual({ startTime: '09:00', endTime: '18:00', breakStart: '13:00', breakEnd: '14:00' })
    expect(hoursForDate('2026-11-04', WEEKLY, LUNCH, [])).toBeNull()
    expect(hoursForDate('2026-11-02', WEEKLY, LUNCH, [{ date: '2026-11-02', open: false }])).toBeNull()
    expect(hoursForDate('2026-11-02', WEEKLY, LUNCH, [{ date: '2026-11-02', open: true, startTime: '10:00:00', endTime: '14:00:00' }]))
      .toEqual({ startTime: '10:00', endTime: '14:00', breakStart: undefined, breakEnd: undefined })
  })
})
