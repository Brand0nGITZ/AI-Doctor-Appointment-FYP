import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/booking/presentation/appointment_flow_screens.dart';

class _ApprovedBookingService extends BookingService {
  _ApprovedBookingService(this.appointment)
      : super(dio: Dio(), tokenProvider: () async => 'test-token');

  final AppointmentDraft appointment;

  @override
  Future<AppointmentDraft> refreshAppointment(AppointmentDraft current) async =>
      appointment;
}

void main() {
  testWidgets('approved appointment displays its attendance QR dialog',
      (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final appointment = AppointmentDraft(
      doctor: DoctorOption.sarah,
      dateLabel: 'Mon, 2 Nov',
      timeLabel: '2:20 AM - 2:50 AM',
      reason: 'Consultation',
      appointmentId: 'appointment-id',
      status: 'WAITING',
      attendanceQrPayload:
          'carelink-attendance|1|fce5ceb9-1894-44d5-b236-75cc7713c625|1793560000000|test-signature',
      attendanceQrState: 'AVAILABLE',
      attendanceQrMessage: 'Show this QR at the clinic.',
      // A 9:00-9:30 AM booking in Malaysia: check-in opens at 8:30 and closes at 9:30.
      attendanceValidFrom: DateTime.utc(2026, 11, 2, 0, 30),
      attendanceValidUntil: DateTime.utc(2026, 11, 2, 1, 30),
      attendancePatientName: 'Siti Aminah',
      attendanceClinicName: 'Amy Family',
      attendanceHash: 'test-signature',
    );

    await tester.pumpWidget(MaterialApp(
      home: AppointmentDetailsScreen(
        appointment: appointment,
        service: _ApprovedBookingService(appointment),
      ),
    ));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Show attendance QR'));
    await tester.pumpAndSettle();

    expect(find.text('Clinic check-in QR'), findsOneWidget);
    expect(find.text('Check-in open 8:30 AM – 9:30 AM'), findsOneWidget);
    expect(find.text('Siti Aminah'), findsOneWidget);
    expect(find.text('Amy Family'), findsOneWidget);
    expect(find.text('Mon, 2 Nov, 2:20 AM - 2:50 AM'), findsOneWidget);
    expect(find.text('Verification hash (HMAC-SHA256)'), findsOneWidget);
    expect(find.text('test-signature'), findsOneWidget);
    expect(find.text("Can't scan? Give reception this code:"), findsOneWidget);
    // The backup reference and the verification hash can both be copied.
    expect(find.byType(SelectableText), findsNWidgets(2));
    expect(find.byType(AlertDialog), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('rejected appointment only offers a return to home',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: DoctorOption.sarah,
      dateLabel: 'Thu, 5 Nov',
      timeLabel: '2:45 AM',
      reason: 'Consultation',
      appointmentId: 'rejected-appointment-id',
      status: 'REJECTED',
      decisionMessage: 'busy',
      attendanceQrState: 'UNAVAILABLE',
      attendanceQrMessage: 'Attendance QR is unavailable for this appointment.',
    );
    final router = GoRouter(
      initialLocation: '/appointments/details',
      routes: [
        GoRoute(
          path: '/home',
          builder: (context, state) =>
              const Scaffold(body: Text('Patient home')),
        ),
        GoRoute(
          path: '/appointments/details',
          builder: (context, state) => AppointmentDetailsScreen(
            appointment: appointment,
            service: _ApprovedBookingService(appointment),
          ),
        ),
      ],
    );
    addTearDown(router.dispose);

    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();

    expect(find.text('Back to home'), findsOneWidget);
    expect(find.text('Reschedule appointment'), findsNothing);
    expect(find.text('Cancel appointment'), findsNothing);

    await tester.ensureVisible(find.text('Back to home'));
    await tester.tap(find.text('Back to home'));
    await tester.pumpAndSettle();

    expect(find.text('Patient home'), findsOneWidget);
  });

  testWidgets('appointment details back button falls back to home',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: DoctorOption.sarah,
      dateLabel: 'Thu, 5 Nov',
      timeLabel: '2:45 AM',
      reason: 'Consultation',
      appointmentId: 'rejected-appointment-id',
      status: 'REJECTED',
    );
    final router = GoRouter(
      initialLocation: '/appointments/details',
      routes: [
        GoRoute(
          path: '/home',
          builder: (context, state) =>
              const Scaffold(body: Text('Patient home')),
        ),
        GoRoute(
          path: '/appointments/details',
          builder: (context, state) => AppointmentDetailsScreen(
            appointment: appointment,
            service: _ApprovedBookingService(appointment),
          ),
        ),
      ],
    );
    addTearDown(router.dispose);

    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();

    await tester.tap(find.byIcon(Icons.arrow_back_ios_new_rounded));
    await tester.pumpAndSettle();

    expect(find.text('Patient home'), findsOneWidget);
  });
}
