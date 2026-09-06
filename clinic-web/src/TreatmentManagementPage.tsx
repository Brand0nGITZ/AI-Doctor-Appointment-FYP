import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import axios from 'axios'
import { api } from './api'
import { ClinicLayout } from './ClinicLayout'
import type { ApiErrorBody, MedicationOption, Treatment, TreatmentCatalog, TreatmentInput } from './types'

const today = new Date().toISOString().slice(0, 10)
const money = new Intl.NumberFormat('en-MY', { style: 'currency', currency: 'MYR' })

function message(caught: unknown) {
  return axios.isAxiosError<ApiErrorBody>(caught)
    ? caught.response?.data?.message || 'The treatment request could not be completed.'
    : 'The treatment request could not be completed.'
}

function firstForm(catalog: TreatmentCatalog, visitDate: string): TreatmentInput {
  const medication = catalog.medications[0]
  const patient = catalog.patients[0]
  const doctor = patient?.doctorName || catalog.doctors[0] || ''
  return {
    patientReference: patient?.reference || '', patientName: patient?.name || '',
    doctorName: doctor, visitDate, diagnosis: '', clinicalNotes: '',
    consultationFee: 50, prescriptions: medication ? [{ medicationCode: medication.code, dosage: medication.dosages[0], quantity: 1 }] : [],
  }
}

