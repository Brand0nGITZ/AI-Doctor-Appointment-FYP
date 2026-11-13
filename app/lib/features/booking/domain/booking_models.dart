class DoctorOption {
  const DoctorOption({required this.name, required this.specialty});

  final String name;
  final String specialty;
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
  Uri get directionsUrl => Uri.https(
      'www.google.com', '/maps/dir/', {'api': '1', 'destination': fullAddress});

  String get fullAddress => [
        address,
        [postcode, city].where((value) => value.isNotEmpty).join(' '),
        state,
      ].where((value) => value.isNotEmpty).join(', ');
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
    required this.reference,
    this.clinic,
    this.slot,
    this.appointmentId,
    this.status = 'WAITING',
    this.attendanceQrPayload,
    this.attendanceQrState = 'UNAVAILABLE',
    this.attendanceQrMessage = 'Attendance QR is unavailable.',
    this.attendanceValidFrom,
    this.attendanceValidUntil,
    this.checkedInAt,
    this.decisionMessage,
    this.upcoming = true,
    this.attendancePatientName,
    this.attendanceClinicName,
    this.patientsAhead,
    this.estimatedWaitMinutes,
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

  /// Readable details shown beside the attendance QR.
  final String? attendancePatientName;
  final String? attendanceClinicName;

  /// False once the visit is over, cancelled or missed. The backend
  /// decides this, so a wrong phone clock cannot change it.
  final bool upcoming;

  /// Only set after check-in, while the patient is waiting for the doctor.
  final int? patientsAhead;
  final int? estimatedWaitMinutes;

  /// Short wait line, e.g. "2 ahead · about 40 min". Null until checked in.
  String? get waitLabel {
    final ahead = patientsAhead;
    if (ahead == null) return null;
    return ahead == 0
        ? "You're next"
        : '$ahead ahead · about $estimatedWaitMinutes min';
  }

  String get statusLabel {
    switch (status) {
      // Requests made before bookings were confirmed automatically.
      case 'PENDING_REVIEW':
        return 'Not confirmed';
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

  String get clinicName => clinic?.name ?? attendanceClinicName ?? 'Clinic';
  String get clinicAddress => clinic?.fullAddress ?? '';
}
