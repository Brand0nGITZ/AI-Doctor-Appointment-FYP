export type VerificationStatus = 'PENDING' | 'ADDITIONAL_INFO' | 'VERIFIED' | 'REJECTED'

export interface ClinicProfile {
  clinicId: string; name: string; registrationNumber: string; email: string; phone: string;
  address: string; city: string; state: string; postcode: string; specialities: string[];
  description?: string; operatingHours: string; breakHours?: string | null; verificationStatus: VerificationStatus; rejectionReason?: string;
  /** Set after saving: unbooked slots removed because they no longer fit the new hours. */
  slotsRemoved?: number;
  staffId?: string; staffRole: 'ADMIN' | 'DOCTOR'; mustChangePassword: boolean;
  accountName: string; accountEmail: string;
}

export interface ClinicProfileUpdateInput {
  phone: string; email: string; specialities: string[]; description: string; operatingHours: string; breakHours: string;
}

export interface ClinicScheduleException {
  date: string; open: boolean; startTime?: string; endTime?: string; breakStart?: string; breakEnd?: string; note?: string;
  /** Unbooked slots removed when saving, because they no longer fit the new hours. */
  slotsRemoved?: number;
}

/** How many slots a batch created, and why the others were skipped. */
export interface SlotBatchResult { created: number; skipped: number; skippedReasons: string[] }

/** Fields read from an uploaded SSM document by the backend. Any may be missing. */
export interface SsmExtraction {
  recognised: boolean; registrationNumber?: string | null; oldRegistrationNumber?: string | null; entityName?: string | null;
  address?: string | null; postcode?: string | null; city?: string | null; state?: string | null; ownerName?: string | null;
  expiryDate?: string | null; message: string;
}

export interface ApiErrorBody { message?: string; validationErrors?: Record<string, string> }

export interface AdminIdentity { name: string; email: string; role: 'ADMINISTRATOR' }

export interface AdminClinicApplication {
  clinicId: string; name: string; registrationNumber: string; email: string; phone: string;
  address: string; city: string; state: string; postcode: string; specialities: string[];
  description?: string; operatingHours: string; verificationStatus: VerificationStatus;
  rejectionReason?: string; credentialAvailable: boolean; practiceLicenceAvailable: boolean;
  submittedAt: string; updatedAt: string;
  ownerName?: string | null; ownerEmail?: string | null; ownerPhone?: string | null;
  /** The system's own document check: RUNNING, PASSED, FAILED or UNAVAILABLE. Missing for older applications. */
  autoCheckStatus?: 'RUNNING' | 'PASSED' | 'FAILED' | 'UNAVAILABLE' | null; autoCheckNotes?: string[]; ssmDetails?: string | null; autoCheckedAt?: string | null;
}

export interface AppointmentSlot {
  id: string
  date: string
  startTime: string
  endTime: string
  doctorId: string
  doctorName: string
  capacity: number
  bookedCount: number
  appointmentType: string
  available: boolean
}

export type AppointmentSlotInput = Omit<AppointmentSlot, 'id' | 'bookedCount'>

export interface DoctorAccount {
  staffId: string; fullName: string; email: string; phone?: string; registrationType: MmcRegistrationType;
  registrationNumber: string; speciality: string; mmcVerificationStatus: 'VERIFIED' | 'LEGACY_UNVERIFIED';
  mmcRegisteredName?: string; mmcLatestApcYear?: number; mmcSourceUrl?: string; mmcVerifiedAt?: string;
  active: boolean; mustChangePassword: boolean; temporaryPassword?: string;
}

export type MmcRegistrationType = 'FULL' | 'PROVISIONAL' | 'TPC'

export interface MmcVerification {
  status: 'VERIFIED' | 'NAME_MISMATCH' | 'NOT_FOUND' | 'UNAVAILABLE'; verified: boolean;
  registrationType: MmcRegistrationType; registrationNumber: string; registeredName?: string;
  qualification?: string; graduatedFrom?: string; latestApcYear?: number;
  principalPlaceOfPractice?: string; sourceUrl?: string; checkedAt: string; message: string;
}

export interface DoctorDashboard {
  staffId: string; doctorName: string; clinicName: string; date: string; total: number;
  waiting: number; completed: number; currentPatient?: QueueAppointment; appointments: QueueAppointment[];
}