export function TreatmentManagementPage() {
  const [catalog, setCatalog] = useState<TreatmentCatalog | null>(null)
  const [treatments, setTreatments] = useState<Treatment[]>([])
  const [form, setForm] = useState<TreatmentInput | null>(null)
  const [editingId, setEditingId] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [deleting, setDeleting] = useState<Treatment | null>(null)
  const [queueDate, setQueueDate] = useState(today)

  const load = useCallback(async () => {
    setLoading(true); setError('')
    try {
      const [catalogResponse, treatmentResponse] = await Promise.all([
        api.get<TreatmentCatalog>('/api/treatments/catalog', { params: { date: queueDate } }), api.get<Treatment[]>('/api/treatments'),
      ])
      setCatalog(catalogResponse.data); setTreatments(treatmentResponse.data)
      setForm(firstForm(catalogResponse.data, queueDate)); setEditingId(null)
    } catch (caught) { setError(message(caught)) }
    finally { setLoading(false) }
  }, [queueDate])

  useEffect(() => { void load() }, [load])

  const medicineByCode = useMemo(() => new Map(catalog?.medications.map(item => [item.code, item]) || []), [catalog])
  const medicationSubtotal = useMemo(() => form?.prescriptions.reduce((total, item) => {
    const medication = medicineByCode.get(item.medicationCode)
    return total + (medication?.unitPrice || 0) * item.quantity
  }, 0) || 0, [form?.prescriptions, medicineByCode])
  const total = medicationSubtotal + (form?.consultationFee || 0)
  const selectedPatient = catalog?.patients.find(patient => patient.reference === form?.patientReference)
  const availablePatients = useMemo(() => catalog?.patients.filter(patient => patient.doctorName === form?.doctorName) || [], [catalog?.patients, form?.doctorName])
  const datedTreatments = useMemo(() => treatments.filter(treatment => treatment.visitDate === queueDate), [treatments, queueDate])

  function startNew() {
    if (!catalog) return
    setEditingId(null); setForm(firstForm(catalog, queueDate)); setError(''); setNotice('')
  }

  function edit(treatment: Treatment) {
    setEditingId(treatment.id)
    setForm({
      patientReference: treatment.patientReference, patientName: treatment.patientName,
      doctorName: treatment.doctorName, visitDate: queueDate, diagnosis: treatment.diagnosis,
      clinicalNotes: treatment.clinicalNotes || '', consultationFee: Number(treatment.consultationFee),
      prescriptions: treatment.prescriptions.map(item => ({ medicationCode: item.medicationCode, dosage: item.dosage, quantity: item.quantity })),
    })
    setError(''); setNotice(''); window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  function selectPatient(reference: string) {
    const patient = catalog?.patients.find(option => option.reference === reference)
    if (form && patient) setForm({ ...form, patientReference: patient.reference, patientName: patient.name })
  }

  function selectDoctor(doctorName: string) {
    if (!form || !catalog) return
    const firstPatient = catalog.patients.find(patient => patient.doctorName === doctorName)
    setForm({ ...form, doctorName, patientReference: firstPatient?.reference || '', patientName: firstPatient?.name || '' })
  }

  function changeMedication(index: number, code: string) {
    if (!form) return
    const medication = medicineByCode.get(code)
    const prescriptions = [...form.prescriptions]
    prescriptions[index] = { medicationCode: code, dosage: medication?.dosages[0] || '', quantity: prescriptions[index].quantity }
    setForm({ ...form, prescriptions })
  }

  function changePrescription(index: number, field: 'dosage' | 'quantity', value: string | number) {
    if (!form) return
    const prescriptions = [...form.prescriptions]
    prescriptions[index] = { ...prescriptions[index], [field]: value }
    setForm({ ...form, prescriptions })
  }

  function addMedication() {
    if (!form || !catalog) return
    const unused = catalog.medications.find(option => !form.prescriptions.some(item => item.medicationCode === option.code))
    if (!unused) { setError('All prototype medications are already included.'); return }
    setForm({ ...form, prescriptions: [...form.prescriptions, { medicationCode: unused.code, dosage: unused.dosages[0], quantity: 1 }] })
    setError('')
  }

  function removeMedication(index: number) {
    if (!form || form.prescriptions.length === 1) { setError('A treatment requires at least one medication.'); return }
    setForm({ ...form, prescriptions: form.prescriptions.filter((_, itemIndex) => itemIndex !== index) })
  }

  async function save(event: FormEvent) {
    event.preventDefault(); if (!form) return
    if (new Set(form.prescriptions.map(item => item.medicationCode)).size !== form.prescriptions.length) {
      setError('Each medication can only be added once.'); return
    }
    setBusy(true); setError(''); setNotice('')
    try {
      if (editingId) await api.put(`/api/treatments/${editingId}`, form)
      else await api.post('/api/treatments', form)
      setNotice(editingId ? 'Treatment record updated successfully.' : 'Treatment completed and saved successfully.')
      setEditingId(null); if (catalog) setForm(firstForm(catalog, queueDate)); await load()
    } catch (caught) { setError(message(caught)) }
    finally { setBusy(false) }
  }

  async function remove() {
    if (!deleting) return
    setBusy(true); setError(''); setNotice('')
    try {
      await api.delete(`/api/treatments/${deleting.id}`)
      setDeleting(null); setNotice('Treatment record deleted.'); await load()
    } catch (caught) { setError(message(caught)) }
    finally { setBusy(false) }
  }

  return <ClinicLayout><section className="treatment-page">
    <header className="treatment-header"><div><h1>Treatment & prescription</h1><p>Record the consultation, prescribe medication and confirm the final treatment price.</p></div><span className="prototype-pill">Working prototype</span></header>
    {notice ? <div className="alert success treatment-alert">{notice}</div> : null}
    {error ? <div className="alert error treatment-alert">{error}</div> : null}
    {loading || !catalog || !form ? <div className="treatment-loading"><span className="slot-loader" />Loading treatment workspace…</div> : <>
      <section className="doctor-context-bar">
        <div><span className="doctor-context-icon">Dr</span><div><span className="eyebrow">Consultation context</span><h2>Which doctor is consulting?</h2><p>The patient queue below is filtered to bookings and walk-ins assigned to this doctor.</p></div></div>
        <div className="doctor-filters"><label><span>Queue date</span><input type="date" required max={today} value={queueDate} onChange={event => { if (event.target.value) setQueueDate(event.target.value); setNotice(''); setError('') }} /></label><label><span>Consulting doctor</span><select value={form.doctorName} onChange={event => selectDoctor(event.target.value)}>{catalog.doctors.map(doctor => <option key={doctor}>{doctor}</option>)}</select></label></div>
      </section>
      <form className="consultation-grid" onSubmit={save}>
        <section className="consultation-card patient-card">
          <div className="card-heading"><div><span className="eyebrow">Patient retrieved</span><h2>Consultation details</h2></div>{editingId ? <span className="edit-pill">Editing record</span> : null}</div>
          <div className="patient-select-row">
            <label><span>Patient assigned to {form.doctorName}</span><select value={form.patientReference} onChange={event => selectPatient(event.target.value)} disabled={availablePatients.length === 0}>{availablePatients.length ? availablePatients.map(patient => <option key={patient.reference} value={patient.reference}>{patient.appointmentTime} — {patient.reference} — {patient.name}</option>) : <option>No patients in this doctor's queue</option>}</select></label>
            {selectedPatient ? <div className="patient-summary"><span>{selectedPatient.name.split(' ').map(part => part[0]).join('')}</span><div><strong>{selectedPatient.name}</strong><small>{selectedPatient.reference} · {selectedPatient.details}</small><small>{selectedPatient.appointmentTime} · {selectedPatient.bookingSource === 'ONLINE' ? 'Online booking' : 'Walk-in'}</small><em>Allergies: {selectedPatient.allergies}</em></div></div> : null}
          </div>
          <div className="consultation-fields">
            <label className="field-full"><span>Diagnosis</span><input required maxLength={300} placeholder="e.g. Acute upper respiratory infection" value={form.diagnosis} onChange={event => setForm({ ...form, diagnosis: event.target.value })} /></label>
            <label className="field-full"><span>Clinical notes</span><textarea maxLength={4000} placeholder="Symptoms, examination and treatment advice" value={form.clinicalNotes} onChange={event => setForm({ ...form, clinicalNotes: event.target.value })} /></label>
          </div>
        </section>

        <section className="consultation-card prescription-card">
          <div className="card-heading"><div><span className="eyebrow">Prescription</span><h2>Medication</h2></div><button className="secondary compact-button" type="button" onClick={addMedication}>+ Add medication</button></div>
          <div className="prescription-list">{form.prescriptions.map((item, index) => {
            const medication = medicineByCode.get(item.medicationCode) as MedicationOption | undefined
            return <article className="prescription-row" key={`${index}-${item.medicationCode}`}>
              <span className="medicine-number">{index + 1}</span>
              <label className="medicine-field"><span>Medication</span><select value={item.medicationCode} onChange={event => changeMedication(index, event.target.value)}>{catalog.medications.map(option => <option key={option.code} value={option.code}>{option.name} — {money.format(option.unitPrice)}/{option.unit}</option>)}</select></label>
              <label><span>Dosage</span><select value={item.dosage} onChange={event => changePrescription(index, 'dosage', event.target.value)}>{medication?.dosages.map(dosage => <option key={dosage}>{dosage}</option>)}</select></label>
              <label className="quantity-field"><span>Quantity</span><input type="number" min="1" max="500" required value={item.quantity} onChange={event => changePrescription(index, 'quantity', Number(event.target.value))} /></label>
              <div className="price-field"><span>Price</span><strong>{money.format((medication?.unitPrice || 0) * item.quantity)}</strong><small>{money.format(medication?.unitPrice || 0)} each</small></div>
              <button className="remove-medicine" type="button" aria-label={`Remove ${medication?.name}`} onClick={() => removeMedication(index)}>×</button>
            </article>
          })}</div>
        </section>

        <aside className="price-card">
          <span className="eyebrow">Payment summary</span><h2>Final treatment price</h2>
          <label><span>Consultation fee (RM)</span><input type="number" min="0" max="99999.99" step="0.01" required value={form.consultationFee} onChange={event => setForm({ ...form, consultationFee: Number(event.target.value) })} /></label>
          <dl><div><dt>Medication subtotal</dt><dd>{money.format(medicationSubtotal)}</dd></div><div className="grand-total"><dt>Total amount</dt><dd>{money.format(total)}</dd></div></dl>
          <p>Prices are recalculated securely when this record is saved.</p>
          <button className="primary complete-treatment" disabled={busy}>{busy ? 'Saving…' : editingId ? 'Save treatment changes' : 'Complete treatment'}</button>
          {editingId ? <button className="secondary cancel-edit" type="button" onClick={startNew}>Cancel editing</button> : null}
        </aside>
      </form>

      <section className="records-section"><div className="records-heading"><div><span className="eyebrow">Clinic history for selected date</span><h2>Saved treatments</h2></div><strong>{datedTreatments.length} record{datedTreatments.length === 1 ? '' : 's'}</strong></div>
        {datedTreatments.length === 0 ? <div className="records-empty"><span>Rx</span><h3>No treatment records for this date</h3><p>Complete a consultation to save the first record for the selected queue date.</p></div>
          : <div className="treatment-records">{datedTreatments.map(treatment => <article key={treatment.id}><div className="record-patient"><span>{treatment.patientName.split(' ').map(part => part[0]).join('')}</span><div><strong>{treatment.patientName}</strong><small>{treatment.patientReference}</small></div></div><div><small>Diagnosis</small><strong>{treatment.diagnosis}</strong><span>{treatment.doctorName}</span></div><div><small>Prescription</small><strong>{treatment.prescriptions.length} medication{treatment.prescriptions.length === 1 ? '' : 's'}</strong><span>{treatment.prescriptions.map(item => item.medicationName).join(', ')}</span></div><div className="record-total"><small>Total</small><strong>{money.format(Number(treatment.totalAmount))}</strong><span>Completed</span></div><div className="record-actions"><button type="button" onClick={() => edit(treatment)}>Edit</button><button className="danger-text" type="button" onClick={() => setDeleting(treatment)}>Delete</button></div></article>)}</div>}
      </section>
    </>}
  </section>

  {deleting ? <div className="slot-modal-backdrop"><section className="slot-modal delete-modal" role="alertdialog" aria-modal="true"><span className="delete-symbol">!</span><h2>Delete treatment record?</h2><p>The completed treatment for {deleting.patientName} on {deleting.visitDate} will be permanently removed.</p><footer><button className="secondary" type="button" onClick={() => setDeleting(null)}>Cancel</button><button className="danger-button" type="button" disabled={busy} onClick={remove}>{busy ? 'Deleting…' : 'Delete record'}</button></footer></section></div> : null}
  </ClinicLayout>
}
