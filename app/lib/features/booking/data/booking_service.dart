import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/services/location_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';

class BookingService {
  BookingService({
    Dio? dio,
    FirebaseAuth? firebaseAuth,
    Future<String> Function()? tokenProvider,
  })  : _dio = dio ?? createApiClient(),
        _firebaseAuth = firebaseAuth,
        _tokenProvider = tokenProvider;

  final Dio _dio;
  final FirebaseAuth? _firebaseAuth;
  final Future<String> Function()? _tokenProvider;

  /// With [triageSessionId], clinics matching that assessment's suggested
  /// care are returned first and marked as recommended. With [location],
  /// nearer clinics come first and each doctor shows its distance.
  Future<List<DoctorListing>> doctors({
    int? triageSessionId,
    PatientLocation? location,
  }) async {
    final response = await _dio.get<List<dynamic>>(
      '/api/v1/patient-booking/doctors',
      queryParameters: {
        if (triageSessionId != null) 'triageSessionId': triageSessionId,
        if (location != null) 'latitude': location.latitude,
        if (location != null) 'longitude': location.longitude,
      },
      options: await _options(),
    );
    return (response.data ?? const [])
        .map((value) => DoctorListing.fromJson(value as Map<String, dynamic>))
        .toList();
  }

  Future<List<AppointmentSlotOption>> doctorSlots(String doctorId) async {
    final response = await _dio.get<List<dynamic>>(
      '/api/v1/patient-booking/doctors/$doctorId/slots',
      options: await _options(),
    );
    return (response.data ?? const [])
        .map((value) =>
            AppointmentSlotOption.fromJson(value as Map<String, dynamic>))
        .toList();
  }

