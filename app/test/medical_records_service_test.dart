import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:file_picker/file_picker.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/features/records/data/medical_records_service.dart';

void main() {
  test('report upload has time to persist before background OCR', () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost'));
    RequestOptions? capturedRequest;
    dio.interceptors.add(InterceptorsWrapper(
      onRequest: (options, handler) {
        capturedRequest = options;
        handler.reject(DioException(requestOptions: options));
      },
    ));
    final service = MedicalRecordsService(
      dio: dio,
      tokenProvider: () async => 'test-token',
    );

    await expectLater(
      service.upload(
        file: PlatformFile(
          name: 'report.png',
          size: 3,
          bytes: Uint8List.fromList(const [1, 2, 3]),
        ),
      ),
      throwsA(isA<DioException>()),
    );

    expect(capturedRequest?.receiveTimeout, const Duration(minutes: 2));
  });

  test('timeout errors are not mislabeled as backend connection failures', () {
    final request = RequestOptions(path: '/api/v1/records');
    final error = DioException(
      requestOptions: request,
      type: DioExceptionType.receiveTimeout,
    );

    expect(apiError(error), contains('taking longer than expected'));
  });
}
