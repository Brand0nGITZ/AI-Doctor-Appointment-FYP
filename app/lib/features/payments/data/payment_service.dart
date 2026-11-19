import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';

class PaymentService {
  PaymentService({
    Dio? dio,
    Future<String> Function()? tokenProvider,
  })  : _dio = dio ?? createApiClient(),
        _tokenProvider = tokenProvider;

  final Dio _dio;
  final Future<String> Function()? _tokenProvider;

  Future<List<Invoice>> invoices() async {
    final response = await _dio.get<List<dynamic>>(
      '/api/v1/payments/invoices',
      options: await _options(),
    );
    return (response.data ?? const [])
        .map((value) => Invoice.fromJson(value as Map<String, dynamic>))
        .toList();
  }

  Future<Invoice> invoice(String id) async {
    final response = await _dio.get<Map<String, dynamic>>(
      '/api/v1/payments/invoices/$id',
      options: await _options(),
    );
    return Invoice.fromJson(response.data!);
  }

  /// Asks the treating doctor for this paid visit's medical report (CLI-142).
  Future<Invoice> requestMedicalReport(String invoiceId) async {
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/v1/payments/invoices/$invoiceId/medical-report-request',
      options: await _options(),
    );
    return Invoice.fromJson(response.data!);
  }

  /// Returns the Stripe Checkout URL. The invoice only becomes paid when
  /// Stripe confirms the payment to the backend, never from the app.
  Future<Uri> startCheckout(String invoiceId) async {
    final response = await _dio.post<Map<String, dynamic>>(
      '/api/v1/payments/invoices/$invoiceId/checkout',
      options: await _options(),
    );
    return Uri.parse(response.data!['checkoutUrl'] as String);
  }

  /// The backend only returns these PDFs once the invoice is paid and the
  /// doctor has written the medical report.
  Future<Uint8List> insuranceClaim(String invoiceId) =>
      _pdf('/api/v1/payments/invoices/$invoiceId/insurance-claim');

  Future<Uint8List> medicalReport(String invoiceId) =>
      _pdf('/api/v1/payments/invoices/$invoiceId/medical-report');

  Future<Uint8List> _pdf(String path) async {
    final response = await _dio.get<List<int>>(
      path,
      options: (await _options()).copyWith(responseType: ResponseType.bytes),
    );
    return Uint8List.fromList(response.data!);
  }

  Future<Options> _options() async {
    final provider = _tokenProvider;
    final token = provider != null
        ? await provider()
        : await FirebaseAuth.instance.currentUser?.getIdToken();
    if (token == null || token.isEmpty) {
      throw StateError('Sign in again to view your bills.');
    }
    return Options(headers: {'Authorization': 'Bearer $token'});
  }
}
