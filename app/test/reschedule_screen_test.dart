import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/booking/presentation/appointment_flow_screens.dart';
import 'package:patient_app/features/booking/presentation/appointment_management_screens.dart';

import 'support/booking_fixtures.dart';

AppointmentSlotOption _slot(String id, DateTime date, String start) =>
    AppointmentSlotOption(
      id: id,
      clinicId: 'clinic-1',
      doctorId: 'doctor-1',
      date: date,
      startTime: start,
      endTime: start,
      doctorName: 'Dr. Lee',
      appointmentType: 'General consultation',
      remainingCapacity: 1,
    );

final _current = _slot('current', DateTime(2026, 11, 9), '09:00:00');
final _monday = _slot('monday', DateTime(2026, 11, 9), '10:30:00');
final _nextMonday = _slot('next-monday', DateTime(2026, 11, 16), '14:00:00');

AppointmentDraft _appointment({String timeLabel = '9:00 AM'}) =>
    AppointmentDraft(
      doctor: testDoctor,
      reference: 'CL-TEST',
      dateLabel: 'Mon, 9 Nov',
      timeLabel: timeLabel,
      reason: 'Cough',
      appointmentId: 'appointment-1',
      clinic: testClinic,
      slot: _current,
    );

class _FakeBookingService extends BookingService {
  _FakeBookingService({this.available = const [], this.refuse = false})
      : super(dio: Dio(), tokenProvider: () async => 'token');

  final List<AppointmentSlotOption> available;
  final bool refuse;
  String? movedTo;
  String? requestedDoctor;
  int slotLoads = 0;

  @override
  Future<List<AppointmentSlotOption>> doctorSlots(String doctorId) async {
    slotLoads++;
    requestedDoctor = doctorId;
    return available;
  }

  @override
  Future<AppointmentDraft> reschedule({
    required String appointmentId,
    required String slotId,
  }) async {
    if (refuse) throw Exception('taken');
    movedTo = slotId;
    return _appointment(timeLabel: '2:00 PM');
  }

  @override
  Future<AppointmentDraft> refreshAppointment(AppointmentDraft current) async =>
      current;
}

Future<void> _open(WidgetTester tester, _FakeBookingService service) async {
  tester.view.physicalSize = const Size(390, 1400);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final router = GoRouter(
    initialLocation: '/reschedule',
    routes: [
      GoRoute(
        path: '/reschedule',
        builder: (context, state) => RescheduleAppointmentScreen(
          appointment: _appointment(),
          service: service,
        ),
      ),
      GoRoute(
        path: '/appointments/details',
        builder: (context, state) => AppointmentDetailsScreen(
          appointment: state.extra! as AppointmentDraft,
          service: service,
        ),
      ),
    ],
  );
  await tester.pumpWidget(MaterialApp.router(routerConfig: router));
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('moves the appointment to the chosen real slot', (tester) async {
    final service =
        _FakeBookingService(available: [_current, _monday, _nextMonday]);
    await _open(tester, service);

    expect(find.text('9:00 AM'), findsNothing,
        reason: 'the current slot is not offered again');
    await tester.tap(find.bySemanticsLabel('Mon 16 Nov'));
    await tester.pump();
    await tester.tap(find.text('2:00 PM'));
    await tester.pump();

    await tester.tap(find.text('Confirm new appointment time'));
    await tester.pumpAndSettle();

    expect(service.requestedDoctor, 'doctor-1',
        reason: 'only the same doctor\'s times are offered');
    expect(find.text('Change doctor'), findsNothing);
    expect(service.movedTo, 'next-monday');
    expect(find.text('Appointment moved. Your new time is confirmed.'),
        findsOneWidget);
    expect(find.text('Reschedule appointment'), findsOneWidget);
  });

  testWidgets('cannot confirm until a time is chosen', (tester) async {
    final service = _FakeBookingService(available: [_monday]);
    await _open(tester, service);

    await tester.tap(find.text('Confirm new appointment time'));
    await tester.pumpAndSettle();

    expect(service.movedTo, isNull);
  });

  testWidgets('a refused move keeps the page and reloads the slots',
      (tester) async {
    final service = _FakeBookingService(available: [_monday], refuse: true);
    await _open(tester, service);

    await tester.tap(find.text('10:30 AM'));
    await tester.pump();
    await tester.tap(find.text('Confirm new appointment time'));
    await tester.pumpAndSettle();

    expect(service.slotLoads, 2);
    expect(find.text('CURRENT APPOINTMENT'), findsOneWidget);
  });

  testWidgets('says so when the clinic has no other times', (tester) async {
    await _open(tester, _FakeBookingService(available: [_current]));

    expect(find.text('No other times are available'), findsOneWidget);
    expect(find.text('Confirm new appointment time'), findsNothing);
  });
}
