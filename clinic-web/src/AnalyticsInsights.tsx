import { BarRows, ColumnChart } from './AnalyticsCharts'
import type { AnalyticsDashboard } from './types'

const pad = (hour: number) => `${String(hour).padStart(2, '0')}:00`

export function hourLabel(hour: number) {
  return `${pad(hour)}–${pad((hour + 1) % 24)}`
}

export function listLabel(items: string[]) {
  return items.length ? items.join(', ') : 'Not enough data'
}

export function peakTimeLabel(hours: number[]) {
  return listLabel(hours.map(hourLabel))
}

export function minutesLabel(minutes: number | null) {
  return minutes === null ? 'Not enough data' : `${minutes} min`
}

function suggestion(data: AnalyticsDashboard) {
  if (!data.peakHours.length) return 'Suggestions appear once this period has appointments.'
  const parts = [`Most patients are booked for ${peakTimeLabel(data.peakHours)}, so this is the first place to add slots or doctors.`]
  if (data.slotsOffered && data.slotUtilization < 50) parts.push('Under half of the slots offered were booked, so quieter hours may have more slots than needed.')
  if (data.noShowRate >= 15) parts.push('No-shows are high enough to consider earlier reminders.')
  return parts.join(' ')
}

export function openingHoursLabel(data: AnalyticsDashboard) {
  return data.openingHour == null || data.closingHour == null ? '' : `${pad(data.openingHour)}–${pad((data.closingHour + 1) % 24)}`
}

function HourlyChart({ data }: { data: AnalyticsDashboard }) {
  const hasLunch = data.hourlyDemand.some(item => item.lunchBreak)
  const opening = openingHoursLabel(data)
  return <ColumnChart
    ariaLabel={`Appointments by hour of the day. Peak time ${peakTimeLabel(data.peakHours)}.`}
    yTitle="Number of appointments"
    xTitle={`Hour of the day${opening ? ` (clinic open ${opening})` : ''}`}
    legend={[{ label: 'Peak hour', tone: 'peak' }, { label: 'Other hours', tone: 'normal' }, ...(hasLunch ? [{ label: 'Lunch break', tone: 'lunch' as const }] : [])]}
    valueLabel={bar => bar.tone === 'peak' ? `Peak · ${bar.value}` : null}
    bars={data.hourlyDemand.map(item => ({
      key: String(item.hour), label: pad(item.hour).slice(0, 2), value: item.appointments,
      tone: data.peakHours.includes(item.hour) ? 'peak' : item.lunchBreak ? 'lunch' : 'normal',
      tip: <><b>{hourLabel(item.hour)}{item.lunchBreak ? ' · lunch' : ''}</b>{item.appointments} appointment{item.appointments === 1 ? '' : 's'}<br />{item.slotsOffered} slot{item.slotsOffered === 1 ? '' : 's'} offered<br />{item.noShows} no-show{item.noShows === 1 ? '' : 's'}</>,
    }))} />
}

export function AnalyticsInsights({ data }: { data: AnalyticsDashboard }) {
  const diagnosisMax = Math.max(1, ...data.topDiagnoses.map(item => item.count))
  return <section className="insights" aria-label="Scheduling insights">
    <div className="insights-heading"><h2>Scheduling insights</h2><p>{suggestion(data)}</p></div>
    <div className="insight-tiles">
      <article><span>Peak time</span><strong>{peakTimeLabel(data.peakHours)}</strong><small>Hour with the most appointments</small></article>
      <article><span>Busiest day</span><strong>{listLabel(data.busiestDays)}</strong><small>Day of the week with the most appointments</small></article>
      <article><span>Slot utilisation</span><strong>{data.slotUtilization}%</strong><small>{data.slotsBooked} of {data.slotsOffered} slots booked</small></article>
      <article><span>No-show rate</span><strong>{data.noShowRate}%</strong><small>Of finished visits · {data.cancellationRate}% of bookings cancelled</small></article>
      <article><span>Average wait</span><strong>{minutesLabel(data.averageWaitMinutes)}</strong><small>From arrival to seeing the doctor</small></article>
      <article><span>Average consultation</span><strong>{minutesLabel(data.averageConsultationMinutes)}</strong><small>Use this to judge slot length</small></article>
      <article><span>QR check-ins</span><strong>{data.checkedIn} of {data.checkInDue}</strong><small>Online patients expected to check in</small></article>
      <article><span>Online / walk-in</span><strong>{data.onlineBookings} / {data.walkIns}</strong><small>How appointments were booked</small></article>
    </div>
    <div className="insights-grid">
      <article className="insight-card">
        <h3>Peak hours</h3><p>Appointments by start time within the clinic's opening hours, excluding cancelled and rejected ones. Hover over a bar for details.</p>
        {data.hourlyDemand.length ? <>
          <HourlyChart data={data} />
          {data.outsideHoursAppointments ? <p className="chart-note">{data.outsideHoursAppointments} appointment{data.outsideHoursAppointments === 1 ? '' : 's'} started outside opening hours (for example walk-ins before opening or bookings made under earlier hours), so {data.outsideHoursAppointments === 1 ? 'it is' : 'they are'} not shown and do not count towards the peak.</p> : null}
          <details className="insight-table-toggle"><summary>View as table</summary><div className="insight-table-scroll"><table className="insight-table">
            <thead><tr><th scope="col">Hour</th><th scope="col">Appointments</th><th scope="col">Slots offered</th><th scope="col">No-shows</th></tr></thead>
            <tbody>{data.hourlyDemand.map(item => <tr key={item.hour}><td>{hourLabel(item.hour)}</td><td>{item.appointments}</td><td>{item.slotsOffered}</td><td>{item.noShows}</td></tr>)}</tbody>
          </table></div></details>
        </> : <div className="insight-empty">No appointments or slots in this period.</div>}
      </article>
      <article className="insight-card">
        <h3>Busiest days</h3><p>Appointments by day of the week.</p>
        <BarRows valueTitle="Number of appointments" legend={[{ label: 'Busiest day', tone: 'peak' }, { label: 'Other days', tone: 'normal' }]}
          rows={data.weekdayDemand.map(item => ({ key: item.day, label: item.day, value: item.appointments, highlight: data.busiestDays.includes(item.day) }))} />
      </article>
    </div>
    <div className="insights-grid even">
      <article className="insight-card">
        <h3>Doctor workload</h3><p>Use this to balance appointments across doctors.</p>
        {data.doctorWorkload.length ? <div className="insight-table-scroll"><table className="insight-table">
          <thead><tr><th scope="col">Doctor</th><th scope="col">Appointments</th><th scope="col">Completed</th><th scope="col">No-shows</th></tr></thead>
          <tbody>{data.doctorWorkload.map(item => <tr key={item.doctorName}><td>{item.doctorName}</td><td>{item.appointments}</td><td>{item.completed}</td><td>{item.noShows}</td></tr>)}</tbody>
        </table></div> : <div className="insight-empty">No appointments in this period.</div>}
      </article>
      <article className="insight-card">
        <h3>Most common diagnoses</h3><p>Totals only, with no patient details. Use this to plan medicine stock and services.</p>
        {data.topDiagnoses.length ? <ol className="diagnosis-list">{data.topDiagnoses.map(item => <li key={item.diagnosis}>
          <div><span>{item.diagnosis}</span><b>{item.count}</b></div><div className="outcome-track"><span style={{ width: `${item.count / diagnosisMax * 100}%` }} /></div>
        </li>)}</ol> : <div className="insight-empty">No completed consultations in this period.</div>}
      </article>
    </div>
  </section>
}
