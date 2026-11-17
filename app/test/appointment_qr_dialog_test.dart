import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/booking/presentation/appointment_flow_screens.dart';

import 'support/booking_fixtures.dart';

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
      doctor: testDoctor,
      reference: 'CL-TEST',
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
      clinic: testClinic,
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
    expect(find.text("Can't scan? Give reception this code:"), findsOneWidget);
    // The backup reference can be copied.
    expect(find.byType(SelectableText), findsOneWidget);
    expect(find.byType(Dialog), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('checked-in patient sees who is ahead and the estimated wait',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
      dateLabel: 'Mon, 2 Nov',
      timeLabel: '2:20 AM - 2:50 AM',
      reason: 'Consultation',
      appointmentId: 'appointment-id',
      status: 'WAITING',
      attendanceQrState: 'CHECKED_IN',
      attendanceQrMessage: 'You are checked in.',
      patientsAhead: 2,
      estimatedWaitMinutes: 30,
    );

    await tester.pumpWidget(MaterialApp(
      home: AppointmentDetailsScreen(
        appointment: appointment,
        service: _ApprovedBookingService(appointment),
      ),
    ));
    await tester.pumpAndSettle();

    expect(find.text('2 ahead · about 30 min'), findsOneWidget);
    expect(find.textContaining('more urgent patients'), findsOneWidget);
  });

  testWidgets('home ticket gives the wait line the full width under the stamp',
      (tester) async {
    await tester.binding.setSurfaceSize(const Size(411, 900));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    const appointment = AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
      dateLabel: 'Wed, 11 Nov',
      timeLabel: '12:00 PM',
      reason: 'Consultation',
      status: 'WAITING',
      attendanceQrState: 'CHECKED_IN',
      attendanceQrMessage: 'You are checked in.',
      patientsAhead: 1,
      estimatedWaitMinutes: 20,
    );

    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.lightTheme,
      home: const Scaffold(
        body: Padding(
          padding: EdgeInsets.all(24),
          child: AppointmentTicket(
              appointment: appointment, bandTitle: 'Upcoming appointment'),
        ),
      ),
    ));

    // The line spans the ticket width instead of stopping beside the stamp.
    expect(tester.getTopRight(find.text('1 ahead · about 20 min')).dx,
        greaterThan(tester.getTopLeft(find.byType(CareLinkStamp)).dx));
  });

  testWidgets('symptom check reason shows as a heading and points',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
      dateLabel: 'Wed, 11 Nov',
      timeLabel: '12:00 PM',
      reason: 'AI symptom assessment (URGENT, General Practice): Patient '
          'reports a dry cough for 4 days. Denies fever and chest pain.',
      appointmentId: 'appointment-id',
      status: 'WAITING',
      attendanceQrState: 'CHECKED_IN',
      attendanceQrMessage: 'You are checked in.',
    );

    await tester.pumpWidget(MaterialApp(
      home: AppointmentDetailsScreen(
        appointment: appointment,
        service: _ApprovedBookingService(appointment),
      ),
    ));
    await tester.pumpAndSettle();
    await tester.scrollUntilVisible(
        find.text('Denies fever and chest pain.'), 200);

    expect(
        find.text('Symptom check: Urgent · General Practice'), findsOneWidget);
    expect(
        find.text('Patient reports a dry cough for 4 days.'), findsOneWidget);
    expect(find.textContaining('AI symptom assessment'), findsNothing);
  });

  testWidgets('a long stamp stays on one line in a narrow space',
      (tester) async {
    await tester.pumpWidget(const MaterialApp(
      home: Center(
        child: SizedBox(
          width: 120,
          child: CareLinkStamp(label: 'In consultation'),
        ),
      ),
    ));

    final text =
        tester.renderObject<RenderParagraph>(find.text('IN CONSULTATION'));
    expect(text.didExceedMaxLines, isFalse);
    expect(tester.getSize(find.byType(CareLinkStamp)).width,
        lessThanOrEqualTo(120));
  });

  testWidgets('confirmed patient is told the wait shows after check-in',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
      dateLabel: 'Mon, 2 Nov',
      timeLabel: '2:20 AM - 2:50 AM',
      reason: 'Consultation',
      appointmentId: 'appointment-id',
      status: 'WAITING',
      attendanceQrState: 'AVAILABLE',
      attendanceQrMessage: 'Show this QR at the front desk.',
    );

    await tester.pumpWidget(MaterialApp(
      home: AppointmentDetailsScreen(
        appointment: appointment,
        service: _ApprovedBookingService(appointment),
      ),
    ));
    await tester.pumpAndSettle();

    expect(find.text('Your wait time will show after you check in'),
        findsOneWidget);
  });

  testWidgets('patient called in is told they are with the doctor',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
      dateLabel: 'Mon, 2 Nov',
      timeLabel: '2:20 AM - 2:50 AM',
      reason: 'Consultation',
      appointmentId: 'appointment-id',
      status: 'IN_CONSULTATION',
      attendanceQrState: 'CHECKED_IN',
      attendanceQrMessage: 'You are checked in.',
    );

    await tester.pumpWidget(MaterialApp(
      home: AppointmentDetailsScreen(
        appointment: appointment,
        service: _ApprovedBookingService(appointment),
      ),
    ));
    await tester.pumpAndSettle();

    expect(find.text("You're with the doctor now"), findsOneWidget);
  });

  testWidgets('checked-in patient with nobody ahead is told they are next',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
      dateLabel: 'Mon, 2 Nov',
      timeLabel: '2:20 AM - 2:50 AM',
      reason: 'Consultation',
      appointmentId: 'appointment-id',
      status: 'WAITING',
      attendanceQrState: 'CHECKED_IN',
      attendanceQrMessage: 'You are checked in.',
      patientsAhead: 0,
      estimatedWaitMinutes: 0,
    );

    await tester.pumpWidget(MaterialApp(
      home: AppointmentDetailsScreen(
        appointment: appointment,
        service: _ApprovedBookingService(appointment),
      ),
    ));
    await tester.pumpAndSettle();

    expect(find.text("You're next"), findsOneWidget);
  });

  testWidgets('rejected appointment only offers a return to home',
      (tester) async {
    const appointment = AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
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
      doctor: testDoctor,
      reference: 'CL-TEST',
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

    await tester.tap(find.byIcon(Icons.arrow_back_rounded));
    await tester.pumpAndSettle();

    expect(find.text('Patient home'), findsOneWidget);
  });
}
