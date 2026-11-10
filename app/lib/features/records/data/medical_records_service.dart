import 'package:dio/dio.dart';
import 'package:file_picker/file_picker.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:flutter/foundation.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';

class MedicalRecordsService {
  static final ValueNotifier<int> revision = ValueNotifier<int>(0);

  /// Reports removed in this session. A list response that started before the
  /// deletion finished must not bring their cards back.
  static final Set<String> _removedIds = {};

  static bool isRemoved(String id) => _removedIds.contains(id);

  static bool isNotFound(Object error) =>
      error is DioException && error.response?.statusCode == 404;

  /// Clears a report the server no longer has from every open records list.
  static void markRemoved(String id) {
    _removedIds.add(id);
    revision.value++;
  }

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
        .where((record) => !isRemoved(record.id))
        .toList();
  }

  Future<MedicalRecord> get(String id) async {
    final response = await _dio.get<Map<String, dynamic>>('/api/v1/records/$id',
        options: await _options());
    return MedicalRecord.fromJson(response.data!);
  }

  /// Uploads one report: a single PDF or photo, or several photos of its pages
  /// in order, which the backend combines into one PDF before reading it.
  Future<MedicalRecord> upload({
    required List<PlatformFile> pages,
  }) async {
    if (pages.isEmpty || pages.any((page) => page.bytes == null)) {
      throw StateError('The selected file could not be read.');
    }
    final parts = [
      for (final page in pages)
        MultipartFile.fromBytes(page.bytes!, filename: page.name),
    ];
    final form = FormData();
    if (parts.length == 1) {
      form.files.add(MapEntry('file', parts.single));
    } else {
      for (final part in parts) {
        form.files.add(MapEntry('files', part));
      }
    }
    form.fields.add(const MapEntry('consentToProcess', 'true'));
    final response = await _dio.post<Map<String, dynamic>>('/api/v1/records',
        data: form,
        options: await _options(
            receiveTimeout: Duration(minutes: pages.length > 1 ? 3 : 2)));
    revision.value++;
    return MedicalRecord.fromJson(response.data!);
  }

  Future<MedicalRecord> updateValues(
      String id, Map<String, String> values) async {
    final response = await _dio.patch<Map<String, dynamic>>(
      '/api/v1/records/$id/values',
      data: {
        'values': values.entries
            .map((entry) => {'name': entry.key, 'value': entry.value})
            .toList(),
      },
      options: await _options(),
    );
    revision.value++;
    return MedicalRecord.fromJson(response.data!);
  }

  Future<void> delete(String id) async {
    if (id.isEmpty) return;
    _removedIds.add(id);
    try {
      await _dio.delete<void>('/api/v1/records/$id', options: await _options());
    } catch (error) {
      // A stale local card for an already-deleted report is still safe to clear.
      if (!isNotFound(error)) {
        _removedIds.remove(id);
        rethrow;
      }
    } finally {
      revision.value++;
    }
  }
}
