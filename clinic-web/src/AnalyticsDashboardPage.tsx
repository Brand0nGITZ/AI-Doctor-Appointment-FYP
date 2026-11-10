import { useCallback, useEffect, useMemo, useState } from 'react'
import axios from 'axios'
import { api } from './api'
import { AnalyticsInsights } from './AnalyticsInsights'
import { ColumnChart } from './AnalyticsCharts'
import { GROUPING_LABEL, defaultGrouping, groupTrend, type TrendGrouping } from './analyticsTrend'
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
  const [grouping, setGrouping] = useState<TrendGrouping | null>(null)

  async function exportReport(format: 'pdf' | 'csv') {
    if (!data) return
    setExporting(format); setError('')
    try {
      if (format === 'csv') exportAnalyticsCsv(data, profile?.name || 'Clinic')
      else await exportAnalyticsPdf(data, profile?.name || 'Clinic', trendGrouping)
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

  // Grouping follows the length of the range until staff pick one themselves.
  const trendGrouping = grouping || defaultGrouping(data?.dailyCompleted.length || 0)
  const trend = useMemo(() => groupTrend(data?.dailyCompleted || [], trendGrouping), [data, trendGrouping])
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
          <header><div><h2>Appointment trend</h2><p>Completed appointments per {trendGrouping}</p></div>
            <div className="trend-grouping" role="group" aria-label="Group the trend by">{(['day', 'week', 'month'] as TrendGrouping[]).map(option => <button key={option} type="button" aria-pressed={trendGrouping === option} className={trendGrouping === option ? 'active' : ''} onClick={() => setGrouping(option)}>{option[0].toUpperCase() + option.slice(1)}</button>)}</div></header>
          {trend.length ? <ColumnChart
            ariaLabel={`Completed appointments per ${trendGrouping}, ${range.from} to ${range.to}`}
            yTitle="Completed appointments"
            xTitle={`${GROUPING_LABEL[trendGrouping]}, ${range.from} to ${range.to}`}
            legend={[{ label: 'Completed appointments', tone: 'normal' }]}
            bars={trend.map(bucket => ({ key: bucket.from, label: bucket.label, value: bucket.count,
              tip: <><b>{bucket.label}</b>{bucket.count} completed</> }))} /> : <div className="insight-empty">No completed appointments in this period.</div>}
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
