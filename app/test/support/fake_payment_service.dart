import 'dart:typed_data';

import 'package:patient_app/features/payments/data/payment_service.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';

Invoice testInvoice({
  String id = 'inv-1',
  String number = 'INV-20261103-ABC123',
  double total = 59,
  bool paid = false,
  bool reportReady = true,
  String paidAt = '2026-11-03T08:00:00Z',
  String? reportRequestedAt,
  String? reportDueAt,
  bool doctorActive = true,
}) =>
    Invoice.fromJson({
      'id': id,
      'invoiceNumber': number,
      'clinicName': 'KL Family Clinic',
      'patientName': 'Aisha Lim',
      'doctorName': 'Dr. Lee',
      'visitDate': '2026-11-03',
      'diagnosis': 'Viral fever',
      'lineItems': [
        {
          'description': 'Consultation fee',
          'detail': 'Dr. Lee',
          'quantity': 1,
          'unitPrice': 50.0,
          'lineTotal': 50.0,
        },
        {
          'description': 'Paracetamol 500 mg',
          'detail': '1 tablet twice daily',
          'quantity': 18,
          'unitPrice': 0.5,
          'lineTotal': 9.0,
        },
      ],
      'consultationFee': 50.0,
      'medicationSubtotal': 9.0,
      'totalAmount': total,
      'currency': 'MYR',
      'medicalReportReady': reportReady,
      'medicalReportRequestedAt': reportRequestedAt,
      'medicalReportDueAt': reportDueAt,
      'treatingDoctorActive': doctorActive,
      'clinicPhone': '03-1234 5678',
      'status': paid ? 'PAID' : 'UNPAID',
      'paymentMethod': paid ? 'STRIPE' : null,
      'paidAt': paid ? paidAt : null,
      'createdAt': '2026-11-03T07:00:00Z',
    });

class FakePaymentService implements PaymentService {
  FakePaymentService(this.all);

  List<Invoice> all;
  bool claimFails = false;

  @override
  Future<List<Invoice>> invoices() async => all;

  @override
  Future<Invoice> invoice(String id) async =>
      all.firstWhere((invoice) => invoice.id == id);

  @override
  Future<Uri> startCheckout(String invoiceId) async =>
      Uri.parse('https://checkout.stripe.com/c/pay/test');

  @override
  Future<Uint8List> insuranceClaim(String invoiceId) async {
    if (claimFails) throw StateError('claim unavailable');
    return Uint8List(0);
  }

  int reportRequests = 0;

  @override
  Future<Invoice> requestMedicalReport(String invoiceId) async {
    reportRequests++;
    final requested = testInvoice(
        id: invoiceId,
        total: all.firstWhere((item) => item.id == invoiceId).totalAmount,
        paid: true,
        reportReady: false,
        reportRequestedAt: '2026-11-19T02:00:00Z',
        reportDueAt: '2026-11-26T02:00:00Z');
    all = [for (final item in all) item.id == invoiceId ? requested : item];
    return requested;
  }

  @override
  Future<Uint8List> medicalReport(String invoiceId) async {
    if (claimFails) throw StateError('report unavailable');
    return Uint8List(0);
  }
}
