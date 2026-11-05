import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/core/widgets/foreground_alert.dart';

Future<ForegroundAlertController> _pump(WidgetTester tester) async {
  final controller = ForegroundAlertController();
  addTearDown(controller.dispose);
  await tester.pumpWidget(MaterialApp(
    builder: (context, child) =>
        ForegroundAlertHost(controller: controller, child: child!),
    home: Scaffold(
      body: Center(
        child: TextButton(onPressed: () {}, child: const Text('Under')),
      ),
    ),
  ));
  return controller;
}

void main() {
  testWidgets('an alert appears at the top and leaves by itself',
      (tester) async {
    final controller = await _pump(tester);

    controller.show(ForegroundAlert(
      title: 'Appointment not approved',
      body: 'The clinic could not accept this time.',
    ));
    await tester.pumpAndSettle();

    final top = tester.getTopLeft(find.text('Appointment not approved')).dy;
    expect(top, lessThan(tester.view.physicalSize.height / 4));
    expect(find.text('View'), findsNothing);

    await tester.pump(const Duration(seconds: 8));
    await tester.pumpAndSettle();
    expect(find.text('Appointment not approved'), findsNothing);
  });

  testWidgets('tapping an alert opens it and clears it', (tester) async {
    final controller = await _pump(tester);
    var opened = 0;

    controller.show(ForegroundAlert(
      title: 'Appointment approved',
      body: 'See you soon.',
      onView: () => opened++,
    ));
    await tester.pumpAndSettle();
    await tester.tap(find.text('View'));
    await tester.pumpAndSettle();

    expect(opened, 1);
    expect(find.text('Appointment approved'), findsNothing);
  });

  testWidgets('a new alert replaces the old one and gets its full time',
      (tester) async {
    final controller = await _pump(tester);

    controller.show(ForegroundAlert(title: 'First', body: ''));
    await tester.pumpAndSettle();
    await tester.pump(const Duration(seconds: 7));
    controller.show(ForegroundAlert(title: 'Second', body: ''));
    await tester.pumpAndSettle();
    expect(find.text('First'), findsNothing);

    await tester.pump(const Duration(seconds: 5));
    expect(find.text('Second'), findsOneWidget);
    await tester.pump(const Duration(seconds: 3));
    await tester.pumpAndSettle();
    expect(find.text('Second'), findsNothing);
  });

  testWidgets('swiping up dismisses the alert', (tester) async {
    final controller = await _pump(tester);

    controller.show(ForegroundAlert(title: 'Swipe me', body: ''));
    await tester.pumpAndSettle();
    await tester.fling(find.text('Swipe me'), const Offset(0, -300), 1000);
    await tester.pumpAndSettle();

    expect(controller.value, isNull);
  });

  testWidgets('the screen underneath stays usable with no alert',
      (tester) async {
    await _pump(tester);

    await tester.tap(find.text('Under'));
    await tester.pump();

    expect(tester.takeException(), isNull);
  });
}
