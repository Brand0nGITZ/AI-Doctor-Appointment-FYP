import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:patient_app/core/routing/router.dart';
import 'package:patient_app/core/services/push_notification_service.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/foreground_alert.dart';
import 'package:patient_app/features/auth/presentation/auth_provider.dart';
import 'package:go_router/go_router.dart';
import 'firebase_options.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Firebase.initializeApp(options: DefaultFirebaseOptions.android);
  runApp(const MyApp());
}

class MyApp extends StatefulWidget {
  const MyApp({super.key});

  @override
  State<MyApp> createState() => _MyAppState();
}

class _MyAppState extends State<MyApp> {
  late final AuthProvider _auth;
  late final GoRouter _router;
  final _push = PushNotificationService();
  final _alerts = ForegroundAlertController();
  bool _pushStarted = false;

  @override
  void initState() {
    super.initState();
    _auth = AuthProvider(beforeLogout: _stopPush);
    _router = createAppRouter(_auth);
    _auth.addListener(_syncPush);
    _auth.restore();
  }

  @override
  void dispose() {
    _auth.removeListener(_syncPush);
    _push.stopListening();
    _alerts.dispose();
    _router.dispose();
    _auth.dispose();
    super.dispose();
  }

  void _syncPush() {
    // Unverified patients cannot reach the backend's patient routes yet.
    final signedIn = _auth.currentUser?.emailVerified == true;
    if (signedIn && !_pushStarted) {
      _pushStarted = true;
      _push
          .start(onForeground: _showForegroundReminder, onOpened: _openReminder)
          .catchError((Object error) =>
              debugPrint('Push notifications unavailable: $error'));
    } else if (!signedIn) {
      _pushStarted = false;
    }
  }

  Future<void> _stopPush() async {
    _pushStarted = false;
    await _push.stop();
  }

  /// Android shows nothing for a message that arrives while the app is open,
  /// so show it in the app instead.
  void _showForegroundReminder(RemoteMessage message) {
    final title = message.notification?.title;
    if (title == null) return;
    final opensAppointment =
        AppointmentReminderDetails.fromData(message.data) != null ||
            appointmentUpdateId(message.data) != null ||
            isMedicationReminder(message.data) ||
            isMedicalReportReady(message.data);
    _alerts.show(ForegroundAlert(
      title: title,
      body: message.notification?.body ?? '',
      onView: opensAppointment ? () => _openReminder(message) : null,
    ));
  }

  void _openReminder(RemoteMessage message) {
    if (isMedicationReminder(message.data)) {
      _router.push('/reminders/medicine');
      return;
    }
    if (isMedicalReportReady(message.data)) {
      _router.push('/payments');
      return;
    }
    final appointmentId = appointmentUpdateId(message.data);
    if (appointmentId != null) {
      _router.push('/appointments/details', extra: appointmentId);
      return;
    }
    final details = AppointmentReminderDetails.fromData(message.data);
    if (details != null) _router.push('/reminders/appointment', extra: details);
  }

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        ChangeNotifierProvider.value(value: _auth),
      ],
      child: MaterialApp.router(
        title: 'CareLink AI',
        debugShowCheckedModeBanner: false,
        theme: AppTheme.lightTheme,
        routerConfig: _router,
        builder: (context, child) =>
            ForegroundAlertHost(controller: _alerts, child: child!),
      ),
    );
  }
}
