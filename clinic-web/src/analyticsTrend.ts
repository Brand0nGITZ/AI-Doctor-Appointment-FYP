export type TrendGrouping = 'day' | 'week' | 'month'
export interface TrendBucket { label: string; from: string; to: string; count: number }

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec']

export const GROUPING_LABEL: Record<TrendGrouping, string> = { day: 'Day', week: 'Week (Monday to Sunday)', month: 'Month' }

/** Short ranges read best day by day, a few weeks week by week, and longer ranges month by month. */
export function defaultGrouping(days: number): TrendGrouping {
  return days <= 14 ? 'day' : days <= 62 ? 'week' : 'month'
}

function parse(date: string) {
  const [year, month, day] = date.split('-').map(Number)
  return new Date(year, month - 1, day)
}

function iso(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function dayMonth(date: string) {
  const value = parse(date)
  return `${value.getDate()} ${MONTHS[value.getMonth()]}`
}

/** e.g. "2–8 Nov", or "30 Nov–6 Dec" when a week crosses into the next month. */
function rangeLabel(from: string, to: string) {
  if (from === to) return dayMonth(from)
  const start = parse(from), end = parse(to)
  return start.getMonth() === end.getMonth() ? `${start.getDate()}–${dayMonth(to)}` : `${dayMonth(from)}–${dayMonth(to)}`
}

/**
 * Adds daily counts into days, Monday-to-Sunday weeks or calendar months. The first and last group are cut to the
 * selected range, and their labels say so. Dates that cannot be read are kept as single days.
 */
export function groupTrend(points: { date: string; count: number }[], grouping: TrendGrouping): TrendBucket[] {
  if (grouping === 'day' || points.some(point => Number.isNaN(parse(point.date).getTime())))
    return points.map(point => ({ label: Number.isNaN(parse(point.date).getTime()) ? point.date : dayMonth(point.date), from: point.date, to: point.date, count: point.count }))
  const buckets = new Map<string, TrendBucket>()
  for (const point of points) {
    const date = parse(point.date)
    const key = grouping === 'month'
      ? `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
      : iso(new Date(date.getFullYear(), date.getMonth(), date.getDate() - (date.getDay() + 6) % 7))
    const bucket = buckets.get(key)
    if (bucket) { bucket.count += point.count; bucket.to = point.date }
    else buckets.set(key, { label: '', from: point.date, to: point.date, count: point.count })
  }
  return [...buckets.values()].map(bucket => ({
    ...bucket,
    label: grouping === 'month' ? `${MONTHS[parse(bucket.from).getMonth()]} ${parse(bucket.from).getFullYear()}` : rangeLabel(bucket.from, bucket.to),
  }))
}

/** Round axis steps (1, 2, 5, 10, ...) so the gridlines read cleanly. Returns the ticks from 0 to the top. */
export function axisTicks(max: number) {
  if (max <= 0) return [0, 1]
  const rough = max / 4
  const magnitude = 10 ** Math.floor(Math.log10(rough))
  // Appointment counts are whole numbers, so a step is never smaller than 1.
  const step = Math.max(1, [1, 2, 5, 10].map(factor => factor * magnitude).find(value => value >= rough) || magnitude * 10)
  const top = Math.ceil(max / step) * step
  return Array.from({ length: Math.round(top / step) + 1 }, (_, index) => Math.round(index * step * 100) / 100)
}
