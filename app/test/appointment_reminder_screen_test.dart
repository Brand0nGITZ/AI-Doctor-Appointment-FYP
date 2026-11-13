import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/core/services/push_notification_service.dart';
import 'package:patient_app/features/home/presentation/reminder_screens.dart';

import 'support/booking_fixtures.dart';

class _FakePushService extends PushNotificationService {
  _FakePushService({this.failSave = false});

  bool enabled = true;
  final bool failSave;
  final saved = <bool>[];

  @override
  Future<bool> appointmentRemindersEnabled() async => enabled;

  @override
  Future<bool> setAppointmentReminders(bool value) async {
    if (failSave) throw Exception('offline');
    saved.add(value);
    return enabled = value;
  }
}

Widget _app(Widget screen) => MaterialApp(home: screen);

void main() {
  test('reads reminder details only from appointment reminder payloads', () {
    final details = AppointmentReminderDetails.fromData({
      'type': 'APPOINTMENT_REMINDER',
      'reminderType': 'HOUR_BEFORE',
      'doctorName': 'Dr. Aisha Rahman',
      'clinicName': 'BrightCare Clinic',
      'clinicAddress': '1 Jalan Test',
      'date': '2026-10-21',
      'startTime': '14:30',
    });
    expect(details, isNotNull);
    expect(details!.isHourBefore, isTrue);
    expect(details.date, DateTime(2026, 10, 21));
    expect(AppointmentReminderDetails.fromData({'type': 'OTHER'}), isNull);
    expect(
        AppointmentReminderDetails.fromData(
            {'type': 'APPOINTMENT_REMINDER', 'date': 'not a date'}),
        isNull);
  });

  testWidgets('shows the reminded appointment and saves the preference',
      (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final service = _FakePushService();
    final now = DateTime.now();

    await tester.pumpWidget(_app(AppointmentReminderScreen(
      service: service,
      details: AppointmentReminderDetails(
        reminderType: 'DAY_BEFORE',
        doctorName: 'Dr. Aisha Rahman',
        clinicName: 'BrightCare Clinic',
        clinicAddress: '1 Jalan Test',
        date: DateTime(now.year, now.month, now.day + 1),
        startTime: '14:30',
      ),
    )));
    await tester.pumpAndSettle();

    expect(find.text('TOMORROW • 2:30 PM'), findsOneWidget);
    expect(find.text('Dr. Aisha Rahman'), findsOneWidget);
    expect(find.text('BrightCare Clinic'), findsOneWidget);
    expect(find.text('Dr. Sarah Tan'), findsNothing);
    expect(find.text('1 day and 1 hour before each visit'), findsOneWidget);

    await tester.tap(find.byType(Switch));
    await tester.pumpAndSettle();

    expect(service.saved, [false]);
    expect(find.text('Push notifications turned off'), findsOneWidget);
  });

  testWidgets('shows the date for a reminder opened after the visit day',
      (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(_app(AppointmentReminderScreen(
      service: _FakePushService(),
      details: AppointmentReminderDetails(
        reminderType: 'HOUR_BEFORE',
        doctorName: 'Dr. Aisha Rahman',
        clinicName: 'BrightCare Clinic',
        clinicAddress: '',
        date: DateTime(2026, 10, 21),
        startTime: '09:05',
      ),
    )));
    await tester.pumpAndSettle();

    expect(find.text('WED 21 OCT • 9:05 AM'), findsOneWidget);
    expect(find.text('Wed 21 Oct • 9:05 AM'), findsOneWidget);
  });

  testWidgets('restores the toggle when saving fails', (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(_app(AppointmentReminderScreen(
        service: _FakePushService(failSave: true), details: testReminder())));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(Switch));
    await tester.pumpAndSettle();

    expect(tester.widget<Switch>(find.byType(Switch)).value, isTrue);
    expect(find.text('Could not update reminders. Please try again.'),
        findsOneWidget);
  });
}
