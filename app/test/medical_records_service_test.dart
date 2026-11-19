import 'dart:convert';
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
        pages: [
          PlatformFile(
            name: 'report.png',
            size: 3,
            bytes: Uint8List.fromList(const [1, 2, 3]),
          ),
        ],
      ),
      throwsA(isA<DioException>()),
    );

    expect(capturedRequest?.receiveTimeout, const Duration(minutes: 2));
    final form = capturedRequest?.data as FormData;
    expect(form.files.map((entry) => entry.key), ['file']);
  });

  test('several page photos are sent together, in order, as one report',
      () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost'));
    RequestOptions? capturedRequest;
    dio.interceptors.add(InterceptorsWrapper(
      onRequest: (options, handler) {
        capturedRequest = options;
        handler.reject(DioException(requestOptions: options));
      },
    ));
    final service =
        MedicalRecordsService(dio: dio, tokenProvider: () async => 'token');
    PlatformFile page(String name) =>
        PlatformFile(name: name, size: 1, bytes: Uint8List.fromList(const [1]));

    await expectLater(
      service.upload(pages: [page('p1.jpg'), page('p2.jpg'), page('p3.jpg')]),
      throwsA(isA<DioException>()),
    );

    final form = capturedRequest?.data as FormData;
    expect(form.files.map((entry) => entry.key), ['files', 'files', 'files']);
    expect(form.files.map((entry) => entry.value.filename),
        ['p1.jpg', 'p2.jpg', 'p3.jpg']);
    expect(capturedRequest?.receiveTimeout, const Duration(minutes: 3));
  });

  test('timeout errors are not mislabeled as backend connection failures', () {
    final request = RequestOptions(path: '/api/v1/records');
    final error = DioException(
      requestOptions: request,
      type: DioExceptionType.receiveTimeout,
    );

    expect(apiError(error), contains('taking longer than expected'));
  });

  test('a refused PDF download shows the backend message', () {
    final request =
        RequestOptions(path: '/api/v1/payments/invoices/a/insurance-claim');
    final error = DioException(
      requestOptions: request,
      response: Response(
        requestOptions: request,
        statusCode: 409,
        data: utf8.encode(
            '{"message":"Insurance claims are for bills of RM 100 or more."}'),
      ),
    );

    expect(
        apiError(error), 'Insurance claims are for bills of RM 100 or more.');
  });

  test('manual OCR corrections are sent to the value review endpoint',
      () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost'));
    RequestOptions? capturedRequest;
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      capturedRequest = options;
      handler.resolve(Response(
        requestOptions: options,
        statusCode: 200,
        data: {
          'id': 'report-id',
          'title': 'Full blood count',
          'provider': 'Demo clinic',
          'reportDate': '2026-11-05',
          'originalFilename': 'report.png',
          'fileSize': 100,
          'category': 'Lab results',
          'status': 'READY',
          'extractedData':
              '{"values":[{"name":"Haemoglobin","value":"13.1","confidence":72,"manuallyEdited":true}]}',
        },
      ));
    }));
    final service = MedicalRecordsService(
        dio: dio, tokenProvider: () async => 'test-token');

    final record =
        await service.updateValues('report-id', {'Haemoglobin': '13.1'});

    expect(capturedRequest?.path, '/api/v1/records/report-id/values');
    expect(capturedRequest?.data['values'].first['value'], '13.1');
    expect(record.extractedValues.single.manuallyEdited, isTrue);
  });

  test('deleting an already removed report still refreshes the local list',
      () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost'));
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      handler.reject(DioException(
        requestOptions: options,
        response: Response(requestOptions: options, statusCode: 404),
        type: DioExceptionType.badResponse,
      ));
    }));
    final service = MedicalRecordsService(
        dio: dio, tokenProvider: () async => 'test-token');
    final previousRevision = MedicalRecordsService.revision.value;

    await service.delete('already-deleted');

    expect(MedicalRecordsService.revision.value, previousRevision + 1);
    expect(MedicalRecordsService.isRemoved('already-deleted'), isTrue);
  });

  test('a list response cannot bring a deleted report back', () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost'));
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      if (options.method == 'DELETE') {
        handler.resolve(Response(requestOptions: options, statusCode: 204));
        return;
      }
      handler.resolve(Response(requestOptions: options, statusCode: 200, data: [
        {'id': 'deleted-report', 'status': 'READY'},
        {'id': 'kept-report', 'status': 'READY'},
      ]));
    }));
    final service = MedicalRecordsService(
        dio: dio, tokenProvider: () async => 'test-token');

    await service.delete('deleted-report');

    expect((await service.list()).map((record) => record.id), ['kept-report']);
  });

  test('a report whose deletion failed stays visible and reports the error',
      () async {
    final dio = Dio(BaseOptions(baseUrl: 'http://localhost'));
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      handler.reject(DioException(
        requestOptions: options,
        response: Response(requestOptions: options, statusCode: 502),
        type: DioExceptionType.badResponse,
      ));
    }));
    final service = MedicalRecordsService(
        dio: dio, tokenProvider: () async => 'test-token');

    await expectLater(
        service.delete('kept-report'), throwsA(isA<DioException>()));

    expect(MedicalRecordsService.isRemoved('kept-report'), isFalse);
  });
}
