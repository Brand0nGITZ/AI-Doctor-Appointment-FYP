import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/services/location_service.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/booking/presentation/booking_screen.dart';

import 'support/booking_fixtures.dart';

class _BookingServiceStub extends BookingService {
  _BookingServiceStub({this.result = const []})
      : super(dio: Dio(), tokenProvider: () async => 'test-token');

  final List<DoctorListing> result;
  int? requestedTriageSessionId;
  PatientLocation? requestedLocation;

  @override
  Future<List<DoctorListing>> doctors({
    int? triageSessionId,
    PatientLocation? location,
  }) async {
    requestedTriageSessionId = triageSessionId;
    requestedLocation = location;
    return result;
  }
}

DoctorListing _doctor(
  String name,
  String speciality, {
  String? recommendedFor,
  int slots = 2,
  String? qualification = 'MBBS',
  double? distanceKm,
}) =>
    DoctorListing(
      id: name,
      name: name,
      speciality: speciality,
      qualification: qualification,
      mmcVerified: qualification != null,
      clinic: testClinic,
      availableSlotCount: slots,
      nextAvailableDate: slots == 0 ? null : DateTime(2026, 11, 9),
      nextAvailableTime: slots == 0 ? null : '09:00:00',
      recommendedFor: recommendedFor,
      distanceKm: distanceKm,
    );

Future<PatientLocation?> _noLocation() async => null;

Future<void> _pump(WidgetTester tester, Widget child) async {
  tester.view.physicalSize = const Size(390, 1600);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(MaterialApp(home: child));
  await tester.pumpAndSettle();
}

