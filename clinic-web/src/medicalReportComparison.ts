import type { DoctorMedicalReport, ExtractedMedicalValue } from './types'

export interface ComparisonRow {
  name: string
  earlier: ExtractedMedicalValue
  latest: ExtractedMedicalValue
  change: string
}

export interface ReportComparison {
  earlier: DoctorMedicalReport
  latest: DoctorMedicalReport
  rows: ComparisonRow[]
  unmatchedCount: number
}

export function extractedValues(report: DoctorMedicalReport): ExtractedMedicalValue[] {
  if (!report.extractedData) return []
  try {
    const parsed = JSON.parse(report.extractedData) as { values?: ExtractedMedicalValue[] }
    return Array.isArray(parsed.values) ? parsed.values : []
  } catch { return [] }
}

function comparisonKey(name: string) {
  return name.toLowerCase().replace(/[^a-z0-9]/g, '')
}

function byTest(report: DoctorMedicalReport) {
  const tests = new Map<string, ExtractedMedicalValue>()
  for (const value of extractedValues(report)) {
    const key = comparisonKey(value.name)
    if (key && !tests.has(key)) tests.set(key, value)
  }
  return tests
}

function decimals(value: string) {
  return value.split('.')[1]?.length ?? 0
}

/** The change between two results, or a dash when they cannot be subtracted (text results, different units). */
export function changeBetween(earlier: ExtractedMedicalValue, latest: ExtractedMedicalValue) {
  const number = /^-?\d+(\.\d+)?$/
  const from = earlier.value.trim()
  const to = latest.value.trim()
  if (!number.test(from) || !number.test(to) || (earlier.unit || '') !== (latest.unit || '')) return '—'
  const change = (Number(to) - Number(from)).toFixed(Math.max(decimals(from), decimals(to)))
  if (Number(change) === 0) return '0'
  return Number(change) > 0 ? `+${change}` : change
}

export function shareTests(first: DoctorMedicalReport, second: DoctorMedicalReport) {
  const tests = byTest(first)
  return [...byTest(second).keys()].some(key => tests.has(key))
}

export function compareReports(first: DoctorMedicalReport, second: DoctorMedicalReport): ReportComparison {
  const firstIsEarlier = first.reportDate === second.reportDate
    ? first.createdAt <= second.createdAt
    : first.reportDate < second.reportDate
  const [earlier, latest] = firstIsEarlier ? [first, second] : [second, first]
  const earlierTests = byTest(earlier)
  const latestTests = byTest(latest)
  const rows: ComparisonRow[] = []
  latestTests.forEach((value, key) => {
    const previous = earlierTests.get(key)
    if (previous) rows.push({ name: value.name, earlier: previous, latest: value, change: changeBetween(previous, value) })
  })
  return { earlier, latest, rows, unmatchedCount: earlierTests.size + latestTests.size - rows.length * 2 }
}
