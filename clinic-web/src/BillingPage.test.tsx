import { medicineLabel } from './BillingPage'
import type { ClinicInvoice } from './types'

const fee = { description: 'Consultation fee', quantity: 1, lineTotal: 50 }
const medicine = { description: 'Paracetamol 500mg', quantity: 10, lineTotal: 9 }

function invoice(changes: Partial<ClinicInvoice>): ClinicInvoice {
  return {
    id: 'i1', invoiceNumber: 'INV-1', clinicName: 'Clinic', patientName: 'Adam', doctorName: 'Dr. Lee',
    visitDate: '2026-11-18', diagnosis: 'Fever', totalAmount: 59, currency: 'MYR', status: 'UNPAID',
    paymentMethod: null, paidAt: null, paidByName: null, createdAt: '2026-11-18T07:00:00Z', lineItems: [fee, medicine],
    ...changes,
  }
}

describe('medicineLabel', () => {
  it('holds medicine until the bill is paid', () => {
    expect(medicineLabel(invoice({}))).toBe('Hand over medicine after payment')
  })

  it('shows medicine as collected when the bill was paid', () => {
    const paid = invoice({ status: 'PAID', paymentMethod: 'STRIPE', paidAt: '2026-11-18T07:42:00Z' })
    expect(medicineLabel(paid)).toBe(`Medicine collected · ${new Date('2026-11-18T07:42:00Z').toLocaleString('en-MY')}`)
  })

  it('says there is no medicine for a consultation-only bill', () => {
    expect(medicineLabel(invoice({ lineItems: [fee] }))).toBe('')
    expect(medicineLabel(invoice({ lineItems: [fee], status: 'PAID', paymentMethod: 'COUNTER', paidAt: '2026-11-18T07:42:00Z' }))).toBe('No medicine')
  })
})
