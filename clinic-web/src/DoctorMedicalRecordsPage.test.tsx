import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { vi } from 'vitest'
import { DoctorMedicalRecordsPage } from './DoctorMedicalRecordsPage'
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
    render(<DoctorMedicalRecordsPage />)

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
    render(<DoctorMedicalRecordsPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'Write medical report' }))
    fireEvent.change(screen.getByLabelText('Reasons for treatment'), { target: { value: 'Rest' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save report' }))

    expect(await screen.findByText('Treatment record was not found.')).toBeTruthy()
    expect(screen.getByRole('dialog')).toBeTruthy()
  })
})
