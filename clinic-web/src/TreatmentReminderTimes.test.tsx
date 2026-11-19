import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import type { ReactNode } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { vi } from 'vitest'
import { TreatmentManagementPage } from './TreatmentManagementPage'
import type { TreatmentCatalog } from './types'

const apiMocks = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))

vi.mock('./api', () => ({ api: apiMocks }))
vi.mock('./DoctorLayout', () => ({ DoctorLayout: ({ children }: { children: ReactNode }) => children }))

const catalog: TreatmentCatalog = {
  doctors: ['Dr Lee'],
  patients: [{
    appointmentId: 'appointment-1', reference: 'P-001', name: 'Aisha Lim', phone: '+60123456789', details: '', allergies: '',
    doctorName: 'Dr Lee', appointmentDate: '2026-11-20', appointmentTime: '09:00', bookingSource: 'ONLINE', visitReason: 'Fever', queueNumber: 1,
  }],
  medications: [{ code: 'PCM500', name: 'Paracetamol 500 mg', unit: 'tablet', unitPrice: 0.5,
    dosages: ['1 tablet twice daily', '1 tablet when required', '1 tablet three times daily'] }],
}

function times() {
  return within(screen.getByRole('group', { name: 'Reminder times for Paracetamol 500 mg' }))
    .getAllByLabelText(/Dose/).map(box => (box as HTMLInputElement).value)
}

describe('Prescription reminder times', () => {
  beforeEach(() => {
    apiMocks.get.mockReset(); apiMocks.post.mockReset()
    apiMocks.get.mockImplementation((url: string) => Promise.resolve({ data: url.endsWith('/catalog') ? catalog : [] }))
  })

  it('starts from the usual times, sends the times the doctor typed, and resets them for a new dosage', async () => {
    apiMocks.post.mockResolvedValue({ data: { totalAmount: 50 } })
    render(<MemoryRouter initialEntries={['/treatments?appointmentId=appointment-1']}><TreatmentManagementPage /></MemoryRouter>)

    await screen.findByRole('group', { name: 'Reminder times for Paracetamol 500 mg' })
    expect(times()).toEqual(['08:00', '20:00'])

    fireEvent.change(screen.getByLabelText('Dosage'), { target: { value: '1 tablet when required' } })
    expect(screen.getByText('No reminder: taken when needed.')).toBeTruthy()
    fireEvent.change(screen.getByLabelText('Dosage'), { target: { value: '1 tablet three times daily' } })
    expect(times()).toEqual(['08:00', '14:00', '20:00'])

    fireEvent.change(screen.getByLabelText('Dose 1'), { target: { value: '09:30' } })
    fireEvent.change(screen.getByLabelText('Diagnosis'), { target: { value: 'Viral fever' } })
    fireEvent.click(screen.getByRole('button', { name: 'Complete consultation' }))

    await waitFor(() => expect(apiMocks.post).toHaveBeenCalled())
    expect(apiMocks.post.mock.calls[0][1].prescriptions[0]).toEqual({
      medicationCode: 'PCM500', dosage: '1 tablet three times daily', quantity: 1, reminderTimes: ['09:30', '14:00', '20:00'],
    })
  })
})
