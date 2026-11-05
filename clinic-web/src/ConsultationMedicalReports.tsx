import { useState } from 'react'
import { compareReports, extractedValues, shareTests } from './medicalReportComparison'
import type { DoctorMedicalReport, ExtractedMedicalValue } from './types'

const dateFormat = new Intl.DateTimeFormat('en-GB', { day: '2-digit', month: 'short', year: 'numeric' })

function displayDate(date: string) {
  const parsed = new Date(`${date}T00:00:00`)
  return Number.isNaN(parsed.getTime()) ? date : dateFormat.format(parsed)
}

function displayResult(value: ExtractedMedicalValue) {
  return value.unit ? `${value.value} ${value.unit}` : value.value
}

function FlagBadge({ flag }: { flag?: string }) {
  if (!flag) return null
  return <em className={`value-flag ${flag.toLowerCase()}`}>{flag.charAt(0) + flag.slice(1).toLowerCase()}</em>
}

function ValueNotes({ value }: { value: ExtractedMedicalValue }) {
  if (value.manuallyEdited) return <small className="report-value-note edited">Edited by patient</small>
  if (value.confidence !== undefined && value.confidence < 80) return <small className="report-value-note">Low OCR confidence</small>
  return null
}

function ReportDetail({ report, opening, onOpen }: { report: DoctorMedicalReport; opening: boolean; onOpen: () => void }) {
  const values = extractedValues(report)
  return <div className="report-detail">
    <div className="report-detail-heading">
      <div><h3>{report.title}</h3><span>{displayDate(report.reportDate)} · {report.provider}</span></div>
      <button type="button" className="secondary compact-button" disabled={opening} onClick={onOpen}>{opening ? 'Opening…' : 'Open original'}</button>
    </div>
    {report.status === 'PROCESSING' ? <p className="report-status">OCR processing is still in progress.</p> : null}
    {report.status === 'FAILED' ? <p className="report-status failed">{report.errorMessage || 'OCR processing failed. The original file is still available.'}</p> : null}
    {report.status === 'READY' && values.length === 0 ? <p className="report-status">No test results were extracted. Open the original to read this report.</p> : null}
    {values.length ? <>
      <div className="report-value-list">{values.map((value, index) => <div className="report-value-row" key={`${value.name}-${index}`}>
        <div><strong>{value.name}</strong><ValueNotes value={value} /></div>
        <div><span>{displayResult(value)}</span>{value.referenceRange ? <small>Ref. {value.referenceRange}</small> : null}</div>
        <FlagBadge flag={value.flag} />
      </div>)}</div>
      <p className="report-ocr-note">Values were read by OCR and may contain mistakes. Check the original before relying on them.</p>
    </> : null}
  </div>
}

function ReportComparisonView({ first, second }: { first: DoctorMedicalReport; second: DoctorMedicalReport }) {
  const comparison = compareReports(first, second)
  return <div className="report-comparison">
    <div className="report-comparison-scroll"><table>
      <thead><tr>
        <th scope="col">Test</th>
        <th scope="col">Earlier<small>{displayDate(comparison.earlier.reportDate)}</small></th>
        <th scope="col">Latest<small>{displayDate(comparison.latest.reportDate)}</small></th>
        <th scope="col">Change</th>
      </tr></thead>
      <tbody>{comparison.rows.map(row => <tr key={row.name}>
        <th scope="row">{row.name}{row.latest.referenceRange ? <small>Ref. {row.latest.referenceRange}</small> : null}</th>
        <td><span>{displayResult(row.earlier)}</span><FlagBadge flag={row.earlier.flag} /></td>
        <td><span>{displayResult(row.latest)}</span><FlagBadge flag={row.latest.flag} /></td>
        <td className="report-change">{row.change}</td>
      </tr>)}</tbody>
    </table></div>
    <p className="report-ocr-note">
      {comparison.rows.length} matching test{comparison.rows.length === 1 ? '' : 's'}
      {comparison.unmatchedCount ? `; ${comparison.unmatchedCount} found in only one report ${comparison.unmatchedCount === 1 ? 'is' : 'are'} not shown` : ''}.
      {' '}Values were read by OCR and may contain mistakes.
    </p>
  </div>
}

