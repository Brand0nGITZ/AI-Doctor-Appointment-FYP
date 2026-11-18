import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/features/auth/data/auth_service.dart';
import 'package:patient_app/features/auth/presentation/auth_provider.dart';
import 'package:patient_app/features/auth/presentation/login_screen.dart';
import 'package:patient_app/features/auth/presentation/password_recovery_screens.dart';
import 'package:patient_app/features/auth/presentation/profile_screen.dart';
import 'package:patient_app/features/auth/presentation/register_screen.dart';
import 'package:patient_app/features/booking/presentation/appointment_flow_screens.dart';
import 'package:patient_app/features/booking/presentation/appointment_management_screens.dart';
import 'package:patient_app/features/booking/presentation/booking_screen.dart';
import 'package:patient_app/features/chatbot/presentation/chat_history_screen.dart';
import 'package:patient_app/features/chatbot/presentation/chat_screen.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:patient_app/features/home/presentation/home_screen.dart';
import 'package:patient_app/features/home/presentation/reminder_screens.dart';
import 'package:patient_app/features/payments/presentation/payment_flow_screens.dart';
import 'package:patient_app/features/payments/presentation/payment_screen.dart';
import 'package:patient_app/features/payments/presentation/payment_support_screens.dart';
import 'package:patient_app/features/records/presentation/records_screens.dart';
import 'package:provider/provider.dart';

import 'support/fake_payment_service.dart';

import 'support/booking_fixtures.dart';

class _DesignTestIdentity implements FirebaseIdentityProvider {
  @override
  bool get hasCurrentUser => false;

  @override
  Future<void> createUser(String email, String password) async {}

  @override
  Future<bool> emailVerified() async => true;

  @override
  Future<void> sendEmailVerification() async {}

  @override
  Future<void> deleteCurrentUser() async {}

  @override
  Future<String> idToken({bool forceRefresh = false}) async => 'test-token';

  @override
  Future<void> sendPasswordResetEmail(String email) async {}

  @override
  Future<void> signIn(String email, String password) async {}

  @override
  Future<void> signOut() async {}
}

void main() {
  testWidgets('all redesigned mobile screens render without exceptions',
      (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    final auth = AuthProvider(
      service: AuthService(dio: Dio(), identity: _DesignTestIdentity()),
    );
    final payments = FakePaymentService([testInvoice()]);
    final screens = <Widget>[
      const LoginScreen(),
      const RegisterScreen(),
      const ForgotPasswordScreen(),
      const ResetLinkSentScreen(email: 'john@example.com'),
      const HomeScreen(),
      const ProfileScreen(),
      ChatScreen(
        service: ChatbotService(
          dio: Dio(),
          tokenProvider: () async => 'test-token',
        ),
      ),
      const ChatHistoryScreen(),
      const BookingScreen(),
      const AppointmentTimeScreen(doctor: testDoctorListing),
      const AppointmentBookedScreen(appointment: testAppointment),
      const AppointmentDetailsScreen(appointment: testAppointment),
      const RescheduleAppointmentScreen(appointment: testAppointment),
      const CancelAppointmentScreen(appointment: testAppointment),
      AppointmentReminderScreen(details: testReminder()),
      const MedicineReminderScreen(),
      PaymentScreen(service: payments),
      InvoiceDetailsScreen(invoiceId: 'inv-1', service: payments),
      PaymentConfirmScreen(invoiceId: 'inv-1', service: payments),
      PaymentCompleteScreen(invoice: testInvoice(paid: true)),
      PaymentHistoryScreen(service: payments),
      const MedicalRecordsScreen(),
      const UploadMedicalReportScreen(),
      const ReportUploadedScreen(),
      const MedicalReportDetailsScreen(),
    ];

    for (final screen in screens) {
      await tester.pumpWidget(
        ChangeNotifierProvider<AuthProvider>.value(
          value: auth,
          child: MaterialApp(theme: AppTheme.lightTheme, home: screen),
        ),
      );
      await tester.pump();
      expect(tester.takeException(), isNull,
          reason: screen.runtimeType.toString());
      await tester.pumpWidget(const SizedBox.shrink());
    }
  });
}
