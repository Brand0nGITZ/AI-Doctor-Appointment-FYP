import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';
import 'package:patient_app/features/payments/presentation/payment_flow_screens.dart';
import 'package:patient_app/features/payments/presentation/payment_screen.dart';
import 'package:patient_app/features/payments/presentation/payment_support_screens.dart';

import 'support/fake_payment_service.dart';

Widget _app(Widget screen) =>
    MaterialApp(theme: AppTheme.lightTheme, home: screen);

class _FailsOnce extends FakePaymentService {
  _FailsOnce(super.all);

  bool _failed = false;

  @override
  Future<List<Invoice>> invoices() async {
    if (_failed) return super.invoices();
    _failed = true;
    throw Exception('offline');
  }
}

void main() {
  testWidgets('bills screen totals only unpaid invoices', (tester) async {
    final service = FakePaymentService([
      testInvoice(id: 'a', total: 59),
      testInvoice(id: 'b', number: 'INV-2', total: 20.5),
      testInvoice(id: 'c', number: 'INV-3', total: 100, paid: true),
    ]);

    await tester.pumpWidget(_app(PaymentScreen(service: service)));
    await tester.pumpAndSettle();

    expect(find.text('RM 79.50'), findsOneWidget);
    expect(find.text('2 unpaid bills'), findsOneWidget);
    expect(find.textContaining('INV-3'), findsNothing);
  });

  testWidgets('invoice shows server line items and total with no tax line',
      (tester) async {
    final service = FakePaymentService([testInvoice()]);

    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    expect(find.text('Consultation fee'), findsOneWidget);
    expect(find.text('Paracetamol 500 mg × 18'), findsOneWidget);
    expect(find.text('RM 59.00'), findsWidgets);
    expect(find.textContaining('tax'), findsNothing);
    expect(find.text('Pay RM 59.00'), findsOneWidget);
    expect(find.text('View insurance claim'), findsNothing);
  });

  testWidgets('invoice header shows the whole invoice number on a phone',
      (tester) async {
    await tester.binding.setSurfaceSize(const Size(411, 900));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final service = FakePaymentService([testInvoice()]);

    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    final header = tester.renderObject<RenderParagraph>(
        find.text('Invoice INV-20261103-ABC123'));
    expect(header.didExceedMaxLines, isFalse);
    expect(find.text('KL Family Clinic'), findsOneWidget);
  });

  testWidgets('paid invoice has no pay button', (tester) async {
    final service = FakePaymentService([testInvoice(paid: true, total: 120)]);

    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    expect(find.textContaining('Pay RM'), findsNothing);
    expect(find.textContaining('Paid online'), findsOneWidget);
    expect(find.text('View medical report'), findsOneWidget);
    expect(find.text('View insurance claim'), findsOneWidget);
  });

  testWidgets('paid invoice waits for the doctor medical report',
      (tester) async {
    final service = FakePaymentService(
        [testInvoice(paid: true, total: 120, reportReady: false)]);

    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    expect(find.text('View medical report'), findsNothing);
    expect(find.text('View insurance claim'), findsNothing);
    expect(find.text('Request medical report'), findsOneWidget);
  });

  testWidgets('patient asks the doctor for the report after confirming',
      (tester) async {
    final service = FakePaymentService(
        [testInvoice(paid: true, total: 120, reportReady: false)]);
    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Request medical report'));
    await tester.pumpAndSettle();
    expect(
        find.text(
            'Ask Dr. Lee to write your medical report? They have 7 days.'),
        findsOneWidget);
    await tester.tap(find.text('Send request'));
    await tester.pumpAndSettle();

    expect(service.reportRequests, 1);
    expect(find.text('Request sent to Dr. Lee.'), findsOneWidget);
    expect(find.text('Request medical report'), findsNothing);
    expect(
        find.textContaining('Report requested on 19 Nov 2026'), findsOneWidget);
    expect(find.textContaining('due by 26 Nov 2026'), findsOneWidget);
  });

  testWidgets('overdue request asks the patient to call the clinic',
      (tester) async {
    final service = FakePaymentService([
      testInvoice(
          paid: true,
          total: 120,
          reportReady: false,
          reportRequestedAt: '2026-01-01T02:00:00Z',
          reportDueAt: '2026-01-15T02:00:00Z')
    ]);
    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    expect(
        find.text("Your doctor hasn't written the report by 15 Jan 2026. "
            'Please contact the clinic at 03-1234 5678.'),
        findsOneWidget);
  });

  testWidgets('no request goes to a doctor who has left', (tester) async {
    final service = FakePaymentService([
      testInvoice(
          paid: true, total: 120, reportReady: false, doctorActive: false)
    ]);
    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    expect(find.text('Request medical report'), findsNothing);
    expect(find.textContaining('Please contact the clinic for this report'),
        findsOneWidget);
  });

  testWidgets('bills under RM 100 grey out the claim and cannot request',
      (tester) async {
    final service = FakePaymentService([
      testInvoice(id: 'a', paid: true, total: 99.9, reportReady: false),
      testInvoice(id: 'b', paid: true, total: 59),
    ]);
    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'a', service: service)));
    await tester.pumpAndSettle();
    expect(find.text('Request medical report'), findsNothing);
    expect(find.text('Insurance claims are for bills of RM 100 or more.'),
        findsOneWidget);

    await tester.pumpWidget(_app(InvoiceDetailsScreen(
        key: const ValueKey('b'), invoiceId: 'b', service: service)));
    await tester.pumpAndSettle();
    expect(find.text('View medical report'), findsOneWidget);
    final claim = tester.widget<OutlinedButton>(find.ancestor(
        of: find.text('View insurance claim'),
        matching: find.byType(OutlinedButton)));
    expect(claim.onPressed, isNull);
  });

  test('doctor names in capitals read naturally', () {
    expect(doctorDisplayName('SIAH MENG HOH'), 'Dr Siah Meng Hoh');
    expect(doctorDisplayName('Dr. Aisha Rahman'), 'Dr. Aisha Rahman');
  });

  testWidgets('bills screen loads again after Try again', (tester) async {
    final service = _FailsOnce([testInvoice(total: 59)]);

    await tester.pumpWidget(_app(PaymentScreen(service: service)));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Try again'));
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.text('Try again'), findsNothing);
  });

  testWidgets('claim screen offers another try when it cannot load',
      (tester) async {
    final invoice = testInvoice(paid: true);
    final service = FakePaymentService([invoice])..claimFails = true;

    await tester.pumpWidget(_app(InvoiceDocumentScreen(
        invoice: invoice,
        document: InvoiceDocument.insuranceClaim,
        service: service)));
    await tester.pumpAndSettle();

    expect(find.text('Insurance claim'), findsOneWidget);
    expect(find.text('Try again'), findsOneWidget);
    expect(find.text('Save a copy'), findsNothing);
  });

  testWidgets('medical report opens on its own screen', (tester) async {
    final invoice = testInvoice(paid: true);
    final service = FakePaymentService([invoice])..claimFails = true;

    await tester.pumpWidget(_app(InvoiceDocumentScreen(
        invoice: invoice,
        document: InvoiceDocument.medicalReport,
        service: service)));
    await tester.pumpAndSettle();

    expect(find.text('Medical report'), findsOneWidget);
    expect(find.text('Try again'), findsOneWidget);
    expect(find.text('Save a copy'), findsNothing);
  });

  testWidgets('confirm screen switches to receipt once backend reports paid',
      (tester) async {
    final service = FakePaymentService([testInvoice()]);

    await tester.pumpWidget(
        _app(PaymentConfirmScreen(invoiceId: 'inv-1', service: service)));
    await tester.pump();
    expect(find.text('Confirming payment…'), findsOneWidget);

    service.all = [testInvoice(paid: true)];
    await tester.pump(const Duration(seconds: 2));
    await tester.pump();

    expect(find.text('Payment successful'), findsOneWidget);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets('history groups payments by month, newest first', (tester) async {
    final service = FakePaymentService([
      testInvoice(
        id: 'a',
        number: 'INV-OCT',
        paid: true,
        paidAt: '2026-10-20T08:00:00Z',
      ),
      testInvoice(id: 'b', number: 'INV-NOV-1', paid: true),
      testInvoice(id: 'c', number: 'INV-NOV-2', paid: true),
    ]);

    await tester.pumpWidget(_app(PaymentHistoryScreen(service: service)));
    await tester.pumpAndSettle();

    expect(find.text('November 2026'), findsOneWidget);
    expect(find.text('RM 118.00'), findsOneWidget);
    expect(find.text('October 2026'), findsOneWidget);
    expect(
      tester.getTopLeft(find.text('November 2026')).dy,
      lessThan(tester.getTopLeft(find.text('October 2026')).dy),
    );
  });

  testWidgets('history explains when nothing has been paid', (tester) async {
    await tester.pumpWidget(
        _app(PaymentHistoryScreen(service: FakePaymentService([]))));
    await tester.pumpAndSettle();

    expect(find.text('No payments yet'), findsOneWidget);
  });

  testWidgets('bills back arrow goes home when nothing is behind it',
      (tester) async {
    final router = GoRouter(
      initialLocation: '/payments',
      routes: [
        GoRoute(
          path: '/home',
          builder: (context, state) => const Text('Home page'),
        ),
        GoRoute(
          path: '/payments',
          builder: (context, state) =>
              PaymentScreen(service: FakePaymentService([])),
        ),
      ],
    );

    await tester.pumpWidget(
      MaterialApp.router(theme: AppTheme.lightTheme, routerConfig: router),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byIcon(Icons.arrow_back_rounded));
    await tester.pumpAndSettle();

    expect(find.text('Home page'), findsOneWidget);
  });

  testWidgets('history lists only paid invoices', (tester) async {
    final service = FakePaymentService([
      testInvoice(id: 'a', number: 'INV-UNPAID'),
      testInvoice(id: 'b', number: 'INV-PAID', paid: true),
    ]);

    await tester.pumpWidget(_app(PaymentHistoryScreen(service: service)));
    await tester.pumpAndSettle();

    expect(find.textContaining('INV-PAID'), findsOneWidget);
    expect(find.textContaining('INV-UNPAID'), findsNothing);
    expect(find.text('1 completed clinic payment'), findsOneWidget);
  });
}
