import type { ReactNode } from 'react'
import { axisTicks } from './analyticsTrend'

export type BarTone = 'normal' | 'peak' | 'lunch'
export interface ChartBar { key: string; label: string; value: number; tone?: BarTone; tip: ReactNode }

const LEGEND_SWATCH: Record<BarTone, string> = { normal: 'normal', peak: 'peak', lunch: 'lunch' }

/**
 * A column chart with a titled y axis (with gridlines), a titled x axis and a legend.
 * Each bar shows its details on hover or keyboard focus.
 */
export function ColumnChart({ bars, xTitle, yTitle, legend, ariaLabel, valueLabel }: {
  bars: ChartBar[]; xTitle: string; yTitle: string; legend: { label: string; tone: BarTone }[]; ariaLabel: string
  /** Text above the peak bar, e.g. "Peak · 7". */
  valueLabel?: (bar: ChartBar) => string | null
}) {
  const ticks = axisTicks(Math.max(0, ...bars.map(bar => bar.value)))
  const top = ticks[ticks.length - 1]
  const labelEvery = Math.max(1, Math.ceil(bars.length / 14))
  return <figure className="col-chart" aria-label={ariaLabel}>
    <ul className="col-chart-legend">{legend.map(item => <li key={item.label}><span className={`col-swatch ${LEGEND_SWATCH[item.tone]}`} aria-hidden="true" />{item.label}</li>)}</ul>
    <div className="col-chart-body">
      <span className="col-y-title">{yTitle}</span>
      <div className="col-y-ticks" aria-hidden="true">{[...ticks].reverse().map(tick => <span key={tick}>{tick}</span>)}</div>
      <div className="col-plot">
        <div className="col-grid" aria-hidden="true">{ticks.map(tick => <span key={tick} style={{ bottom: `${tick / top * 100}%` }} />)}</div>
        <div className="col-bars">{bars.map((bar, index) => {
          const above = valueLabel?.(bar)
          const share = top ? bar.value / top : 0
          // A tall bar leaves no room above it inside the plot, so its tip covers the top of the bar instead.
          const tipPlace = share > 0.6 ? { top: 4 } : { bottom: `calc(${share * 100}% + 8px)` }
          return <div className={`col-bar-wrap ${bar.tone || 'normal'}`} key={bar.key} tabIndex={0}>
            <div className="col-bar-track">
              {above ? <span className="col-bar-value">{above}</span> : null}
              <div className="col-bar" style={{ height: `${share * 100}%` }} />
              <div className="col-tip" role="presentation" style={tipPlace}>{bar.tip}</div>
            </div>
            <span className="col-x-label">{index % labelEvery === 0 ? bar.label : ''}</span>
          </div>
        })}</div>
      </div>
    </div>
    <figcaption className="col-x-title">{xTitle}</figcaption>
  </figure>
}

/** Horizontal bars with a titled value axis and a legend, for categories such as days of the week. */
export function BarRows({ rows, valueTitle, legend }: {
  rows: { key: string; label: string; value: number; highlight?: boolean }[]; valueTitle: string; legend: { label: string; tone: BarTone }[]
}) {
  const ticks = axisTicks(Math.max(0, ...rows.map(row => row.value)))
  const top = ticks[ticks.length - 1]
  return <figure className="bar-rows" aria-label={valueTitle}>
    <ul className="col-chart-legend">{legend.map(item => <li key={item.label}><span className={`col-swatch ${item.tone}`} aria-hidden="true" />{item.label}</li>)}</ul>
    {rows.map(row => <div className={`bar-row ${row.highlight ? 'peak' : ''}`} key={row.key}>
      <span>{row.label}</span>
      <div className="bar-row-track"><span style={{ width: `${row.value / top * 100}%` }} /></div>
      <b>{row.value}</b>
    </div>)}
    <div className="bar-row bar-row-axis" aria-hidden="true"><span /><div className="bar-row-ticks">{ticks.map(tick => <span key={tick} style={{ left: `${tick / top * 100}%` }}>{tick}</span>)}</div><b /></div>
    <figcaption className="col-x-title">{valueTitle}</figcaption>
  </figure>
}
