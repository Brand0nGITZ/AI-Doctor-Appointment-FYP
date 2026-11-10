import { hourLabel, listLabel, minutesLabel, peakTimeLabel } from './AnalyticsInsights'
import { GROUPING_LABEL, defaultGrouping, groupTrend, type TrendGrouping } from './analyticsTrend'
import type { AnalyticsDashboard } from './types'

function csvCell(value: string | number) {
  const text = String(value)
  return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text
}

function download(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  URL.revokeObjectURL(url)
}

function filename(data: AnalyticsDashboard, extension: 'csv' | 'pdf') {
  return `carelink-analytics-${data.from}-to-${data.to}.${extension}`
}

type Rgb = [number, number, number]
type Pdf = InstanceType<typeof import('jspdf').jsPDF>

const INK: Rgb = [16, 33, 58]
const MUTED: Rgb = [91, 108, 112]
const BAR: Rgb = [124, 201, 194]
const BAR_PEAK: Rgb = [0, 117, 108]
const TRACK: Rgb = [237, 241, 243]
// Checked with the colour-blindness validator. Each slice also has a labelled legend entry.
const OUTCOME_COLOURS: Record<string, Rgb> = {
  Completed: [0, 156, 143], Cancelled: [217, 96, 63], 'No-show': [224, 161, 27], Upcoming: [59, 130, 196],
}

function pieChart(document: Pdf, x: number, y: number, radius: number, slices: { label: string; value: number }[]) {
  const total = slices.reduce((sum, slice) => sum + slice.value, 0)
  const cx = x + radius
  const cy = y + radius
  if (!total) {
    document.setFillColor(...TRACK); document.circle(cx, cy, radius, 'F')
    document.setTextColor(...MUTED); document.setFontSize(8); document.text('No appointments', cx, cy + 1, { align: 'center' })
  } else {
    let angle = -Math.PI / 2
    document.setDrawColor(255, 255, 255); document.setLineWidth(0.6)
    for (const slice of slices.filter(item => item.value > 0)) {
      const sweep = slice.value / total * Math.PI * 2
      document.setFillColor(...OUTCOME_COLOURS[slice.label])
      if (slice.value === total) document.circle(cx, cy, radius, 'F')
      else {
        const steps = Math.max(2, Math.ceil(sweep / (Math.PI / 60)))
        const points = Array.from({ length: steps + 1 }, (_, step) => {
          const at = angle + sweep * step / steps
          return [cx + radius * Math.cos(at), cy + radius * Math.sin(at)]
        })
        const deltas: number[][] = points.map((point, index) => {
          const from = index === 0 ? [cx, cy] : points[index - 1]
          return [point[0] - from[0], point[1] - from[1]]
        })
        document.lines(deltas, cx, cy, [1, 1], 'FD', true)
      }
      angle += sweep
    }
    document.setLineWidth(0.2)
  }
  // The legend carries every outcome, including zeros, so a missing slice still reads clearly.
  const legendX = x + radius * 2 + 14
  slices.forEach((slice, index) => {
    const rowY = y + radius - (slices.length - 1) * 4 + index * 8
    document.setFillColor(...OUTCOME_COLOURS[slice.label]); document.roundedRect(legendX, rowY - 2.8, 3.5, 3.5, 0.7, 0.7, 'F')
    document.setFontSize(9); document.setTextColor(...MUTED); document.text(slice.label, legendX + 6, rowY)
    document.setTextColor(...INK)
    document.text(`${slice.value}${total ? ` (${Math.round(slice.value / total * 100)}%)` : ''}`, legendX + 62, rowY, { align: 'right' })
  })
}

/** Vertical bars from a shared baseline. Long ranges label only some bars so the text never collides. */
/** A row of coloured squares naming what each bar colour means. */
function chartLegend(document: Pdf, x: number, y: number, items: { label: string; colour: Rgb }[]) {
  document.setFontSize(7.5)
  let at = x
  for (const item of items) {
    document.setFillColor(...item.colour); document.roundedRect(at, y - 2.6, 3, 3, 0.5, 0.5, 'F')
    document.setTextColor(...MUTED); document.text(item.label, at + 4.5, y)
    at += 4.5 + document.getTextWidth(item.label) + 7
  }
}