  Future<AppointmentDraft> book({
    required ClinicOption clinic,
    required AppointmentSlotOption slot,
    String? reason,
    int? triageSessionId,
  }) async {
    // With a triage session the backend writes the visit reason from the
    // stored assessment, so no free-text reason is sent.
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/v1/patient-booking/appointments',
      data: triageSessionId != null
          ? {'slotId': slot.id, 'triageSessionId': triageSessionId}
          : {'slotId': slot.id, 'visitReason': reason},
      options: await _options(),
    );
    final data = response.data!;
    final attendance = data['attendanceQr'] as Map<String, dynamic>?;
    return AppointmentDraft(
      doctor: DoctorOption(
        name: data['doctorName'] as String,
        specialty: data['appointmentType'] as String,
        yearsExperience: 0,
        matchPercent: 0,
        distanceKm: 0,
        fee: 0,
        registrationNumber: '',
      ),
      dateLabel: appointmentDateLabel(DateTime.parse(data['date'] as String)),
      timeLabel: appointmentTimeLabel(data['startTime'] as String),
      reason: data['visitReason'] as String,
      reference: data['reference'] as String,
      appointmentId: data['appointmentId'] as String,
      status: data['status'] as String? ?? 'PENDING_REVIEW',
      attendanceQrPayload: attendance?['payload'] as String?,
      attendancePatientName: attendance?['patientName'] as String?,
      attendanceClinicName: attendance?['clinicName'] as String?,
      attendanceHash: attendance?['verificationHash'] as String?,
      attendanceQrState: attendance?['state'] as String? ?? 'PENDING_APPROVAL',
      attendanceQrMessage: attendance?['message'] as String? ??
          'The attendance QR will appear after clinic approval.',
      attendanceValidFrom:
          DateTime.tryParse(attendance?['validFrom'] as String? ?? ''),
      attendanceValidUntil:
          DateTime.tryParse(attendance?['validUntil'] as String? ?? ''),
      checkedInAt:
          DateTime.tryParse(attendance?['checkedInAt'] as String? ?? ''),
      decisionMessage: data['decisionMessage'] as String?,
      clinic: clinic,
      slot: slot,
    );
  }

  Future<AppointmentDraft> refreshAppointment(AppointmentDraft current) async {
    final appointmentId = current.appointmentId;
    if (appointmentId == null) return current;
    final response = await _dio.get<Map<String, dynamic>>(
      '/api/v1/patient-booking/appointments/$appointmentId',
      options: await _options(),
    );
    final data = response.data!;
    final attendance = data['attendanceQr'] as Map<String, dynamic>?;
    return AppointmentDraft(
      doctor: DoctorOption(
        name: data['doctorName'] as String,
        specialty: data['appointmentType'] as String,
        yearsExperience: current.doctor.yearsExperience,
        matchPercent: current.doctor.matchPercent,
        distanceKm: current.doctor.distanceKm,
        fee: current.doctor.fee,
        registrationNumber: current.doctor.registrationNumber,
      ),
      dateLabel: appointmentDateLabel(DateTime.parse(data['date'] as String)),
      timeLabel: appointmentTimeLabel(data['startTime'] as String),
      reason: data['visitReason'] as String,
      reference: data['reference'] as String,
      appointmentId: appointmentId,
      status: data['status'] as String,
      attendanceQrPayload: attendance?['payload'] as String?,
      attendancePatientName: attendance?['patientName'] as String?,
      attendanceClinicName: attendance?['clinicName'] as String?,
      attendanceHash: attendance?['verificationHash'] as String?,
      attendanceQrState: attendance?['state'] as String? ?? 'UNAVAILABLE',
      attendanceQrMessage:
          attendance?['message'] as String? ?? 'Attendance QR is unavailable.',
      attendanceValidFrom:
          DateTime.tryParse(attendance?['validFrom'] as String? ?? ''),
      attendanceValidUntil:
          DateTime.tryParse(attendance?['validUntil'] as String? ?? ''),
      checkedInAt:
          DateTime.tryParse(attendance?['checkedInAt'] as String? ?? ''),
      decisionMessage: data['decisionMessage'] as String?,
      upcoming: data['upcoming'] as bool? ?? true,
      clinic: current.clinic,
      slot: current.slot,
    );
  }

  /// The next visit comes first, then past visits with the most recent first.
  Future<List<AppointmentDraft>> appointments() async {
    final response = await _dio.get<List<dynamic>>(
      '/api/v1/patient-booking/appointments',
      options: await _options(),
    );
    return (response.data ?? const [])
        .map((value) => _appointmentFrom(value as Map<String, dynamic>))
        .toList();
  }

  Future<AppointmentDraft> appointmentById(String appointmentId) async {
    final response = await _dio.get<Map<String, dynamic>>(
      '/api/v1/patient-booking/appointments/$appointmentId',
      options: await _options(),
    );
    return _appointmentFrom(response.data!);
  }

  Future<AppointmentDraft?> latestAppointment() async {
    final all = await appointments();
    return all.isEmpty ? null : all.first;
  }

  AppointmentDraft _appointmentFrom(Map<String, dynamic> data) {
    final attendance = data['attendanceQr'] as Map<String, dynamic>?;
    final date = DateTime.parse(data['date'] as String);
    final clinic = ClinicOption(
      id: data['clinicId'] as String,
      name: data['clinicName'] as String,
      phone: '',
      address: data['clinicAddress'] as String,
      city: '', state: '', postcode: '',
      specialities: [data['appointmentType'] as String],
      description: null,
      operatingHours: '',
    );
    final slot = AppointmentSlotOption(
      id: data['slotId'] as String? ?? 'walk-in-${data['appointmentId']}',
      clinicId: data['clinicId'] as String,
      doctorId: data['doctorId'] as String?,
      date: date,
      startTime: data['startTime'] as String,
      endTime: data['endTime'] as String,
      doctorName: data['doctorName'] as String,
      appointmentType: data['appointmentType'] as String,
      remainingCapacity: 0,
    );
    return AppointmentDraft(
      doctor: DoctorOption(name: data['doctorName'] as String, specialty: data['appointmentType'] as String,
        yearsExperience: 0, matchPercent: 0, distanceKm: 0, fee: 0, registrationNumber: ''),
      dateLabel: appointmentDateLabel(date), timeLabel: appointmentTimeLabel(data['startTime'] as String),
      reason: data['visitReason'] as String, reference: data['reference'] as String,
      appointmentId: data['appointmentId'] as String, status: data['status'] as String,
      attendanceQrPayload: attendance?['payload'] as String?,
      attendancePatientName: attendance?['patientName'] as String?,
      attendanceClinicName: attendance?['clinicName'] as String?,
      attendanceHash: attendance?['verificationHash'] as String?,
      attendanceQrState: attendance?['state'] as String? ?? 'UNAVAILABLE',
      attendanceQrMessage: attendance?['message'] as String? ?? 'Attendance QR is unavailable.',
      attendanceValidFrom: DateTime.tryParse(attendance?['validFrom'] as String? ?? ''),
      attendanceValidUntil: DateTime.tryParse(attendance?['validUntil'] as String? ?? ''),
      checkedInAt: DateTime.tryParse(attendance?['checkedInAt'] as String? ?? ''),
      decisionMessage: data['decisionMessage'] as String?, clinic: clinic, slot: slot,
      upcoming: data['upcoming'] as bool? ?? true,
    );
  }

  Future<void> cancel(String appointmentId) async {
    await _dio.patch<void>(
      '/api/v1/patient-booking/appointments/$appointmentId/cancel',
      options: await _options(),
    );
  }

  Future<AppointmentDraft> reschedule({
    required String appointmentId,
    required String slotId,
  }) async {
    final response = await _dio.patch<Map<String, dynamic>>(
      '/api/v1/patient-booking/appointments/$appointmentId/reschedule',
      data: {'slotId': slotId},
      options: await _options(),
    );
    return _appointmentFrom(response.data!);
  }

  Future<Options> _options() async {
    final provider = _tokenProvider;
    final token = provider == null
        ? await (_firebaseAuth ?? FirebaseAuth.instance)
            .currentUser
            ?.getIdToken()
        : await provider();
    if (token == null) throw StateError('No Firebase session is available.');
    return Options(headers: {'Authorization': 'Bearer $token'});
  }
}

const _months = [
  'Jan',
  'Feb',
  'Mar',
  'Apr',
  'May',
  'Jun',
  'Jul',
  'Aug',
  'Sep',
  'Oct',
  'Nov',
  'Dec'
];
const _weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

String appointmentDateLabel(DateTime date) =>
    '${_weekdays[date.weekday - 1]}, ${date.day} ${_months[date.month - 1]}';

/// Shows a server time in Malaysia time (UTC+8, no daylight saving), whatever
/// time zone the phone is set to.
String clinicTimeLabel(DateTime instant) {
  final local = instant.toUtc().add(const Duration(hours: 8));
  return appointmentTimeLabel(
      '${local.hour}:${local.minute.toString().padLeft(2, '0')}');
}

String appointmentTimeLabel(String value) {
  final parts = value.split(':');
  final hour = int.parse(parts[0]);
  final minute = parts[1];
  final displayHour = hour % 12 == 0 ? 12 : hour % 12;
  return '$displayHour:$minute ${hour < 12 ? 'AM' : 'PM'}';
}
