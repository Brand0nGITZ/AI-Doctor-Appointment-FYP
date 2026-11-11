import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/core/services/push_notification_service.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/booking/presentation/appointment_flow_screens.dart';
import 'package:patient_app/features/home/presentation/home_screen.dart';

class _FakeBookingService extends BookingService {
  _FakeBookingService(this.result)
      : super(dio: Dio(), tokenProvider: () async => 'token');

  final List<AppointmentDraft>? result;

  @override
  Future<List<AppointmentDraft>> appointments() async {
    if (result == null) throw Exception('offline');
    return result!;
  }

  @override
  Future<AppointmentDraft> refreshAppointment(AppointmentDraft current) async =>
      current;
}

AppointmentDraft _appointment(String status,
        {bool upcoming = true, DateTime? checkedInAt}) =>
    AppointmentDraft(
      doctor: DoctorOption.sarah,
      dateLabel: 'Thu, 5 Nov',
      timeLabel: '9:00 AM',
      reason: 'Cough',
      appointmentId: 'appointment-1',
      status: status,
      upcoming: upcoming,
      checkedInAt: checkedInAt,
    );

Future<void> _pump(WidgetTester tester, Widget child) async {
  await tester.pumpWidget(MaterialApp(home: Scaffold(body: child)));
  await tester.pump();
}

void main() {
  test('status labels follow the real appointment state', () {
    expect(_appointment('PENDING_REVIEW').statusLabel, 'Pending clinic review');
    expect(_appointment('PENDING_REVIEW', upcoming: false).statusLabel,
        'Not reviewed');
    expect(_appointment('WAITING').statusLabel, 'Confirmed');
    expect(_appointment('WAITING', upcoming: false).statusLabel, 'Missed');
    expect(_appointment('NO_SHOW', upcoming: false).statusLabel, 'No-show');
    expect(_appointment('IN_CONSULTATION', upcoming: false).statusLabel,
        'Not completed');
    expect(
        _appointment('WAITING', upcoming: false, checkedInAt: DateTime(2026))
            .statusLabel,
        'Not completed');
    expect(_appointment('WAITING', checkedInAt: DateTime(2026)).statusLabel,
        'Checked in');
  });

  test('only an appointment update opens an appointment', () {
    expect(
        appointmentUpdateId(
            {'type': 'APPOINTMENT_UPDATE', 'appointmentId': 'abc'}),
        'abc');
    expect(appointmentUpdateId({'type': 'APPOINTMENT_REMINDER'}), isNull);
  });

  testWidgets('home card shows the next visit and its real status',
      (tester) async {
    await _pump(
        tester,
        UpcomingAppointmentCard(
            service: _FakeBookingService([_appointment('PENDING_REVIEW')])));

    expect(find.text('9:00 AM'), findsOneWidget);
    expect(find.text('Thu, 5 Nov'), findsOneWidget);
    expect(find.text('PENDING CLINIC REVIEW'), findsOneWidget);
  });

  testWidgets('home card ignores past visits', (tester) async {
    await _pump(
        tester,
        UpcomingAppointmentCard(
            service: _FakeBookingService(
                [_appointment('COMPLETED', upcoming: false)])));

    expect(find.text('You have no upcoming appointments'), findsOneWidget);
  });

  testWidgets('home card offers a retry when loading fails', (tester) async {
    await _pump(
        tester, UpcomingAppointmentCard(service: _FakeBookingService(null)));

    expect(find.text('Could not load your appointments'), findsOneWidget);
    expect(find.text('Try again'), findsOneWidget);
  });

  testWidgets('My Appointments separates upcoming and past visits',
      (tester) async {
    await tester.binding.setSurfaceSize(const Size(390, 1000));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(MaterialApp(
        home: MyAppointmentsScreen(
            service: _FakeBookingService([
      _appointment('WAITING'),
      _appointment('WAITING', upcoming: false),
      _appointment('PENDING_REVIEW', upcoming: false),
    ]))));
    await tester.pump();

    expect(find.text('Upcoming'), findsOneWidget);
    expect(find.text('CONFIRMED'), findsOneWidget);
    expect(find.text('MISSED'), findsNothing);

    await tester.tap(find.text('Past'));
    await tester.pump();
    expect(find.text('CONFIRMED'), findsNothing);
    expect(find.text('MISSED'), findsOneWidget);
    expect(find.text('NOT REVIEWED'), findsOneWidget);
  });

  testWidgets('an empty Upcoming tab says so instead of staying blank',
      (tester) async {
    await tester.binding.setSurfaceSize(const Size(390, 1000));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(MaterialApp(
        home: MyAppointmentsScreen(
            service: _FakeBookingService(
                [_appointment('COMPLETED', upcoming: false)]))));
    await tester.pump();

    expect(find.text('You have no upcoming appointments'), findsOneWidget);
  });

  testWidgets('a past visit cannot be rescheduled or cancelled',
      (tester) async {
    await tester.binding.setSurfaceSize(const Size(390, 1400));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(MaterialApp(
        home: AppointmentDetailsScreen(
            appointment: _appointment('WAITING', upcoming: false),
            service: _FakeBookingService(const []))));
    await tester.pump();

    expect(find.text('MISSED'), findsOneWidget);
    expect(find.text('Reschedule appointment'), findsNothing);
    expect(find.text('Cancel appointment'), findsNothing);
  });
}
