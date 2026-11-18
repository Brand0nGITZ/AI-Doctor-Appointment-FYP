import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/features/auth/presentation/login_screen.dart';
import 'package:patient_app/features/auth/presentation/register_screen.dart';
import 'package:patient_app/features/auth/presentation/password_recovery_screens.dart';
import 'package:patient_app/features/home/presentation/home_screen.dart';
import 'package:patient_app/core/services/push_notification_service.dart';
import 'package:patient_app/features/home/presentation/reminder_screens.dart';
import 'package:patient_app/features/chatbot/presentation/chat_screen.dart';
import 'package:patient_app/features/chatbot/presentation/chat_history_screen.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:patient_app/features/booking/presentation/booking_screen.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/booking/presentation/appointment_flow_screens.dart';
import 'package:patient_app/features/booking/presentation/appointment_management_screens.dart';
import 'package:patient_app/features/payments/presentation/payment_screen.dart';
import 'package:patient_app/features/payments/presentation/payment_flow_screens.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';
import 'package:patient_app/features/payments/presentation/payment_support_screens.dart';
import 'package:patient_app/features/auth/presentation/auth_provider.dart';
import 'package:patient_app/features/auth/presentation/profile_screen.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';
import 'package:patient_app/features/records/presentation/records_screens.dart';

