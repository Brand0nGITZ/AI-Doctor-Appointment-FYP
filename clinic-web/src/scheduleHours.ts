import type { ClinicScheduleException } from './types'

export const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'] as const
export type Day = typeof DAYS[number]
export interface DayHours { open: boolean; start: string; end: string; lunch: boolean; lunchStart: string; lunchEnd: string }
export type Hours = Record<Day, DayHours>
/** Opening hours on one date. Times are "HH:mm". */
export interface DateHours { startTime: string; endTime: string; breakStart?: string; breakEnd?: string }

/** Slots last 20 minutes and start on the hour or half hour, so one doctor has at most two an hour. */
export const SLOT_MINUTES = 20
export const GRID_MINUTES = 30
const DEFAULT_LUNCH = { lunchStart: '13:00', lunchEnd: '14:00' }

function sections(serialized: string | undefined | null) {
  const result = new Map<string, string>()
  for (const section of (serialized || '').split(';')) {
    const separator = section.indexOf(':')
    if (separator >= 0) result.set(section.slice(0, separator).trim().toLowerCase(), section.slice(separator + 1).trim())
  }
  return result
}

function range(value: string | undefined) {
  if (!value || value.toLowerCase() === 'closed') return null
  const [start, end] = value.split('-').map(part => part.trim())
  return start && end ? { start: start.slice(0, 5), end: end.slice(0, 5) } : null
}

/** Weekly hours and lunch breaks as stored by the server ("Monday: 09:00-18:00; ..."). */
export function parseHours(operatingHours: string, breakHours?: string | null): Hours {
  const open = sections(operatingHours)
  const breaks = sections(breakHours)
  return Object.fromEntries(DAYS.map(day => {
    const hours = range(open.get(day.toLowerCase()))
    const lunch = range(breaks.get(day.toLowerCase()))
    return [day, {
      open: Boolean(hours), start: hours?.start || '09:00', end: hours?.end || '18:00',
      lunch: Boolean(hours && lunch), lunchStart: lunch?.start || DEFAULT_LUNCH.lunchStart, lunchEnd: lunch?.end || DEFAULT_LUNCH.lunchEnd,
    }]
  })) as Hours
}

export function serializeHours(hours: Hours) {
  return DAYS.map(day => `${day}: ${hours[day].open ? `${hours[day].start}-${hours[day].end}` : 'Closed'}`).join('; ')
}

export function serializeBreaks(hours: Hours) {
  return DAYS.filter(day => hours[day].open && hours[day].lunch)
    .map(day => `${day}: ${hours[day].lunchStart}-${hours[day].lunchEnd}`).join('; ')
}

export const MIN_LUNCH_MINUTES = 30
export const MAX_LUNCH_MINUTES = 120

/** What is wrong with one day's hours, or an empty string. Used live on each row and again before saving. */
export function dayProblem(day: DayHours) {
  if (!day.open) return ''
  if (day.start >= day.end) return 'Closing time must be later than opening time.'
  if (day.lunch) return lunchProblem(day.start, day.end, day.lunchStart, day.lunchEnd)
  return ''
}

/** A lunch break sits inside opening hours and lasts 30 minutes to 2 hours. Returns a message, or an empty string. */
export function lunchProblem(start: string, end: string, lunchStart: string, lunchEnd: string) {
  if (!(lunchStart > start && lunchEnd < end)) return 'Lunch must start after opening and end before closing.'
  const length = minutes(lunchEnd) - minutes(lunchStart)
  if (length < MIN_LUNCH_MINUTES || length > MAX_LUNCH_MINUTES) return 'Lunch must last between 30 minutes and 2 hours.'
  return ''
}

/** A message for the first problem in the weekly hours, or an empty string when they are valid. */
export function hoursProblem(hours: Hours) {
  const openDays = DAYS.filter(day => hours[day].open)
  if (!openDays.length) return 'Set operating hours for at least one day.'
  const bad = openDays.find(day => dayProblem(hours[day]))
  return bad ? `${bad}: ${dayProblem(hours[bad])}` : ''
}

