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

  /// Opens turn-by-turn directions to the clinic's address in Google Maps
  /// (app or website).
  Uri get directionsUrl => Uri.https('www.google.com', '/maps/dir/',
      {'api': '1', 'destination': fullAddress});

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
      );

  static const sample = ClinicOption(
    id: 'sample-clinic',
    name: 'Clinic',
    phone: '+60120000000',
    address: 'Clinic address',
    city: 'Kuala Lumpur',
    state: 'Kuala Lumpur',
    postcode: '50000',
    specialities: ['General consultation'],
    description: 'Primary care clinic',
    operatingHours: 'Contact clinic for opening hours',
  );
}

class DoctorListing {
  const DoctorListing({
    required this.id,
    required this.name,
    required this.speciality,
    required this.mmcVerified,
    required this.clinic,
    required this.availableSlotCount,
    this.qualification,
    this.nextAvailableDate,
    this.nextAvailableTime,
    this.recommendedFor,
    this.distanceKm,
  });

  final String id;
  final String name;
  final String speciality;

  /// Straight-line distance to the clinic; null without the patient's
  /// location or the clinic's map position.
  final double? distanceKm;

  /// Only set for doctors verified against the MMC register.
  final String? qualification;
  final bool mmcVerified;
  final ClinicOption clinic;
  final int availableSlotCount;
  final DateTime? nextAvailableDate;
  final String? nextAvailableTime;

  /// The triage specialty this doctor matched, when it is a recommendation.
  final String? recommendedFor;

  bool get bookable => availableSlotCount > 0;

  factory DoctorListing.fromJson(Map<String, dynamic> json) => DoctorListing(
        id: json['id'] as String,
        name: json['name'] as String,
        speciality: json['speciality'] as String,
        qualification: json['qualification'] as String?,
        mmcVerified: json['mmcVerified'] as bool,
        clinic: ClinicOption.fromJson(json['clinic'] as Map<String, dynamic>),
        availableSlotCount: json['availableSlotCount'] as int,
        nextAvailableDate:
            DateTime.tryParse(json['nextAvailableDate'] as String? ?? ''),
        nextAvailableTime: json['nextAvailableTime'] as String?,
        recommendedFor: json['recommendedFor'] as String?,
        distanceKm: (json['distanceKm'] as num?)?.toDouble(),
      );

  static const sample = DoctorListing(
    id: 'sample-doctor',
    name: 'Doctor',
    speciality: 'General Practice',
    mmcVerified: false,
    clinic: ClinicOption.sample,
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
    this.doctorId,
  });

  final String id;
  final String clinicId;
  final String? doctorId;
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
        doctorId: json['doctorId'] as String?,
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
    this.attendancePatientName,
    this.attendanceClinicName,
    this.attendanceHash,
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

  /// Readable details shown beside the attendance QR. [attendanceHash] is the
  /// HMAC-SHA256 signature inside the QR, which reception also sees on check-in.
  final String? attendancePatientName;
  final String? attendanceClinicName;
  final String? attendanceHash;

  /// False once the visit is over, cancelled, rejected or missed. The backend
  /// decides this, so a wrong phone clock cannot change it.
  final bool upcoming;

  String get statusLabel {
    switch (status) {
      case 'PENDING_REVIEW':
        return upcoming ? 'Pending clinic review' : 'Not reviewed';
      case 'WAITING':
        if (checkedInAt != null) {
          return upcoming ? 'Checked in' : 'Not completed';
        }
        return upcoming ? 'Confirmed' : 'Missed';
      case 'IN_CONSULTATION':
        return upcoming ? 'In consultation' : 'Not completed';
      case 'COMPLETED':
        return 'Completed';
      case 'NO_SHOW':
        return 'No-show';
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
