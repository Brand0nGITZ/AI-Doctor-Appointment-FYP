export type VerificationStatus = 'PENDING' | 'VERIFIED' | 'REJECTED'

export interface ClinicProfile {
  clinicId: string; name: string; registrationNumber: string; email: string; phone: string;
  address: string; city: string; state: string; postcode: string; specialities: string[];
  description?: string; operatingHours: string; verificationStatus: VerificationStatus; rejectionReason?: string;
}

export interface ApiErrorBody { message?: string; validationErrors?: Record<string, string> }

export interface AppointmentSlot {
  id: string
  date: string
  startTime: string
  endTime: string
  doctorName: string
  capacity: number
  bookedCount: number
  appointmentType: string
  available: boolean
}

export type AppointmentSlotInput = Omit<AppointmentSlot, 'id' | 'bookedCount'>

export interface PatientOption {
  reference: string; name: string; details: string; allergies: string; doctorName: string;
  appointmentTime: string; bookingSource: 'ONLINE' | 'WALK_IN';
}
export interface MedicationOption { code: string; name: string; unit: string; unitPrice: number; dosages: string[] }
export interface TreatmentCatalog { doctors: string[]; patients: PatientOption[]; medications: MedicationOption[] }
export interface PrescriptionItem { id: string; medicationCode: string; medicationName: string; dosage: string; quantity: number; unitPrice: number; lineTotal: number }
export interface Treatment {
  id: string; patientReference: string; patientName: string; doctorName: string; visitDate: string;
  diagnosis: string; clinicalNotes?: string; consultationFee: number; medicationSubtotal: number;
  totalAmount: number; status: 'COMPLETED'; prescriptions: PrescriptionItem[];
}
export interface PrescriptionInput { medicationCode: string; dosage: string; quantity: number }
export interface TreatmentInput {
  patientReference: string; patientName: string; doctorName: string; visitDate: string;
  diagnosis: string; clinicalNotes: string; consultationFee: number; prescriptions: PrescriptionInput[];
}
