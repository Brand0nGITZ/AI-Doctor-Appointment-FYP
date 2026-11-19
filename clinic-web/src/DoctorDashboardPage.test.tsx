import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { vi } from 'vitest'
import { DoctorDashboardPage } from './DoctorDashboardPage'
import type { DoctorDashboard, QueueAppointment } from './types'

const apiMocks = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))

vi.mock('./api', () => ({ api: apiMocks }))
vi.mock('./DoctorLayout', () => ({ DoctorLayout: ({ children }: { children: ReactNode }) => children }))
// The waiting-report card has its own tests; here the page talks only to the queue endpoint.
vi.mock('./reportRequests', async original => ({ ...await original<typeof import('./reportRequests')>(), useReportRequests: () => [] }))

const waitingPatient: QueueAppointment = {
  id: 'appointment-1',
  patientReference: 'P-001',
  patientName: 'Test Patient',
  phone: '+60123456789',
  doctorName: 'Dr Lee',
  date: '2026-11-02',
  startTime: '09:00:00',
  endTime: '09:30:00',
  bookingSource: 'ONLINE',
  visitReason: 'Fever',
  queueNumber: 1,
  status: 'WAITING',
}

function dashboard(currentPatient?: QueueAppointment): DoctorDashboard {
  return {
    staffId: 'doctor-1',
    doctorName: 'Dr Lee',
    clinicName: 'BrightCare',
    date: '2026-11-02',
    total: 1,
    waiting: currentPatient ? 0 : 1,
    completed: 0,
    currentPatient,
    appointments: [currentPatient || waitingPatient],
  }
}

function ConsultationLocation() {
  return <div>Consultation route: {useLocation().search}</div>
}

describe('DoctorDashboardPage', () => {
  it('starts the selected patient and opens the returned active consultation', async () => {
    const activePatient = { ...waitingPatient, status: 'IN_CONSULTATION' as const }
    apiMocks.get.mockResolvedValueOnce({ data: dashboard() })
    apiMocks.post.mockResolvedValueOnce({ data: dashboard(activePatient) })

    render(<MemoryRouter initialEntries={['/doctor/dashboard']}><Routes>
      <Route path="/doctor/dashboard" element={<DoctorDashboardPage />} />
      <Route path="/doctor/consultation" element={<ConsultationLocation />} />
    </Routes></MemoryRouter>)

    fireEvent.click(await screen.findByRole('button', { name: 'Start consultation' }))

    await waitFor(() => expect(apiMocks.post).toHaveBeenCalledWith('/api/doctor-dashboard/appointments/appointment-1/start'))
    expect(await screen.findByText('Consultation route: ?appointmentId=appointment-1')).toBeTruthy()
  })
})