Future<void> _chooseSpecialty(WidgetTester tester, String specialty) async {
  await tester.tap(find.byType(DropdownButtonFormField<String?>));
  await tester.pumpAndSettle();
  await tester.tap(find.text(specialty).last);
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('back from a top-level booking route returns home',
      (tester) async {
    final router = GoRouter(
      initialLocation: '/book',
      routes: [
        GoRoute(
          path: '/home',
          builder: (context, state) =>
              const Scaffold(body: Text('Home screen')),
        ),
        GoRoute(
          path: '/book',
          builder: (context, state) => BookingScreen(
              service: _BookingServiceStub(), locate: _noLocation),
        ),
      ],
    );
    addTearDown(router.dispose);

    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();

    await tester.tap(find.byIcon(Icons.arrow_back_rounded));
    await tester.pumpAndSettle();

    expect(find.text('Home screen'), findsOneWidget);
  });

  testWidgets('a triage booking lists every doctor with top matches first',
      (tester) async {
    final service = _BookingServiceStub(result: [
      _doctor('Dr. Skin', 'Dermatology', recommendedFor: 'Dermatology'),
      _doctor('Dr. Town', 'General Practice'),
    ]);

    await _pump(
        tester,
        BookingScreen(
            service: service, triageSessionId: 42, locate: _noLocation));

    expect(service.requestedTriageSessionId, 42);
    expect(
        find.text(
            'Top matches for Dermatology, from your symptom assessment, are listed first.'),
        findsOneWidget);
    expect(find.text('TOP MATCH • Dermatology'), findsOneWidget);
    expect(find.text('Dr. Skin'), findsOneWidget);
    expect(find.text('Dr. Town'), findsOneWidget);
    expect(find.text('MBBS'), findsNWidgets(2));
  });

  testWidgets('sends the patient location and shows address and distance',
      (tester) async {
    final service = _BookingServiceStub(result: [
      _doctor('Dr. Near', 'General Practice', distanceKm: 3.7),
      _doctor('Dr. Unknown', 'General Practice'),
    ]);

    await _pump(
        tester,
        BookingScreen(
          service: service,
          locate: () async => (latitude: 3.1478, longitude: 101.6953),
        ));

    expect(service.requestedLocation?.latitude, 3.1478);
    expect(service.requestedLocation?.longitude, 101.6953);
    expect(find.text('About 3.7 km away'), findsOneWidget);
    expect(find.textContaining('Turn on location'), findsNothing);
    expect(find.text(testClinic.fullAddress), findsNWidgets(2));
    expect(find.text('Directions'), findsNWidgets(2));
  });

  testWidgets('tapping the clinic address copies it', (tester) async {
    String? copied;
    tester.binding.defaultBinaryMessenger
        .setMockMethodCallHandler(SystemChannels.platform, (call) async {
      if (call.method == 'Clipboard.setData') {
        copied = (call.arguments as Map)['text'] as String;
      }
      return null;
    });
    addTearDown(() => tester.binding.defaultBinaryMessenger
        .setMockMethodCallHandler(SystemChannels.platform, null));
    final service =
        _BookingServiceStub(result: [_doctor('Dr. Town', 'General Practice')]);

    await _pump(tester, BookingScreen(service: service, locate: _noLocation));
    await tester.tap(find.text(testClinic.fullAddress));
    await tester.pump();

    expect(copied, testClinic.fullAddress);
    expect(find.text('Address copied'), findsOneWidget);
  });

  testWidgets('without location the list loads with no distances and says why',
      (tester) async {
    final service =
        _BookingServiceStub(result: [_doctor('Dr. Town', 'General Practice')]);

    await _pump(
        tester, BookingScreen(service: service, locate: () async => null));

    expect(service.requestedLocation, isNull);
    expect(find.text('Dr. Town'), findsOneWidget);
    expect(find.textContaining('km away'), findsNothing);
    expect(find.text('Turn on location to see how far each clinic is.'),
        findsOneWidget);
  });

  testWidgets('without triage it starts on general practitioners',
      (tester) async {
    final service = _BookingServiceStub(result: [
      _doctor('Dr. Skin', 'Dermatology'),
      _doctor('Dr. Town', 'General Practice'),
    ]);

    await _pump(tester, BookingScreen(service: service, locate: _noLocation));

    expect(find.text('Dr. Town'), findsOneWidget);
    expect(find.text('Dr. Skin'), findsNothing);
    expect(find.text('1 doctor'), findsOneWidget);
  });

  testWidgets('the specialty dropdown filters the doctors', (tester) async {
    final service = _BookingServiceStub(result: [
      _doctor('Dr. Skin', 'Dermatology'),
      _doctor('Dr. Town', 'General Practice'),
    ]);

    await _pump(tester, BookingScreen(service: service, locate: _noLocation));
    await _chooseSpecialty(tester, 'Dermatology');
    expect(find.text('Dr. Skin'), findsOneWidget);
    expect(find.text('Dr. Town'), findsNothing);

    await _chooseSpecialty(tester, 'All specialties');
    expect(find.text('2 doctors'), findsOneWidget);
  });

  testWidgets('a doctor without times is listed but cannot be opened',
      (tester) async {
    DoctorListing? opened;
    final router = GoRouter(
      initialLocation: '/book',
      routes: [
        GoRoute(
          path: '/book',
          builder: (context, state) => BookingScreen(
            locate: _noLocation,
            service: _BookingServiceStub(result: [
              _doctor('Dr. Open', 'Cardiology'),
              _doctor('Dr. Busy', 'Cardiology', slots: 0, qualification: null),
            ]),
          ),
        ),
        GoRoute(
          path: '/book/time',
          builder: (context, state) {
            opened = state.extra! as DoctorListing;
            return const Scaffold(body: Text('Time screen'));
          },
        ),
      ],
    );
    addTearDown(router.dispose);
    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();

    expect(find.text('No times available'), findsOneWidget);
    expect(find.text('Qualification not verified'), findsOneWidget);
    await tester.tap(find.text('Dr. Busy'));
    await tester.pumpAndSettle();
    expect(opened, isNull);

    await tester.tap(find.text('Dr. Open'));
    await tester.pumpAndSettle();
    expect(opened?.id, 'Dr. Open');
  });
}