/** Vertical bars from a shared baseline, with titled axes. Long ranges label only some bars so the text never collides. */
function columnChart(document: Pdf, x: number, y: number, width: number, height: number, items: { label: string; value: number; peak?: boolean }[],
  axes: { x: string; y: string }) {
  // Room on the left for the y-axis title and on the bottom for the x-axis title.
  document.setFontSize(7); document.setTextColor(...MUTED)
  document.text(axes.y, x + 2, y + (height - 12) / 2 + 5, { angle: 90, align: 'center' })
  x += 7; width -= 7
  const max = Math.max(1, ...items.map(item => item.value))
  const slot = width / Math.max(1, items.length)
  const bar = Math.min(slot * 0.72, 11)
  const plot = height - 12
  const base = y + plot + 5
  document.setTextColor(...MUTED); document.text(axes.x, x + width / 2, base + 10, { align: 'center' })
  const showEveryValue = slot >= 6
  const labelEvery = Math.max(1, Math.ceil(13 / slot))
  document.setFontSize(7)
  items.forEach((item, index) => {
    const barX = x + slot * index + (slot - bar) / 2
    const center = barX + bar / 2
    const barHeight = item.value / max * plot
    if (barHeight > 0) {
      document.setFillColor(...(item.peak ? BAR_PEAK : BAR))
      const corner = Math.min(0.9, bar / 2, barHeight)
      document.roundedRect(barX, base - barHeight, bar, barHeight, corner, corner, 'F')
      document.rect(barX, base - barHeight + corner, bar, barHeight - corner, 'F')
    }
    document.setTextColor(...INK)
    if (showEveryValue || item.peak) document.text(item.peak ? `Peak ${item.value}` : String(item.value), center, base - barHeight - 1.5, { align: 'center' })
    if (index % labelEvery === 0) { document.setTextColor(...MUTED); document.text(item.label, center, base + 4.5, { align: 'center' }) }
  })
  document.setDrawColor(223, 231, 235); document.line(x, base, x + width, base)
}

function barList(document: Pdf, x: number, y: number, width: number, items: { label: string; value: number; peak?: boolean }[], labelWidth = 34) {
  const max = Math.max(1, ...items.map(item => item.value))
  const trackX = x + labelWidth
  const trackWidth = width - labelWidth - 12
  items.forEach((item, index) => {
    const rowY = y + index * 8
    document.setFontSize(8); document.setTextColor(...(item.peak ? INK : MUTED))
    document.setFont('helvetica', item.peak ? 'bold' : 'normal')
    document.text(document.splitTextToSize(item.label, labelWidth - 3)[0], x, rowY)
    document.setFont('helvetica', 'normal')
    document.setFillColor(...TRACK); document.roundedRect(trackX, rowY - 3, trackWidth, 3.5, 1, 1, 'F')
    if (item.value > 0) {
      document.setFillColor(...(item.peak ? BAR_PEAK : BAR))
      document.roundedRect(trackX, rowY - 3, Math.max(2, item.value / max * trackWidth), 3.5, 1, 1, 'F')
    }
    document.setTextColor(...INK); document.text(String(item.value), x + width, rowY, { align: 'right' })
  })
}

export function analyticsCsvContent(data: AnalyticsDashboard, clinicName: string) {
  const rows: (string | number)[][] = [
    ['CareLink analytics report'], ['Clinic', clinicName], ['Period', data.from, data.to],
    ['Generated', new Date(data.refreshedAt).toLocaleString('en-MY')], [], ['Summary', 'Value'],
    ['Appointments', data.appointments], ['Completed', data.completed],
    ['Completion rate (%)', data.completionRate], ['No-show', data.noShow],
    ['Cancelled', data.cancelled], ['Upcoming', data.upcoming], ['Revenue collected (MYR)', data.revenue.toFixed(2)],
    ['Outstanding (MYR)', data.outstanding.toFixed(2)],
    [], ['Scheduling insights', 'Value'],
    ['Peak time', peakTimeLabel(data.peakHours)], ['Busiest day', listLabel(data.busiestDays)],
    ['Slots offered', data.slotsOffered], ['Slots booked', data.slotsBooked], ['Slot utilisation (%)', data.slotUtilization],
    ['No-show rate (%)', data.noShowRate], ['Cancellation rate (%)', data.cancellationRate],
    ['Checked in', data.checkedIn], ['Check-ins expected', data.checkInDue],
    ['Online bookings', data.onlineBookings], ['Walk-ins', data.walkIns],
    ['Average wait', minutesLabel(data.averageWaitMinutes)], ['Average consultation', minutesLabel(data.averageConsultationMinutes)],
    [], ['Hour', 'Appointments', 'No-shows', 'Slots offered'],
    ...data.hourlyDemand.map(item => [hourLabel(item.hour), item.appointments, item.noShows, item.slotsOffered]),
    [], ['Day', 'Appointments'], ...data.weekdayDemand.map(item => [item.day, item.appointments]),
    [], ['Doctor', 'Appointments', 'Completed', 'No-shows'],
    ...data.doctorWorkload.map(item => [item.doctorName, item.appointments, item.completed, item.noShows]),
    [], ['Diagnosis', 'Visits'], ...data.topDiagnoses.map(item => [item.diagnosis, item.count]),
    [], ['Date', 'Completed appointments'], ...data.dailyCompleted.map(item => [item.date, item.count]),
  ]
  return `\uFEFF${rows.map(row => row.map(csvCell).join(',')).join('\r\n')}`
}