export function lunchFits(start: string, end: string, lunchStart: string, lunchEnd: string) {
  return !lunchProblem(start, end, lunchStart, lunchEnd)
}

/** Lunch can start any half hour after opening that still leaves 30 minutes of lunch before closing. */
export function lunchStartOptions(start: string, end: string) {
  return timeOptions().filter(time => time > start && minutes(time) + MIN_LUNCH_MINUTES < minutes(end))
}

/** Lunch ends 30 minutes to 2 hours after it starts, and before closing. */
export function lunchEndOptions(lunchStart: string, end: string) {
  return timeOptions().filter(time => {
    const length = minutes(time) - minutes(lunchStart)
    return length >= MIN_LUNCH_MINUTES && length <= MAX_LUNCH_MINUTES && time < end
  })
}

/** A sensible lunch for the given hours: 13:00-14:00 when it fits, otherwise the first hour that does. */
export function defaultLunch(start: string, end: string) {
  if (lunchFits(start, end, '13:00', '14:00')) return { lunchStart: '13:00', lunchEnd: '14:00' }
  for (const lunchStart of lunchStartOptions(start, end)) {
    const lunchEnd = lunchEndOptions(lunchStart, end)
    if (lunchEnd.length) return { lunchStart, lunchEnd: lunchEnd[Math.min(1, lunchEnd.length - 1)] }
  }
  return null
}

/** Every half hour of the day, for the opening, closing and lunch pickers. */
export function timeOptions() {
  return Array.from({ length: 48 }, (_, index) => `${String(Math.floor(index / 2)).padStart(2, '0')}:${index % 2 ? '30' : '00'}`)
}

export function weekdayName(date: string) {
  return new Intl.DateTimeFormat('en-US', { weekday: 'long' }).format(new Date(`${date}T00:00:00`)) as Day
}

/** The hours on a date: a special date if one is set, otherwise the weekly hours. Null when closed. */
export function hoursForDate(date: string, operatingHours: string | undefined, breakHours: string | undefined | null,
  exceptions: ClinicScheduleException[]): DateHours | null {
  const special = exceptions.find(item => item.date === date)
  if (special) return special.open && special.startTime && special.endTime ? {
    startTime: special.startTime.slice(0, 5), endTime: special.endTime.slice(0, 5),
    breakStart: special.breakStart?.slice(0, 5), breakEnd: special.breakEnd?.slice(0, 5),
  } : null
  if (!operatingHours) return null
  const day = parseHours(operatingHours, breakHours)[weekdayName(date)]
  return day.open ? { startTime: day.start, endTime: day.end, ...(day.lunch ? { breakStart: day.lunchStart, breakEnd: day.lunchEnd } : {}) } : null
}

function minutes(time: string) {
  const [hour, minute] = time.split(':').map(Number)
  return hour * 60 + minute
}

function clock(total: number) {
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`
}

export function addSlotLength(start: string) {
  return clock(minutes(start) + SLOT_MINUTES)
}

/** Start times for a 20-minute slot: on the hour or half hour, inside opening hours and outside lunch. */
export function slotStartTimes(hours: DateHours | null) {
  if (!hours) return []
  const open = minutes(hours.startTime)
  const close = minutes(hours.endTime)
  const lunch = hours.breakStart && hours.breakEnd ? [minutes(hours.breakStart), minutes(hours.breakEnd)] : null
  const starts: string[] = []
  for (let start = Math.ceil(open / GRID_MINUTES) * GRID_MINUTES; start + SLOT_MINUTES <= close && start + SLOT_MINUTES < 24 * 60; start += GRID_MINUTES) {
    if (lunch && start < lunch[1] && start + SLOT_MINUTES > lunch[0]) continue
    starts.push(clock(start))
  }
  return starts
}

export function hoursLabel(hours: DateHours) {
  return `${hours.startTime}–${hours.endTime}${hours.breakStart && hours.breakEnd ? ` (lunch ${hours.breakStart}–${hours.breakEnd})` : ''}`
}
