import { useCallback, useEffect, useMemo, useState } from 'react'
import axios from 'axios'
import { api } from './api'
import { AnalyticsInsights } from './AnalyticsInsights'
import { ClinicLayout } from './ClinicLayout'
import { useAuth } from './AuthContext'
import { exportAnalyticsCsv, exportAnalyticsPdf } from './analyticsExport'
import type { AnalyticsDashboard, ApiErrorBody } from './types'

function isoDate(date: Date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function currency(value: number) {
  return new Intl.NumberFormat('en-MY', { style: 'currency', currency: 'MYR' }).format(value)
}

export function AnalyticsDashboardPage() {
  const { profile } = useAuth()
  const defaults = useMemo(() => {
    const to = new Date(); const from = new Date(to); from.setDate(to.getDate() - 13)
    return { from: isoDate(from), to: isoDate(to) }
  }, [])
  const [range, setRange] = useState(defaults)
  const [data, setData] = useState<AnalyticsDashboard | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [exporting, setExporting] = useState<'pdf' | 'csv' | ''>('')

  async function exportReport(format: 'pdf' | 'csv') {
    if (!data) return
    setExporting(format); setError('')
    try {
      if (format === 'csv') exportAnalyticsCsv(data, profile?.name || 'Clinic')
      else await exportAnalyticsPdf(data, profile?.name || 'Clinic')
    } catch {
      setError(`The ${format.toUpperCase()} report could not be generated.`)
    } finally { setExporting('') }
  }

  const load = useCallback(async () => {
    if (!range.from || !range.to || range.to < range.from) { setError('Choose a valid date range.'); return }
    setLoading(true); setError('')
    try { setData((await api.get<AnalyticsDashboard>('/api/analytics', { params: range })).data) }
    catch (caught) {
      setError(axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || 'Analytics could not be loaded.' : 'Analytics could not be loaded.')
    } finally { setLoading(false) }
  }, [range])

  useEffect(() => { void load() }, [load])

  const chart = useMemo(() => {
    const points = data?.dailyCompleted || []
    const max = Math.max(1, ...points.map(point => point.count))
    return points.map((point, index) => ({
      ...point,
      x: points.length === 1 ? 50 : (index / (points.length - 1)) * 100,
      y: 92 - (point.count / max) * 76,
    }))
  }, [data])
  const polyline = chart.map(point => `${point.x},${point.y}`).join(' ')
  const outcomeMax = Math.max(1, data?.appointments || 0)

  return <ClinicLayout><section className="analytics-page">
    <header className="analytics-header">
      <div><h1>Analytics dashboard</h1><p>Monitor appointment activity, patient outcomes and clinic revenue.</p></div>
      <div className="analytics-controls">
        <label><span>From</span><input type="date" value={range.from} onChange={event => setRange({ ...range, from: event.target.value })} /></label>
        <label><span>To</span><input type="date" value={range.to} onChange={event => setRange({ ...range, to: event.target.value })} /></label>
        <div className="analytics-export-actions" aria-label="Export analytics report">
          <button type="button" className="secondary" disabled={!data || Boolean(exporting)} onClick={() => void exportReport('csv')}>{exporting === 'csv' ? 'Preparing...' : 'Export CSV'}</button>
          <button type="button" className="primary" disabled={!data || Boolean(exporting)} onClick={() => void exportReport('pdf')}>{exporting === 'pdf' ? 'Preparing...' : 'Export PDF'}</button>
        </div>
      </div>
    </header>
    {error ? <div className="alert error analytics-alert">{error}</div> : null}
    {loading && !data ? <div className="analytics-loading"><span className="slot-loader" />Loading live clinic analytics…</div> : null}
    {data ? <>
      <div className="analytics-kpis">
        <article><span>Appointments</span><strong>{data.appointments}</strong><small>Selected period</small></article>
        <article><span>Completed</span><strong>{data.completed}</strong><small>{data.completionRate}% completion rate</small></article>
        <article><span>No-show</span><strong>{data.noShow}</strong><small>Missed appointments</small></article>
        <article><span>Revenue</span><strong>{currency(data.revenue)}</strong><small>Collected payments · {currency(data.outstanding)} outstanding</small></article>
      </div>
      <div className="analytics-grid">
        <article className="analytics-card trend-card">
          <header><div><h2>Appointment trend</h2><p>Daily completed appointments</p></div><span>{range.from} — {range.to}</span></header>
          <div className="trend-chart" aria-label="Daily completed appointments chart">
            {chart.length ? <svg viewBox="0 0 100 100" preserveAspectRatio="none" role="img">
              <line x1="0" y1="92" x2="100" y2="92" className="chart-axis" />
              <polyline points={polyline} className="chart-line" />
              {chart.map(point => <circle key={point.date} cx={point.x} cy={point.y} r="1.4"><title>{point.date}: {point.count} completed</title></circle>)}
            </svg> : null}
            <div className="chart-labels"><span>{chart.at(0)?.date || range.from}</span><span>{chart.at(-1)?.date || range.to}</span></div>
          </div>
        </article>
        <article className="analytics-card outcomes-card">
          <header><div><h2>Appointment outcomes</h2><p>Current status breakdown</p></div></header>
          {[
            ['Completed', data.completed, 'completed'], ['Cancelled', data.cancelled, 'cancelled'],
            ['No-show', data.noShow, 'no-show'], ['Upcoming', data.upcoming, 'upcoming'],
          ].map(([label, value, tone]) => <div className="outcome-row" key={String(label)}>
            <div><span>{label}</span><strong>{value}</strong></div>
            <div className="outcome-track"><span className={String(tone)} style={{ width: `${Math.max(Number(value) ? 5 : 0, Number(value) / outcomeMax * 100)}%` }} /></div>
          </div>)}
        </article>
      </div>
      <AnalyticsInsights data={data} />
      <p className="analytics-refreshed">Live data refreshed {new Intl.DateTimeFormat('en-MY', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(data.refreshedAt))}</p>
    </> : null}
  </section></ClinicLayout>
}
