import { fireEvent, render, screen, within } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ConsultationMedicalReports } from './ConsultationMedicalReports'
import { changeBetween, compareReports } from './medicalReportComparison'
import type { DoctorMedicalReport, ExtractedMedicalValue } from './types'

function report(id: string, reportDate: string, values: ExtractedMedicalValue[], extra: Partial<DoctorMedicalReport> = {}): DoctorMedicalReport {
  return {
    id, title: `Report ${id}`, provider: 'Test Clinic', reportDate, category: 'Lab results', originalFilename: `${id}.jpg`,
    contentType: 'image/jpeg', fileSize: 1024, status: 'READY', createdAt: `${reportDate}T00:00:00Z`,
    extractedText: 'RAW OCR TEXT', extractedData: JSON.stringify({ values }), ...extra,
  }
}

const potassium = (value: string, flag = 'NORMAL'): ExtractedMedicalValue => ({ name: 'Potassium (K)', value, unit: 'mmol/L', referenceRange: '3.5-5.1', flag })
const older = report('older', '2023-10-03', [potassium('4.2'), { name: 'Urea', value: '4.2', unit: 'mmol/L' }])
const newer = report('newer', '2024-10-03', [potassium('5.4', 'HIGH'), { name: 'HIV', value: 'Non-Reactive' }])
const unrelated = report('unrelated', '2024-01-01', [{ name: 'HbA1c', value: '5.6', unit: '%' }])

function renderPanel(reports: DoctorMedicalReport[], onOpen = vi.fn()) {
  render(<ConsultationMedicalReports reports={reports} reportError="" openingReport="" onOpen={onOpen} />)
}

function pick(name: string) {
  fireEvent.click(screen.getByRole('button', { name: new RegExp(name) }))
}

describe('report comparison', () => {
  it('orders reports by date whichever is selected first and subtracts results', () => {
    const result = compareReports(newer, older)
    expect(result.earlier.id).toBe('older')
    expect(result.latest.id).toBe('newer')
    expect(result.rows).toHaveLength(1)
    expect(result.rows[0].change).toBe('+1.2')
    expect(result.unmatchedCount).toBe(2)
  })

  it('only subtracts plain numbers in the same unit', () => {
    expect(changeBetween({ name: 'A', value: '5.40', unit: 'g' }, { name: 'A', value: '5.1', unit: 'g' })).toBe('-0.30')
    expect(changeBetween({ name: 'A', value: '5', unit: 'g' }, { name: 'A', value: '5.0', unit: 'g' })).toBe('0')
    expect(changeBetween({ name: 'A', value: '5', unit: 'g' }, { name: 'A', value: '6', unit: 'mg' })).toBe('—')
    expect(changeBetween({ name: 'A', value: 'Reactive' }, { name: 'A', value: 'Non-Reactive' })).toBe('—')
  })
})

describe('ConsultationMedicalReports', () => {
  it('shows the newest report first without any raw OCR text', () => {
    renderPanel([newer, older])
    expect(screen.getByRole('heading', { name: 'Report newer' })).toBeTruthy()
    expect(screen.getByText('5.4 mmol/L')).toBeTruthy()
    expect(screen.queryByText(/extracted OCR text/i)).toBeNull()
    expect(screen.queryByText('RAW OCR TEXT')).toBeNull()

    pick('Report older')
    expect(screen.getByRole('heading', { name: 'Report older' })).toBeTruthy()
    expect(screen.getByText('Urea')).toBeTruthy()
  })

  it('points out results the doctor should check against the original', () => {
    renderPanel([report('a', '2024-01-01', [
      { name: 'Edited', value: '1', confidence: 60, manuallyEdited: true },
      { name: 'Unsure', value: '2', confidence: 60 },
      { name: 'Clear', value: '3', confidence: 99 },
    ])])
    expect(screen.getAllByText('Edited by patient')).toHaveLength(1)
    expect(screen.getAllByText('Low OCR confidence')).toHaveLength(1)
  })

  it('compares two reports that share a test and blocks incompatible ones', () => {
    renderPanel([newer, unrelated, older])
    pick('Compare reports')
    expect(screen.queryByRole('table')).toBeNull()

    pick('Report newer')
    expect(screen.getByRole<HTMLButtonElement>('button', { name: /Report unrelated/ }).disabled).toBe(true)
    pick('Report older')

    const table = screen.getByRole('table')
    expect(within(table).getByText('Potassium (K)')).toBeTruthy()
    expect(within(table).getByText('4.2 mmol/L')).toBeTruthy()
    expect(within(table).getByText('5.4 mmol/L')).toBeTruthy()
    expect(within(table).getByText('+1.2')).toBeTruthy()
    expect(within(table).queryByText('Urea')).toBeNull()
    expect(screen.getByText(/2 found in only one report are not shown/)).toBeTruthy()
  })

  it('explains when there are too few reports to compare', () => {
    renderPanel([older, report('failed', '2024-01-01', [], { status: 'FAILED', extractedData: undefined })])
    pick('Compare reports')
    expect(screen.getByText(/at least two reports/)).toBeTruthy()
  })

  it('opens the original of the report being viewed and never submits the consultation form', () => {
    const onOpen = vi.fn()
    const submit = vi.fn((event: Event) => event.preventDefault())
    const { container } = render(<form><ConsultationMedicalReports reports={[newer, older]} reportError="" openingReport="" onOpen={onOpen} /></form>)
    container.querySelector('form')!.addEventListener('submit', submit)

    pick('Report older')
    fireEvent.click(screen.getByRole('button', { name: 'Open original' }))
    pick('Compare reports')

    expect(onOpen).toHaveBeenCalledWith(older)
    expect(submit).not.toHaveBeenCalled()
  })
})