GoRouter createAppRouter(AuthProvider auth) => GoRouter(
      initialLocation: '/login',
      refreshListenable: auth,
      redirect: (context, state) {
        final path = state.uri.path;
        if (auth.restoring) return path == '/startup' ? null : '/startup';
        final publicPage = path == '/login' ||
            path == '/register' ||
            path == '/forgot-password' ||
            path == '/reset-link-sent';
        if (auth.currentUser == null) return publicPage ? null : '/login';
        if (!auth.currentUser!.emailVerified) {
          return path == '/verify-email' ? null : '/verify-email';
        }
        if (publicPage || path == '/startup' || path == '/verify-email') {
          return '/home';
        }
        return null;
      },
      routes: <RouteBase>[
        GoRoute(
            path: '/startup',
            builder: (context, state) => const Scaffold(
                body: Center(child: CircularProgressIndicator()))),
        GoRoute(
            path: '/profile',
            builder: (context, state) => const ProfileScreen()),
        GoRoute(
          path: '/login',
          builder: (BuildContext context, GoRouterState state) {
            return const LoginScreen();
          },
        ),
        GoRoute(
            path: '/verify-email',
            builder: (context, state) => const VerifyEmailScreen()),
        GoRoute(
          path: '/register',
          builder: (BuildContext context, GoRouterState state) {
            return const RegisterScreen();
          },
        ),
        GoRoute(
          path: '/forgot-password',
          builder: (context, state) => const ForgotPasswordScreen(),
        ),
        GoRoute(
          path: '/reset-link-sent',
          builder: (context, state) => ResetLinkSentScreen(
            email: state.extra is String
                ? state.extra! as String
                : 'john@example.com',
          ),
        ),
        GoRoute(
          path: '/home',
          builder: (BuildContext context, GoRouterState state) {
            return const HomeScreen();
          },
        ),
        GoRoute(
          path: '/reminders/appointment',
          redirect: (context, state) =>
              state.extra is AppointmentReminderDetails ? null : '/home',
          builder: (context, state) => AppointmentReminderScreen(
              details: state.extra! as AppointmentReminderDetails),
        ),
        GoRoute(
          path: '/reminders/medicine',
          builder: (context, state) => const MedicineReminderScreen(),
        ),
        GoRoute(
          path: '/chat',
          builder: (BuildContext context, GoRouterState state) {
            final resume = state.extra;
            return ChatScreen(
              resume: resume is ResumedTriageSession ? resume : null,
            );
          },
        ),
        GoRoute(
          path: '/chat/history',
          builder: (context, state) => const ChatHistoryScreen(),
        ),
        GoRoute(
          path: '/chat/history/:sessionId',
          builder: (context, state) => ChatSessionDetailScreen(
            sessionId:
                int.tryParse(state.pathParameters['sessionId'] ?? '') ?? 0,
          ),
        ),
        GoRoute(
          path: '/book',
          builder: (BuildContext context, GoRouterState state) {
            return BookingScreen(triageSessionId: _triageSessionId(state));
          },
        ),
        GoRoute(
          path: '/book/time',
          builder: (context, state) {
            final extra = state.extra;
            return extra is DoctorListing
                ? AppointmentTimeScreen(
                    doctor: extra,
                    triageSessionId: _triageSessionId(state),
                  )
                : BookingScreen(triageSessionId: _triageSessionId(state));
          },
        ),
        GoRoute(
          path: '/book/confirmed',
          builder: (context, state) => state.extra is AppointmentDraft
              ? AppointmentBookedScreen(
                  appointment: state.extra! as AppointmentDraft)
              : const BookingScreen(),
        ),
        GoRoute(
          path: '/appointments',
          builder: (context, state) => const MyAppointmentsScreen(),
        ),
        GoRoute(
          path: '/appointments/details',
          builder: (context, state) => switch (state.extra) {
            final AppointmentDraft appointment =>
              AppointmentDetailsScreen(appointment: appointment),
            final String appointmentId =>
              AppointmentDetailsScreen(appointmentId: appointmentId),
            _ => const AppointmentDetailsScreen(),
          },
        ),
        GoRoute(
          path: '/appointments/reschedule',
          redirect: (context, state) =>
              state.extra is AppointmentDraft ? null : '/appointments',
          builder: (context, state) => RescheduleAppointmentScreen(
              appointment: state.extra! as AppointmentDraft),
        ),
        GoRoute(
          path: '/appointments/cancel',
          redirect: (context, state) =>
              state.extra is AppointmentDraft ? null : '/appointments',
          builder: (context, state) => CancelAppointmentScreen(
              appointment: state.extra! as AppointmentDraft),
        ),
        GoRoute(
          path: '/payments',
          builder: (BuildContext context, GoRouterState state) {
            return const PaymentScreen();
          },
        ),
        GoRoute(
          path: '/payments/invoice',
          redirect: (context, state) =>
              state.extra is String ? null : '/payments',
          builder: (context, state) =>
              InvoiceDetailsScreen(invoiceId: state.extra! as String),
        ),
        GoRoute(
          path: '/payments/invoice/claim',
          redirect: (context, state) =>
              state.extra is Invoice ? null : '/payments',
          builder: (context, state) => InvoiceDocumentScreen(
              invoice: state.extra! as Invoice,
              document: InvoiceDocument.insuranceClaim),
        ),
        GoRoute(
          path: '/payments/invoice/report',
          redirect: (context, state) =>
              state.extra is Invoice ? null : '/payments',
          builder: (context, state) => InvoiceDocumentScreen(
              invoice: state.extra! as Invoice,
              document: InvoiceDocument.medicalReport),
        ),
        GoRoute(
          // Also opened by the carelink://app/payments/confirm deep link that
          // the backend's Stripe return page sends the browser to.
          path: '/payments/confirm',
          redirect: (context, state) =>
              state.uri.queryParameters['invoice'] == null ? '/payments' : null,
          builder: (context, state) => PaymentConfirmScreen(
            invoiceId: state.uri.queryParameters['invoice']!,
            cancelled: state.uri.queryParameters['result'] == 'cancelled',
          ),
        ),
        GoRoute(
          path: '/payments/history',
          builder: (context, state) => const PaymentHistoryScreen(),
        ),
        GoRoute(
          path: '/records',
          builder: (context, state) => const MedicalRecordsScreen(),
        ),
        GoRoute(
          path: '/records/upload',
          builder: (context, state) => const UploadMedicalReportScreen(),
        ),
        GoRoute(
          path: '/records/uploaded',
          redirect: _requireRecord,
          builder: (context, state) => ReportUploadedScreen(
            record: state.extra! as MedicalRecord,
          ),
        ),
        GoRoute(
          path: '/records/details',
          redirect: _requireRecord,
          builder: (context, state) => MedicalReportDetailsScreen(
            record: state.extra! as MedicalRecord,
          ),
        ),
        GoRoute(
          path: '/records/compare',
          builder: (context, state) => ReportComparisonSelectionScreen(
            records: state.extra is List<MedicalRecord>
                ? state.extra! as List<MedicalRecord>
                : const [],
          ),
        ),
        GoRoute(
          path: '/records/compare/results',
          builder: (context, state) => ComparisonResultsScreen(
            records: state.extra is List<MedicalRecord>
                ? state.extra! as List<MedicalRecord>
                : const [],
          ),
        ),
      ],
    );

/// These pages need a real report: never show placeholder results to a patient.
String? _requireRecord(BuildContext context, GoRouterState state) =>
    state.extra is MedicalRecord ? null : '/records';

int? _triageSessionId(GoRouterState state) =>
    int.tryParse(state.uri.queryParameters['triageSessionId'] ?? '');
