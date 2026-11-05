import 'package:dio/dio.dart';
import 'package:file_picker/file_picker.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';

class MedicalRecordsService {
  MedicalRecordsService({
    Dio? dio,
    FirebaseAuth? auth,
    Future<String?> Function()? tokenProvider,
  })  : _dio = dio ?? createApiClient(),
        _auth = auth,
        _tokenProvider = tokenProvider;

  final Dio _dio;
  final FirebaseAuth? _auth;
  final Future<String?> Function()? _tokenProvider;

  Future<Options> _options({Duration? receiveTimeout}) async {
    final token = await (_tokenProvider?.call() ??
        (_auth ?? FirebaseAuth.instance).currentUser?.getIdToken());
    if (token == null) throw StateError('Sign in before accessing records.');
    return Options(
      headers: {'Authorization': 'Bearer $token'},
      receiveTimeout: receiveTimeout,
    );
  }

  Future<List<MedicalRecord>> list() async {
    final response = await _dio.get<List<dynamic>>('/api/v1/records',
        options: await _options());
    return (response.data ?? const [])
        .cast<Map<String, dynamic>>()
        .map(MedicalRecord.fromJson)
        .toList();
  }

  Future<MedicalRecord> get(String id) async {
    final response = await _dio.get<Map<String, dynamic>>('/api/v1/records/$id',
        options: await _options());
    return MedicalRecord.fromJson(response.data!);
  }

  Future<MedicalRecord> upload({
    required PlatformFile file,
  }) async {
    if (file.bytes == null) {
      throw StateError('The selected file could not be read.');
    }
    final form = FormData.fromMap({
      'file': MultipartFile.fromBytes(file.bytes!, filename: file.name),
      'consentToProcess': true,
    });
    final response = await _dio.post<Map<String, dynamic>>('/api/v1/records',
        data: form,
        options: await _options(receiveTimeout: const Duration(minutes: 2)));
    return MedicalRecord.fromJson(response.data!);
  }

  Future<void> delete(String id) async {
    if (id.isEmpty) return;
    await _dio.delete<void>('/api/v1/records/$id', options: await _options());
  }
}
