import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/features/payments/presentation/payment_flow_screens.dart';
import 'package:patient_app/features/payments/presentation/payment_screen.dart';
import 'package:patient_app/features/payments/presentation/payment_support_screens.dart';

import 'support/fake_payment_service.dart';

Widget _app(Widget screen) =>
    MaterialApp(theme: AppTheme.lightTheme, home: screen);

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
  });

  testWidgets('paid invoice has no pay button', (tester) async {
    final service = FakePaymentService([testInvoice(paid: true)]);

    await tester.pumpWidget(
        _app(InvoiceDetailsScreen(invoiceId: 'inv-1', service: service)));
    await tester.pumpAndSettle();

    expect(find.textContaining('Pay RM'), findsNothing);
    expect(find.textContaining('Paid online'), findsOneWidget);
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
