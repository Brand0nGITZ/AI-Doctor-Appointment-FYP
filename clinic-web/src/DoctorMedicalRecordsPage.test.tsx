import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { vi } from 'vitest'
import { DoctorMedicalRecordsPage } from './DoctorMedicalRecordsPage'
import { DoctorReportAlerts } from './reportRequests'
import type { Treatment } from './types'

const apiMocks = vi.hoisted(() => ({ get: vi.fn(), put: vi.fn() }))

vi.mock('./api', () => ({ api: apiMocks }))
vi.mock('./DoctorLayout', () => ({ DoctorLayout: ({ children }: { children: ReactNode }) => children }))

const visit: Treatment = {
  id: 'treatment-1', appointmentId: 'appointment-1', patientReference: 'P-001', patientName: 'Aisha Lim',
  doctorName: 'Dr Lee', visitDate: '2026-11-02', diagnosis: 'Viral fever', clinicalNotes: 'Fever for 3 days',
  consultationFee: 50, medicationSubtotal: 9, totalAmount: 59, status: 'COMPLETED', prescriptions: [], medicalReport: null,
}

describe('DoctorMedicalRecordsPage medical report', () => {
  beforeEach(() => { apiMocks.get.mockReset(); apiMocks.put.mockReset() })

  it('starts the report from the visit and switches the button to edit once saved', async () => {
    apiMocks.get.mockResolvedValue({ data: [visit] })
    const report = { symptoms: 'Fever for 3 days', diagnosis: 'Viral fever', treatmentReasons: 'Paracetamol for fever', updatedAt: '2026-11-14T03:00:00Z' }
    apiMocks.put.mockResolvedValue({ data: { ...visit, medicalReport: report } })
    render(<MemoryRouter><DoctorMedicalRecordsPage /></MemoryRouter>)

    fireEvent.click(await screen.findByRole('button', { name: 'Write medical report' }))
    expect((screen.getByLabelText('Symptoms') as HTMLTextAreaElement).value).toBe('Fever for 3 days')
    expect((screen.getByLabelText('Diagnosis') as HTMLInputElement).value).toBe('Viral fever')
    fireEvent.change(screen.getByLabelText('Reasons for treatment'), { target: { value: 'Paracetamol for fever' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save report' }))

    await waitFor(() => expect(apiMocks.put).toHaveBeenCalledWith('/api/treatments/treatment-1/medical-report',
      { symptoms: 'Fever for 3 days', diagnosis: 'Viral fever', treatmentReasons: 'Paracetamol for fever' }))
    expect(await screen.findByRole('button', { name: 'Edit medical report' })).toBeTruthy()
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('shows the server message when the report is not saved', async () => {
    apiMocks.get.mockResolvedValue({ data: [visit] })
    apiMocks.put.mockRejectedValue(Object.assign(new Error('fail'), {
      isAxiosError: true, response: { data: { message: 'Treatment record was not found.' } },
    }))
    render(<MemoryRouter><DoctorMedicalRecordsPage /></MemoryRouter>)

    fireEvent.click(await screen.findByRole('button', { name: 'Write medical report' }))
    fireEvent.change(screen.getByLabelText('Reasons for treatment'), { target: { value: 'Rest' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save report' }))

    expect(await screen.findByText('Treatment record was not found.')).toBeTruthy()
    expect(screen.getByRole('dialog')).toBeTruthy()
  })

  it('puts a requested visit first with its due date and opens it from the home page link', async () => {
    const requested: Treatment = { ...visit, id: 'treatment-2', patientName: 'Ben Tan',
      medicalReportRequestedAt: '2026-11-19T02:00:00Z', medicalReportDueAt: '2099-12-03T02:00:00Z' }
    apiMocks.get.mockResolvedValue({ data: [visit, requested] })
    render(<MemoryRouter initialEntries={['/doctor/medical-records?report=treatment-2']}><DoctorMedicalRecordsPage /></MemoryRouter>)

    expect(await screen.findByRole('dialog')).toBeTruthy()
    const rows = screen.getAllByRole('article')
    expect(rows[0].textContent).toContain('Ben Tan')
    expect(rows[0].textContent).toContain('Report requested · Due by')
    expect(screen.getByRole('button', { name: 'Write report' }).className).toBe('primary')
  })

  it('the report alert names the visit, and Show visit marks that one of two same-day visits', async () => {
    const sick: Treatment = { ...visit, id: 'treatment-3', diagnosis: 'Sick', totalAmount: 50.5,
      medicalReportRequestedAt: '2026-11-19T02:00:00Z', medicalReportDueAt: new Date(Date.now() + 86_400_000).toISOString() }
    const other: Treatment = { ...visit, id: 'treatment-4', diagnosis: 'Sprain', totalAmount: 68 }
    apiMocks.get.mockImplementation((url: string) =>
      Promise.resolve({ data: url.endsWith('/report-requests') ? [sick] : [sick, other] }))
    render(<MemoryRouter initialEntries={['/doctor/dashboard']}>
      <DoctorReportAlerts owner="doctor-1" />
      <Routes><Route path="/doctor/dashboard" element={null} /><Route path="/doctor/medical-records" element={<DoctorMedicalRecordsPage />} /></Routes>
    </MemoryRouter>)

    const alert = await screen.findByRole('status')
    expect(alert.textContent).toContain('Aisha Lim (P-001) asked for the medical report for their visit on 2 Nov 2026: Sick, RM')
    fireEvent.click(screen.getByRole('link', { name: 'Show visit' }))

    await waitFor(() => expect(document.querySelector('[aria-current="true"]')?.id).toBe('visit-treatment-3'))
    expect(document.getElementById('visit-treatment-4')?.className || '').not.toContain('highlighted')
  })
})
