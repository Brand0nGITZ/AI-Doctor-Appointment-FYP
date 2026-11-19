import { useEffect, useState } from 'react'
import axios from 'axios'
import { api } from './api'
import { ClinicLayout } from './ClinicLayout'
import type { ApiErrorBody, ClinicInvoice } from './types'

const money = new Intl.NumberFormat('en-MY', { style: 'currency', currency: 'MYR' })

function apiMessage(caught: unknown, fallback: string) {
  return axios.isAxiosError<ApiErrorBody>(caught) ? caught.response?.data?.message || fallback : fallback
}

function paidLabel(invoice: ClinicInvoice) {
  if (invoice.status !== 'PAID') return 'Awaiting payment'
  const when = invoice.paidAt ? new Date(invoice.paidAt).toLocaleString('en-MY') : ''
  return invoice.paymentMethod === 'COUNTER'
    ? `Paid at counter · ${when}${invoice.paidByName ? ` · ${invoice.paidByName}` : ''}`
    : `Paid online · ${when}`
}

/** The front desk hands medicine over only once the bill is paid, so payment is when it is collected. */
export function medicineLabel(invoice: ClinicInvoice) {
  // The first line is always the consultation fee; any further lines are medicines.
  if (invoice.lineItems.length <= 1) return invoice.status === 'PAID' ? 'No medicine' : ''
  if (invoice.status !== 'PAID') return 'Hand over medicine after payment'
  return `Medicine collected · ${invoice.paidAt ? new Date(invoice.paidAt).toLocaleString('en-MY') : ''}`
}

export function BillingPage() {
  const [invoices, setInvoices] = useState<ClinicInvoice[]>([])
  const [filter, setFilter] = useState<'UNPAID' | 'PAID'>('UNPAID')
  const [loading, setLoading] = useState(true)
  const [busyId, setBusyId] = useState('')
  const [error, setError] = useState('')

  async function load() {
    setLoading(true)
    try { setInvoices((await api.get<ClinicInvoice[]>('/api/invoices')).data); setError('') }
    catch (caught) { setError(apiMessage(caught, 'Unable to load invoices.')) }
    finally { setLoading(false) }
  }
  useEffect(() => { void load() }, [])

  async function markPaid(invoice: ClinicInvoice) {
    if (!window.confirm(`Confirm ${money.format(invoice.totalAmount)} was received at the counter for ${invoice.invoiceNumber}?`)) return
    setBusyId(invoice.id); setError('')
    try {
      const updated = (await api.patch<ClinicInvoice>(`/api/invoices/${invoice.id}/counter-payment`)).data
      setInvoices(current => current.map(item => item.id === updated.id ? updated : item))
    } catch (caught) {
      setError(apiMessage(caught, 'The payment could not be recorded.'))
      void load()
    } finally { setBusyId('') }
  }

  const shown = invoices.filter(invoice => invoice.status === filter)
  const outstanding = invoices.filter(invoice => invoice.status === 'UNPAID')
    .reduce((sum, invoice) => sum + invoice.totalAmount, 0)

  return <ClinicLayout><section className="treatment-page">
    <header className="slots-header"><div><span className="eyebrow">Front desk billing</span><h1>Invoices</h1><p>Invoices are created when a doctor saves a consultation. Record payments received at the counter here; online payments update automatically. Hand over medicine only once the bill is paid.</p></div></header>
    {error ? <div className="alert error treatment-alert">{error}</div> : null}
    {loading ? <div className="treatment-loading"><span className="slot-loader" />Loading invoices…</div>
      : <section className="records-section">
        <div className="records-heading"><div><span className="eyebrow">Outstanding {money.format(outstanding)}</span><h2>{filter === 'UNPAID' ? 'Unpaid invoices' : 'Paid invoices'}</h2></div>
          <div className="slots-header-actions">
            <button type="button" className={filter === 'UNPAID' ? 'primary' : 'secondary'} onClick={() => setFilter('UNPAID')}>Unpaid</button>
            <button type="button" className={filter === 'PAID' ? 'primary' : 'secondary'} onClick={() => setFilter('PAID')}>Paid</button>
          </div>
        </div>
        {shown.length === 0 ? <p>{filter === 'UNPAID' ? 'No unpaid invoices.' : 'No paid invoices yet.'}</p>
          : <div className="treatment-records billing-records">{shown.map(invoice => <article key={invoice.id}>
            <div className="record-patient"><span>{invoice.patientName.split(' ').map(part => part[0]).join('').slice(0, 3)}</span><div><strong>{invoice.patientName}</strong><small>{invoice.invoiceNumber}</small><small>{invoice.visitDate}</small></div></div>
            <div><small>Consultation</small><strong>{invoice.doctorName}</strong><span>{invoice.diagnosis}</span></div>
            <div><small>Bill details</small><ul className="bill-lines">{invoice.lineItems.map((line, index) => <li key={index}>
              <span>{line.description}{line.quantity > 1 ? ` × ${line.quantity}` : ''}</span>
              <b>{money.format(line.lineTotal)}</b>
            </li>)}</ul></div>
            <div><small>Status</small><strong>{invoice.status === 'PAID' ? 'Paid' : 'Unpaid'}</strong><span>{paidLabel(invoice)}</span>{medicineLabel(invoice) ? <span>{medicineLabel(invoice)}</span> : null}</div>
            <div className="record-total"><small>Total</small><strong>{money.format(invoice.totalAmount)}</strong>
              {invoice.status === 'UNPAID'
                ? <button type="button" className="secondary" style={{ whiteSpace: 'nowrap' }} disabled={busyId === invoice.id} onClick={() => void markPaid(invoice)}>{busyId === invoice.id ? 'Saving…' : 'Mark paid at counter'}</button>
                : <span>{invoice.paymentMethod === 'COUNTER' ? 'Counter' : 'Stripe'}</span>}
            </div>
          </article>)}</div>}
      </section>}
  </section></ClinicLayout>
}
