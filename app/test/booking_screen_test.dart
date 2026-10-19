import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/booking/presentation/booking_screen.dart';

class _BookingServiceStub extends BookingService {
  _BookingServiceStub({this.result = const []})
      : super(dio: Dio(), tokenProvider: () async => 'test-token');

  final List<ClinicOption> result;
  int? requestedTriageSessionId;

  @override
  Future<List<ClinicOption>> clinics({int? triageSessionId}) async {
    requestedTriageSessionId = triageSessionId;
    return result;
  }
}

ClinicOption _clinic(String name, {String? recommendedFor}) => ClinicOption(
      id: name,
      name: name,
      phone: '+60120000000',
      address: 'Address',
      city: 'Kuala Lumpur',
      state: 'Kuala Lumpur',
      postcode: '50000',
      specialities: const ['Dermatology'],
      description: null,
      operatingHours: 'Mon-Fri',
      nextAvailableDate: DateTime(2026, 11, 2),
      nextAvailableTime: '09:00:00',
      availableSlotCount: 2,
      recommendedFor: recommendedFor,
    );

void main() {
  testWidgets('back from a top-level booking route returns home', (tester) async {
    final router = GoRouter(
      initialLocation: '/book',
      routes: [
        GoRoute(
          path: '/home',
          builder: (context, state) => const Scaffold(body: Text('Home screen')),
        ),
        GoRoute(
          path: '/book',
          builder: (context, state) =>
              BookingScreen(service: _BookingServiceStub()),
        ),
      ],
    );
    addTearDown(router.dispose);

    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();

    await tester.tap(find.byIcon(Icons.arrow_back_ios_new_rounded));
    await tester.pumpAndSettle();

    expect(find.text('Home screen'), findsOneWidget);
  });

  testWidgets('booking from a triage result lists matched clinics first',
      (tester) async {
    final service = _BookingServiceStub(result: [
      _clinic('Skin Clinic', recommendedFor: 'Dermatology'),
      _clinic('Town Clinic'),
    ]);

    await tester.pumpWidget(MaterialApp(
      home: BookingScreen(service: service, triageSessionId: 42),
    ));
    await tester.pumpAndSettle();

    expect(service.requestedTriageSessionId, 42);
    expect(
        find.text(
            'Clinics offering Dermatology, matched to your symptom assessment, are listed first.'),
        findsOneWidget);
    expect(find.text('Skin Clinic • Recommended'), findsOneWidget);
    expect(find.text('Town Clinic'), findsOneWidget);
  });
}
