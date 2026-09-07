export type VerificationStatus = 'PENDING' | 'ADDITIONAL_INFO' | 'VERIFIED' | 'REJECTED'

export interface ClinicProfile {
  clinicId: string; name: string; registrationNumber: string; email: string; phone: string;
  address: string; city: string; state: string; postcode: string; specialities: string[];
  description?: string; operatingHours: string; verificationStatus: VerificationStatus; rejectionReason?: string;
}

export interface ApiErrorBody { message?: string; validationErrors?: Record<string, string> }

export interface AdminIdentity { name: string; email: string; role: 'ADMINISTRATOR' }

export interface AdminClinicApplication {
  clinicId: string; name: string; registrationNumber: string; email: string; phone: string;
  address: string; city: string; state: string; postcode: string; specialities: string[];
  description?: string; operatingHours: string; verificationStatus: VerificationStatus;
  rejectionReason?: string; credentialAvailable: boolean; practiceLicenceAvailable: boolean;
  submittedAt: string; updatedAt: string;
}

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

export interface QueueAppointment {
  id: string; slotId?: string; patientReference: string; patientName: string; phone: string;
  doctorName: string; date: string; startTime: string; endTime: string;
  bookingSource: 'ONLINE' | 'WALK_IN'; visitReason: string; queueNumber: number;
  status: 'WAITING' | 'IN_CONSULTATION' | 'COMPLETED' | 'CANCELLED';
}

export interface AvailableTime { slotId: string | null; startTime: string; endTime: string }
export interface DoctorAvailability { doctorName: string; available: boolean; availableTimes: AvailableTime[] }
export interface WalkInOptions {
  date: string; arrivalTime: string; defaultDurationMinutes: number; doctors: DoctorAvailability[];
}
export interface WalkInInput {
  fullName: string; phone: string; icNumber: string; dateOfBirth: string; gender: string;
  emergencyContact: string; knownAllergies: string; appointmentDate: string; arrivalTime: string;
  visitReason: string; doctorName: string; slotId: string | null; startTime: string;
}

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

export interface AnalyticsDashboard {
  from: string; to: string; appointments: number; completed: number; noShow: number;
  cancelled: number; upcoming: number; revenue: number; completionRate: number;
  dailyCompleted: { date: string; count: number }[]; refreshedAt: string;
}
