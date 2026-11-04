class DoctorOption {
  const DoctorOption({
    required this.name,
    required this.specialty,
    required this.yearsExperience,
    required this.matchPercent,
    required this.distanceKm,
    required this.fee,
    this.registrationNumber = 'MMC 58742',
  });

  final String name;
  final String specialty;
  final int yearsExperience;
  final int matchPercent;
  final double distanceKm;
  final int fee;
  final String registrationNumber;

  static const sarah = DoctorOption(
    name: 'Dr. Sarah Tan',
    specialty: 'General practitioner',
    yearsExperience: 10,
    matchPercent: 95,
    distanceKm: 1.2,
    fee: 45,
  );
}

class ClinicOption {
  const ClinicOption({
    required this.id,
    required this.name,
    required this.phone,
    required this.address,
    required this.city,
    required this.state,
    required this.postcode,
    required this.specialities,
    required this.description,
    required this.operatingHours,
    required this.nextAvailableDate,
    required this.nextAvailableTime,
    required this.availableSlotCount,
    this.recommendedFor,
  });

  final String id;
  final String name;
  final String phone;
  final String address;
  final String city;
  final String state;
  final String postcode;
  final List<String> specialities;
  final String? description;
  final String operatingHours;
  final DateTime nextAvailableDate;
  final String nextAvailableTime;
  final int availableSlotCount;

  /// The triage specialty this clinic matched, when it is a recommendation.
  final String? recommendedFor;

  String get fullAddress => [
        address,
        [postcode, city].where((value) => value.isNotEmpty).join(' '),
        state,
      ].where((value) => value.isNotEmpty).join(', ');
  String get specialtyLabel =>
      specialities.isEmpty ? 'General consultation' : specialities.join(', ');

  factory ClinicOption.fromJson(Map<String, dynamic> json) => ClinicOption(
        id: json['id'] as String,
        name: json['name'] as String,
        phone: json['phone'] as String,
        address: json['address'] as String,
        city: json['city'] as String,
        state: json['state'] as String,
        postcode: json['postcode'] as String,
        specialities: (json['specialities'] as List<dynamic>? ?? const [])
            .map((value) => value.toString().trim())
            .where((value) => value.isNotEmpty)
            .toList(),
        description: json['description'] as String?,
        operatingHours: json['operatingHours'] as String,
        nextAvailableDate: DateTime.parse(json['nextAvailableDate'] as String),
        nextAvailableTime: json['nextAvailableTime'] as String,
        availableSlotCount: json['availableSlotCount'] as int,
        recommendedFor: json['recommendedFor'] as String?,
      );

  static final sample = ClinicOption(
    id: 'sample-clinic',
    name: 'Clinic',
    phone: '+60120000000',
    address: 'Clinic address',
    city: 'Kuala Lumpur',
    state: 'Kuala Lumpur',
    postcode: '50000',
    specialities: const ['General consultation'],
    description: 'Primary care clinic',
    operatingHours: 'Contact clinic for opening hours',
    nextAvailableDate: DateTime(2026, 9, 7),
    nextAvailableTime: '09:00:00',
    availableSlotCount: 1,
  );
}

class AppointmentSlotOption {
  const AppointmentSlotOption({
    required this.id,
    required this.clinicId,
    required this.date,
    required this.startTime,
    required this.endTime,
    required this.doctorName,
    required this.appointmentType,
    required this.remainingCapacity,
  });

  final String id;
  final String clinicId;
  final DateTime date;
  final String startTime;
  final String endTime;
  final String doctorName;
  final String appointmentType;
  final int remainingCapacity;

  factory AppointmentSlotOption.fromJson(Map<String, dynamic> json) =>
      AppointmentSlotOption(
        id: json['id'] as String,
        clinicId: json['clinicId'] as String,
        date: DateTime.parse(json['date'] as String),
        startTime: json['startTime'] as String,
        endTime: json['endTime'] as String,
        doctorName: json['doctorName'] as String,
        appointmentType: json['appointmentType'] as String,
        remainingCapacity: json['remainingCapacity'] as int,
      );
}

class AppointmentDraft {
  const AppointmentDraft({
    required this.doctor,
    required this.dateLabel,
    required this.timeLabel,
    required this.reason,
    this.reference = 'CL-88421',
    this.clinic,
    this.slot,
    this.appointmentId,
    this.status = 'PENDING_REVIEW',
    this.attendanceQrPayload,
    this.attendanceQrState = 'PENDING_APPROVAL',
    this.attendanceQrMessage =
        'The attendance QR will appear after clinic approval.',
    this.attendanceValidFrom,
    this.attendanceValidUntil,
    this.checkedInAt,
    this.decisionMessage,
    this.upcoming = true,
  });

  final DoctorOption doctor;
  final String dateLabel;
  final String timeLabel;
  final String reason;
  final String reference;
  final ClinicOption? clinic;
  final AppointmentSlotOption? slot;
  final String? appointmentId;
  final String status;
  final String? attendanceQrPayload;
  final String attendanceQrState;
  final String attendanceQrMessage;
  final DateTime? attendanceValidFrom;
  final DateTime? attendanceValidUntil;
  final DateTime? checkedInAt;
  final String? decisionMessage;

  /// False once the visit is over, cancelled, rejected or missed. The backend
  /// decides this, so a wrong phone clock cannot change it.
  final bool upcoming;

  String get statusLabel {
    switch (status) {
      case 'PENDING_REVIEW':
        return upcoming ? 'Pending clinic review' : 'Not reviewed';
      case 'WAITING':
        if (checkedInAt != null) return 'Checked in';
        return upcoming ? 'Confirmed' : 'Missed';
      case 'IN_CONSULTATION':
        return 'In consultation';
      case 'COMPLETED':
        return 'Completed';
      case 'CANCELLED':
        return 'Cancelled';
      case 'REJECTED':
        return 'Rejected';
      default:
        return status.replaceAll('_', ' ');
    }
  }

  String get clinicName => clinic?.name ?? 'Kuala Lumpur Family Clinic';
  String get clinicAddress =>
      clinic?.fullAddress ?? '12 Jalan Ampang, 50450 Kuala Lumpur';

  static const sample = AppointmentDraft(
    doctor: DoctorOption.sarah,
    dateLabel: 'Thu, 13 Aug',
    timeLabel: '3:30 PM',
    reason: 'Severe headache since this morning, 7/10. No fever reported.',
  );
}