export function exportAnalyticsCsv(data: AnalyticsDashboard, clinicName: string) {
  download(new Blob([analyticsCsvContent(data, clinicName)], { type: 'text/csv;charset=utf-8' }), filename(data, 'csv'))
}

/** {@code grouping} matches the trend chart on screen; by default it follows the length of the range. */
export async function exportAnalyticsPdf(data: AnalyticsDashboard, clinicName: string,
  grouping: TrendGrouping = defaultGrouping(data.dailyCompleted.length)) {
  const { jsPDF } = await import('jspdf')
  const document = new jsPDF({ unit: 'mm', format: 'a4' })
  const pageWidth = document.internal.pageSize.getWidth()
  const margin = 18
  const contentWidth = pageWidth - margin * 2
  let y = 18

  document.setFillColor(0, 156, 143)
  document.roundedRect(margin, y, contentWidth, 24, 3, 3, 'F')
  document.setTextColor(255, 255, 255)
  document.setFont('helvetica', 'bold')
  document.setFontSize(18)
  document.text('CareLink Analytics Report', margin + 7, y + 10)
  document.setFont('helvetica', 'normal')
  document.setFontSize(9)
  document.text(`${clinicName} | ${data.from} to ${data.to}`, margin + 7, y + 17)
  y += 34

  const cards = [
    ['Appointments', data.appointments.toString()], ['Completed', data.completed.toString()],
    ['Completion rate', `${data.completionRate}%`], ['Revenue', `RM ${data.revenue.toFixed(2)}`],
  ]
  const gap = 4
  const cardWidth = (contentWidth - gap * 3) / 4
  cards.forEach(([label, value], index) => {
    const x = margin + index * (cardWidth + gap)
    document.setFillColor(241, 248, 247)
    document.roundedRect(x, y, cardWidth, 25, 2, 2, 'F')
    document.setTextColor(91, 108, 112); document.setFontSize(8); document.text(label, x + 4, y + 7)
    document.setTextColor(16, 33, 58); document.setFont('helvetica', 'bold'); document.setFontSize(13); document.text(value, x + 4, y + 17)
    document.setFont('helvetica', 'normal')
  })
  y += 36

  document.setTextColor(...INK); document.setFont('helvetica', 'bold'); document.setFontSize(12)
  document.text('Appointment outcomes', margin, y); y += 6
  document.setFont('helvetica', 'normal')
  pieChart(document, margin + 8, y, 19, [
    { label: 'Completed', value: data.completed }, { label: 'Cancelled', value: data.cancelled },
    { label: 'No-show', value: data.noShow }, { label: 'Upcoming', value: data.upcoming },
  ])
  y += 50

  const section = (title: string, reserve = 30) => {
    if (y > 278 - reserve) { document.addPage(); y = 20 }
    document.setTextColor(16, 33, 58); document.setFont('helvetica', 'bold'); document.setFontSize(12)
    document.text(title, margin, y); y += 7
    document.setFont('helvetica', 'normal'); document.setFontSize(9)
  }
  const table = (headers: string[], rows: (string | number)[][]) => {
    // The first column takes the remaining width; the rest are right-aligned.
    const right = (index: number) => pageWidth - margin - 3 - (headers.length - 1 - index) * 26
    const heading = () => {
      document.setFillColor(232, 248, 246); document.rect(margin, y - 5, contentWidth, 8, 'F')
      document.setTextColor(16, 33, 58); document.setFont('helvetica', 'bold'); document.setFontSize(8)
      headers.forEach((header, index) => index === 0 ? document.text(header, margin + 3, y) : document.text(header, right(index), y, { align: 'right' }))
      document.setFont('helvetica', 'normal'); y += 7
    }
    heading()
    for (const row of rows) {
      if (y > 278) { document.addPage(); y = 20; heading() }
      document.setDrawColor(226, 233, 237); document.line(margin, y + 2, pageWidth - margin, y + 2)
      row.forEach((cell, index) => {
        document.setTextColor(index === 0 ? 70 : 16, index === 0 ? 86 : 33, index === 0 ? 92 : 58)
        if (index === 0) document.text(document.splitTextToSize(String(cell), right(1) - margin - 30)[0], margin + 3, y)
        else document.text(String(cell), right(index), y, { align: 'right' })
      })
      y += 7
    }
    y += 6
  }

  section('Scheduling insights', 60)
  table(['Measure', 'Value'], [
    ['Peak time', peakTimeLabel(data.peakHours)], ['Busiest day', listLabel(data.busiestDays)],
    ['Slot utilisation', `${data.slotUtilization}% (${data.slotsBooked} of ${data.slotsOffered})`],
    ['No-show rate', `${data.noShowRate}%`], ['Cancellation rate', `${data.cancellationRate}%`],
    ['Check-ins', `${data.checkedIn} of ${data.checkInDue}`], ['Online / walk-in', `${data.onlineBookings} / ${data.walkIns}`],
    ['Average wait', minutesLabel(data.averageWaitMinutes)], ['Average consultation', minutesLabel(data.averageConsultationMinutes)],
  ])
  if (data.hourlyDemand.length) {
    section('Appointments by hour', 72)
    chartLegend(document, margin, y, [{ label: 'Peak hour', colour: BAR_PEAK }, { label: 'Other hours', colour: BAR }])
    y += 6
    const opening = data.openingHour == null || data.closingHour == null ? ''
      : ` (clinic open ${String(data.openingHour).padStart(2, '0')}:00–${String((data.closingHour + 1) % 24).padStart(2, '0')}:00)`
    columnChart(document, margin, y, contentWidth, 52, data.hourlyDemand.map(item => ({ label: item.hour.toString().padStart(2, '0'), value: item.appointments, peak: data.peakHours.includes(item.hour) })),
      { x: `Hour of the day${opening}`, y: 'Appointments' })
    y += 60
    if (data.outsideHoursAppointments) {
      document.setFontSize(8); document.setTextColor(...MUTED)
      document.text(`${data.outsideHoursAppointments} appointment(s) started outside opening hours and are not shown in this chart.`, margin, y)
      y += 12
    }
  }
  section('Appointments by day', 62)
  barList(document, margin, y, contentWidth, data.weekdayDemand.map(item => ({ label: item.day, value: item.appointments, peak: data.busiestDays.includes(item.day) })))
  y += 62
  if (data.doctorWorkload.length) { section('Doctor workload'); table(['Doctor', 'Appointments', 'Completed', 'No-shows'], data.doctorWorkload.map(item => [item.doctorName, item.appointments, item.completed, item.noShows])) }
  if (data.topDiagnoses.length) {
    section('Most common diagnoses', data.topDiagnoses.length * 8 + 6)
    barList(document, margin, y, contentWidth, data.topDiagnoses.map(item => ({ label: item.diagnosis, value: item.count })), 66)
    y += data.topDiagnoses.length * 8 + 8
  }
  const trend = groupTrend(data.dailyCompleted, grouping)
  section(`Completed appointments by ${grouping}`, 66)
  chartLegend(document, margin, y, [{ label: 'Completed appointments', colour: BAR }])
  y += 6
  columnChart(document, margin, y, contentWidth, 52, trend.map(item => ({ label: item.label, value: item.count })),
    { x: GROUPING_LABEL[grouping], y: 'Completed' })

  const pages = document.getNumberOfPages()
  for (let page = 1; page <= pages; page += 1) {
    document.setPage(page); document.setTextColor(130, 145, 150); document.setFontSize(7)
    document.text(`Generated ${new Date(data.refreshedAt).toLocaleString('en-MY')} | Page ${page} of ${pages}`, pageWidth / 2, 291, { align: 'center' })
  }
  document.save(filename(data, 'pdf'))
}