function CompareTab({ reports }: { reports: DoctorMedicalReport[] }) {
  const [selectedIds, setSelectedIds] = useState<string[]>([])
  const selected = selectedIds.flatMap(id => reports.filter(report => report.id === id))
  const comparable = reports.filter(report => extractedValues(report).length > 0)

  function unavailableReason(report: DoctorMedicalReport) {
    if (selectedIds.includes(report.id)) return ''
    if (extractedValues(report).length === 0) return 'No extracted results'
    if (selected.length === 2) return 'Two reports selected'
    if (selected.length === 1 && !shareTests(selected[0], report)) return 'No matching tests'
    return ''
  }

  function toggle(id: string) {
    setSelectedIds(current => current.includes(id) ? current.filter(item => item !== id) : [...current, id])
  }

  if (comparable.length < 2) return <p className="report-compare-unavailable">Comparison needs at least two reports with extracted results.</p>
  return <div className="report-compare">
    <div className="report-compare-heading">
      <span>Select two reports that share at least one test ({selected.length} of 2 selected)</span>
      {selected.length ? <button type="button" className="report-link-button" onClick={() => setSelectedIds([])}>Clear</button> : null}
    </div>
    <div className="report-compare-picker">{reports.map(report => {
      const reason = unavailableReason(report)
      return <button type="button" className="report-list-item" key={report.id} aria-pressed={selectedIds.includes(report.id)} disabled={Boolean(reason)} onClick={() => toggle(report.id)}>
        <small>{displayDate(report.reportDate)}</small><strong>{report.title}</strong><span>{reason || report.provider}</span>
      </button>
    })}</div>
    {selected.length === 2 ? <ReportComparisonView first={selected[0]} second={selected[1]} /> : null}
  </div>
}

export function ConsultationMedicalReports({ reports, reportError, openingReport, onOpen }: {
  reports: DoctorMedicalReport[]
  reportError: string
  openingReport: string
  onOpen: (report: DoctorMedicalReport) => void
}) {
  const [tab, setTab] = useState<'history' | 'compare'>('history')
  const [activeId, setActiveId] = useState('')
  const active = reports.find(report => report.id === activeId) || reports[0]

  return <section className="consultation-card consultation-reports-card">
    <div className="card-heading"><div><span className="eyebrow">Patient uploads</span><h2>Medical reports</h2></div><strong className="report-count">{reports.length} report{reports.length === 1 ? '' : 's'}</strong></div>
    <p className="report-access-note">Available only to you while this consultation is active. Clinic administrators cannot view these files.</p>
    {reportError ? <div className="alert error">{reportError}</div> : null}
    {!reportError && reports.length === 0 ? <div className="report-empty"><strong>No uploaded medical reports</strong><span>This patient has not shared a report through the mobile app.</span></div> : null}
    {reports.length ? <>
      <div className="report-tabs" role="group" aria-label="Medical report view">
        <button type="button" aria-pressed={tab === 'history'} onClick={() => setTab('history')}>History</button>
        <button type="button" aria-pressed={tab === 'compare'} onClick={() => setTab('compare')}>Compare reports</button>
      </div>
      {tab === 'history' ? <div className="report-history">
        <div className="report-history-list"><span>Newest first</span>{reports.map(report => <button type="button" className="report-list-item" key={report.id} aria-pressed={report.id === active.id} onClick={() => setActiveId(report.id)}>
          <small>{displayDate(report.reportDate)}</small><strong>{report.title}</strong><span>{report.provider}</span>
        </button>)}</div>
        <ReportDetail report={active} opening={openingReport === active.id} onOpen={() => onOpen(active)} />
      </div> : <CompareTab reports={reports} />}
    </> : null}
  </section>
}
