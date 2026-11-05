import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { vi } from 'vitest'
import { ClinicAppointmentNotifications } from './ClinicAppointmentNotifications'
import type { QueueAppointment } from './types'

const apiMocks = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('./api', () => ({ api: apiMocks }))

const appointment: QueueAppointment = {
  id: 'appointment-1',
  patientReference: 'P-001',
  patientName: 'Aisha Rahman',
  phone: '0123456789',
  doctorName: 'Dr Lee',
  date: '2026-11-08',
  startTime: '09:00:00',
  endTime: '09:30:00',
  bookingSource: 'ONLINE',
  visitReason: 'Fever',
  queueNumber: 1,
  status: 'PENDING_REVIEW',
}

describe('ClinicAppointmentNotifications', () => {
  beforeEach(() => {
    sessionStorage.clear()
    apiMocks.get.mockReset()
  })

  it('shows new appointment requests and cancellations and allows each popup to be dismissed', async () => {
    apiMocks.get
      .mockResolvedValueOnce({ data: [appointment] })
      .mockResolvedValueOnce({ data: [
        { ...appointment, status: 'CANCELLED' },
        { ...appointment, id: 'appointment-2', patientName: 'Daniel Tan' },
      ] })

    render(<ClinicAppointmentNotifications clinicId="clinic-1" />)
    await waitFor(() => expect(apiMocks.get).toHaveBeenCalledTimes(1))
    const range = apiMocks.get.mock.calls[0][1].params
    const rangeDays = (new Date(range.to).getTime() - new Date(range.from).getTime()) / 86_400_000
    expect(rangeDays).toBeLessThanOrEqual(93)
    expect(screen.queryByText('Appointment request')).toBeNull()

    fireEvent.focus(window)

    expect(await screen.findByText('Appointment cancellation')).toBeTruthy()
    expect(screen.getByText('Appointment request')).toBeTruthy()
    expect(screen.getByText('An appointment request was made for 08/11/2026.')).toBeTruthy()

    fireEvent.click(screen.getByRole('button', { name: 'Dismiss cancellation from Aisha Rahman' }))
    expect(screen.queryByText('Appointment cancellation')).toBeNull()
    expect(screen.getByText('Appointment request')).toBeTruthy()
  })

  it('shows a recent request when the dashboard opens after the booking was made', async () => {
    apiMocks.get.mockResolvedValueOnce({ data: [{ ...appointment, createdAt: new Date().toISOString() }] })

    render(<ClinicAppointmentNotifications clinicId="clinic-1" />)

    expect(await screen.findByText('Appointment request')).toBeTruthy()
    expect(screen.getByText('An appointment request was made for 08/11/2026.')).toBeTruthy()
  })
})
