import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/features/records/presentation/records_screens.dart';

void main() {
  testWidgets('medical report back button falls back to records',
      (tester) async {
    final router = GoRouter(
      initialLocation: '/records/upload',
      routes: [
        GoRoute(
          path: '/records',
          builder: (context, state) =>
              const Scaffold(body: Text('Medical records list')),
        ),
        GoRoute(
          path: '/records/upload',
          builder: (context, state) => const UploadMedicalReportScreen(),
        ),
      ],
    );
    addTearDown(router.dispose);

    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();

    await tester.tap(find.byIcon(Icons.arrow_back_ios_new_rounded));
    await tester.pumpAndSettle();

    expect(find.text('Medical records list'), findsOneWidget);
  });
}
