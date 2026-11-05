import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:patient_app/core/services/api_client.dart';

class MedicationDose {
  const MedicationDose({
    required this.id,
    required this.medicationName,
    required this.instruction,
    required this.doctorName,
    required this.timeLabel,
    required this.status,
    required this.doseNumber,
    required this.totalDoses,
  });

  final String id;
  final String medicationName;
  final String instruction;
  final String doctorName;
  final String timeLabel;
  final String status;
  final int doseNumber;
  final int totalDoses;

  bool get isDue => status == 'DUE';
  bool get isTaken => status == 'TAKEN';
  bool get isMissed => status == 'MISSED';

  factory MedicationDose.fromJson(Map<String, dynamic> json) => MedicationDose(
        id: '${json['id']}',
        medicationName: '${json['medicationName']}',
        instruction: '${json['instruction']}',
        doctorName: '${json['doctorName']}',
        timeLabel: '${json['timeLabel']}',
        status: '${json['status']}',
        doseNumber: json['doseNumber'] as int,
        totalDoses: json['totalDoses'] as int,
      );
}

/// A medicine with no set time, such as "1 tablet when required".
class AsNeededMedicine {
  const AsNeededMedicine({
    required this.medicationName,
    required this.dosage,
    required this.doctorName,
  });

  final String medicationName;
  final String dosage;
  final String doctorName;

  factory AsNeededMedicine.fromJson(Map<String, dynamic> json) =>
      AsNeededMedicine(
        medicationName: '${json['medicationName']}',
        dosage: '${json['dosage']}',
        doctorName: '${json['doctorName']}',
      );
}

class MedicationSchedule {
  const MedicationSchedule({
    required this.doses,
    required this.asNeeded,
    required this.nextDoseLabel,
    this.nextDoseMedicines = const [],
    required this.remindersEnabled,
  });

  final List<MedicationDose> doses;
  final List<AsNeededMedicine> asNeeded;
  final String? nextDoseLabel;
  final List<String> nextDoseMedicines;
  final bool remindersEnabled;

  List<MedicationDose> get due => doses.where((dose) => dose.isDue).toList();

  /// A course is active while it has anything left to show the patient.
  bool get active =>
      doses.isNotEmpty || asNeeded.isNotEmpty || nextDoseLabel != null;

  factory MedicationSchedule.fromJson(Map<String, dynamic> json) =>
      MedicationSchedule(
      doses: (json['doses'] as List<dynamic>)
          .map((dose) => MedicationDose.fromJson(dose as Map<String, dynamic>))
          .toList(),
      asNeeded: (json['asNeeded'] as List<dynamic>)
          .map((item) => AsNeededMedicine.fromJson(item as Map<String, dynamic>))
          .toList(),
      nextDoseLabel: json['nextDoseLabel'] as String?,
      nextDoseMedicines: (json['nextDoseMedicines'] as List<dynamic>)
          .map((name) => '$name')
          .toList(),
      remindersEnabled: json['remindersEnabled'] == true,
    );
}

class MedicationService {
  MedicationService({Dio? dio, Future<String> Function()? tokenProvider})
      : _dio = dio ?? createApiClient(),
        _tokenProvider = tokenProvider;

  final Dio _dio;
  final Future<String> Function()? _tokenProvider;

  Future<MedicationSchedule> today() async {
    final response = await _dio.get<Map<String, dynamic>>(
        '/api/v1/patient-medications/today',
        options: await _options());
    return MedicationSchedule.fromJson(response.data!);
  }

  Future<MedicationSchedule> markTaken(String doseId) async {
    final response = await _dio.post<Map<String, dynamic>>(
        '/api/v1/patient-medications/doses/$doseId/taken',
        options: await _options());
    return MedicationSchedule.fromJson(response.data!);
  }

  Future<MedicationSchedule> snooze() async {
    final response = await _dio.post<Map<String, dynamic>>(
        '/api/v1/patient-medications/snooze',
        options: await _options());
    return MedicationSchedule.fromJson(response.data!);
  }

  Future<bool> setReminders(bool enabled) async {
    final response = await _dio.put<Map<String, dynamic>>(
        '/api/v1/notifications/preferences',
        data: {'medicationReminders': enabled},
        options: await _options());
    return response.data?['medicationReminders'] == true;
  }

  Future<Options> _options() async {
    final provider = _tokenProvider;
    final token = provider == null
        ? await FirebaseAuth.instance.currentUser?.getIdToken()
        : await provider();
    if (token == null) throw StateError('No Firebase session is available.');
    return Options(headers: {'Authorization': 'Bearer $token'});
  }
}
