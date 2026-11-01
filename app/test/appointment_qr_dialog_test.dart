import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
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

    const appointment = AppointmentDraft(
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
    expect(find.byType(AlertDialog), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
