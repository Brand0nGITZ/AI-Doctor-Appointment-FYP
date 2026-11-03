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

export function analyticsCsvContent(data: AnalyticsDashboard, clinicName: string) {
  const rows: (string | number)[][] = [
    ['CareLink analytics report'], ['Clinic', clinicName], ['Period', data.from, data.to],
    ['Generated', new Date(data.refreshedAt).toLocaleString('en-MY')], [], ['Summary', 'Value'],
    ['Appointments', data.appointments], ['Completed', data.completed],
    ['Completion rate (%)', data.completionRate], ['No-show', data.noShow],
    ['Cancelled', data.cancelled], ['Upcoming', data.upcoming], ['Revenue collected (MYR)', data.revenue.toFixed(2)],
    ['Outstanding (MYR)', data.outstanding.toFixed(2)],
    [], ['Date', 'Completed appointments'], ...data.dailyCompleted.map(item => [item.date, item.count]),
  ]
  return `\uFEFF${rows.map(row => row.map(csvCell).join(',')).join('\r\n')}`
}

export function exportAnalyticsCsv(data: AnalyticsDashboard, clinicName: string) {
  download(new Blob([analyticsCsvContent(data, clinicName)], { type: 'text/csv;charset=utf-8' }), filename(data, 'csv'))
}

export async function exportAnalyticsPdf(data: AnalyticsDashboard, clinicName: string) {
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

  document.setTextColor(16, 33, 58); document.setFont('helvetica', 'bold'); document.setFontSize(12)
  document.text('Appointment outcomes', margin, y); y += 7
  document.setFont('helvetica', 'normal'); document.setFontSize(9)
  ;[['Completed', data.completed], ['Cancelled', data.cancelled], ['No-show', data.noShow], ['Upcoming', data.upcoming]].forEach(([label, value], index) => {
    const rowY = y + index * 7
    document.setTextColor(91, 108, 112); document.text(String(label), margin, rowY)
    document.setTextColor(16, 33, 58); document.text(String(value), pageWidth - margin, rowY, { align: 'right' })
  })
  y += 35

  document.setFont('helvetica', 'bold'); document.setFontSize(12); document.text('Daily completed appointments', margin, y); y += 8
  document.setFillColor(232, 248, 246); document.rect(margin, y - 5, contentWidth, 8, 'F'); document.setFontSize(8)
  document.text('Date', margin + 3, y); document.text('Completed', pageWidth - margin - 3, y, { align: 'right' }); y += 7
  document.setFont('helvetica', 'normal')
  for (const item of data.dailyCompleted) {
    if (y > 278) { document.addPage(); y = 20 }
    document.setDrawColor(226, 233, 237); document.line(margin, y + 2, pageWidth - margin, y + 2)
    document.setTextColor(70, 86, 92); document.text(item.date, margin + 3, y)
    document.setTextColor(16, 33, 58); document.text(String(item.count), pageWidth - margin - 3, y, { align: 'right' }); y += 7
  }

  const pages = document.getNumberOfPages()
  for (let page = 1; page <= pages; page += 1) {
    document.setPage(page); document.setTextColor(130, 145, 150); document.setFontSize(7)
    document.text(`Generated ${new Date(data.refreshedAt).toLocaleString('en-MY')} | Page ${page} of ${pages}`, pageWidth / 2, 291, { align: 'center' })
  }
  document.save(filename(data, 'pdf'))
}
