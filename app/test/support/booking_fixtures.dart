import 'package:patient_app/core/services/push_notification_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';

/// Made-up booking data for widget tests only.
const testDoctor =
    DoctorOption(name: 'Dr. Sarah Tan', specialty: 'General practitioner');

const testClinic = ClinicOption(
  id: 'test-clinic',
  name: 'Test Clinic',
  phone: '+60120000000',
  address: '1 Jalan Test',
  city: 'Kuala Lumpur',
  state: 'Kuala Lumpur',
  postcode: '50000',
  specialities: ['General consultation'],
  description: 'Primary care clinic',
  operatingHours: 'Contact clinic for opening hours',
);

const testDoctorListing = DoctorListing(
  id: 'test-doctor',
  name: 'Doctor',
  speciality: 'General Practice',
  mmcVerified: false,
  clinic: testClinic,
  availableSlotCount: 1,
);

const testAppointment = AppointmentDraft(
  doctor: testDoctor,
  dateLabel: 'Thu, 13 Aug',
  timeLabel: '3:30 PM',
  reason: 'Severe headache since this morning, 7/10. No fever reported.',
  reference: 'CL-TEST',
  clinic: testClinic,
);

AppointmentReminderDetails testReminder() => AppointmentReminderDetails(
      reminderType: 'DAY_BEFORE',
      doctorName: 'Dr. Sarah Tan',
      clinicName: 'Test Clinic',
      clinicAddress: '1 Jalan Test',
      date: DateTime.now().add(const Duration(days: 1)),
      startTime: '09:00',
    );