export interface QueueAppointment {
  id: string; slotId?: string; patientReference: string; patientName: string; phone: string;
  doctorName: string; date: string; startTime: string; endTime: string;
  bookingSource: 'ONLINE' | 'WALK_IN'; visitReason: string; queueNumber: number;
  status: 'PENDING_REVIEW' | 'WAITING' | 'IN_CONSULTATION' | 'COMPLETED' | 'REJECTED' | 'CANCELLED' | 'NO_SHOW';
  reviewReason?: string; attendanceCheckedInAt?: string; createdAt?: string; updatedAt?: string;
}

export interface AttendanceCheckInResult {
  appointmentId: string; patientReference: string; patientName: string; clinicName: string; doctorName: string;
  date: string; startTime: string; endTime: string; queueNumber: number; checkedInAt: string;
  message: string;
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
  appointmentId: string; reference: string; name: string; phone: string; details: string; allergies: string; doctorName: string;
  appointmentDate: string; appointmentTime: string; bookingSource: 'ONLINE' | 'WALK_IN'; visitReason: string; queueNumber: number;
}
export interface MedicationOption { code: string; name: string; unit: string; unitPrice: number; dosages: string[] }
export interface TreatmentCatalog { doctors: string[]; patients: PatientOption[]; medications: MedicationOption[] }
export interface PrescriptionItem { id: string; medicationCode: string; medicationName: string; dosage: string; quantity: number; unitPrice: number; lineTotal: number }
export interface Treatment {
  id: string; appointmentId: string; patientReference: string; patientName: string; doctorName: string; visitDate: string;
  diagnosis: string; clinicalNotes?: string; consultationFee: number; medicationSubtotal: number;
  totalAmount: number; status: 'COMPLETED'; prescriptions: PrescriptionItem[];
  medicalReport?: TreatmentMedicalReport | null;
  /** Set when the patient asked for the medical report (CLI-142); the doctor has until the due time. */
  medicalReportRequestedAt?: string | null; medicalReportDueAt?: string | null;
}
export interface TreatmentMedicalReport { symptoms: string; diagnosis: string; treatmentReasons: string; updatedAt: string }
export interface PrescriptionInput { medicationCode: string; dosage: string; quantity: number }
export interface TreatmentInput {
  appointmentId: string; patientReference: string; patientName: string; doctorName: string; visitDate: string;
  diagnosis: string; clinicalNotes: string; consultationFee: number; prescriptions: PrescriptionInput[];
}

export interface ExtractedMedicalValue {
  name: string; value: string; unit?: string; referenceRange?: string; flag?: string; confidence?: number; manuallyEdited?: boolean;
}

export interface DoctorMedicalReport {
  id: string; title: string; provider: string; reportDate: string; category: string;
  originalFilename: string; contentType: string; fileSize: number;
  status: 'PROCESSING' | 'READY' | 'FAILED'; extractedText?: string; extractedData?: string;
  errorMessage?: string; createdAt: string;
}

export interface AnalyticsDashboard {
  from: string; to: string; appointments: number; completed: number; noShow: number;
  cancelled: number; upcoming: number; revenue: number; outstanding: number; completionRate: number;
  dailyCompleted: { date: string; count: number }[]; refreshedAt: string;
  hourlyDemand: HourlyDemand[]; peakHours: number[];
  weekdayDemand: { day: string; appointments: number }[]; busiestDays: string[];
  slotsOffered: number; slotsBooked: number; slotUtilization: number;
  noShowRate: number; cancellationRate: number; checkedIn: number; checkInDue: number;
  onlineBookings: number; walkIns: number;
  averageWaitMinutes: number | null; averageConsultationMinutes: number | null;
  doctorWorkload: { doctorName: string; appointments: number; completed: number; noShows: number }[];
  topDiagnoses: { diagnosis: string; count: number }[];
  /** The hourly chart runs from the clinic's earliest opening hour to its latest closing hour. */
  openingHour?: number | null; closingHour?: number | null;
  /** Appointments that started outside opening hours; they are left out of the hourly chart and the peak. */
  outsideHoursAppointments?: number;
}

/** {@code lunchBreak}: the clinic's lunch break covers this whole hour on at least one weekday. */
export interface HourlyDemand { hour: number; appointments: number; noShows: number; slotsOffered: number; lunchBreak?: boolean }

export interface ClinicInvoice {
  id: string; invoiceNumber: string; clinicName: string; patientName: string; doctorName: string;
  visitDate: string; diagnosis: string; totalAmount: number; currency: string;
  status: 'UNPAID' | 'PAID'; paymentMethod: 'STRIPE' | 'COUNTER' | null; paidAt: string | null;
  paidByName: string | null; createdAt: string;
  lineItems: { description: string; quantity: number; lineTotal: number }[];
}
