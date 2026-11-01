import 'package:dio/dio.dart';
import 'package:file_picker/file_picker.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';

class MedicalRecordsService {
  MedicalRecordsService({Dio? dio, FirebaseAuth? auth})
      : _dio = dio ?? createApiClient(),
        _auth = auth;

  final Dio _dio;
  final FirebaseAuth? _auth;

  Future<Options> _options() async {
    final token =
        await (_auth ?? FirebaseAuth.instance).currentUser?.getIdToken();
    if (token == null) throw StateError('Sign in before accessing records.');
    return Options(headers: {'Authorization': 'Bearer $token'});
  }

  Future<List<MedicalRecord>> list() async {
    final response = await _dio.get<List<dynamic>>('/api/v1/records',
        options: await _options());
    return (response.data ?? const [])
        .cast<Map<String, dynamic>>()
        .map(MedicalRecord.fromJson)
        .toList();
  }

  Future<MedicalRecord> upload({
    required PlatformFile file,
    required String title,
    required String provider,
    required DateTime reportDate,
    required String category,
  }) async {
    if (file.bytes == null) {
      throw StateError('The selected file could not be read.');
    }
    final form = FormData.fromMap({
      'file': MultipartFile.fromBytes(file.bytes!, filename: file.name),
      'title': title,
      'provider': provider,
      'reportDate': _isoDate(reportDate),
      'category': category,
      'consentToProcess': true,
    });
    final response = await _dio.post<Map<String, dynamic>>('/api/v1/records',
        data: form, options: await _options());
    return MedicalRecord.fromJson(response.data!);
  }

  Future<void> delete(String id) async {
    if (id.isEmpty) return;
    await _dio.delete<void>('/api/v1/records/$id', options: await _options());
  }

  static String _isoDate(DateTime value) =>
      '${value.year.toString().padLeft(4, '0')}-${value.month.toString().padLeft(2, '0')}-${value.day.toString().padLeft(2, '0')}';
}
