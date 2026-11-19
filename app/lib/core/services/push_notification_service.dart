import 'dart:async';

import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:patient_app/core/services/api_client.dart';

/// Appointment details carried in a reminder's Firebase data payload.
class AppointmentReminderDetails {
  const AppointmentReminderDetails({
    required this.reminderType,
    required this.doctorName,
    required this.clinicName,
    required this.clinicAddress,
    required this.date,
    required this.startTime,
  });

  final String reminderType;
  final String doctorName;
  final String clinicName;
  final String clinicAddress;
  final DateTime date;
  final String startTime;

  bool get isHourBefore => reminderType == 'HOUR_BEFORE';

  static AppointmentReminderDetails? fromData(Map<String, dynamic> data) {
    if (data['type'] != 'APPOINTMENT_REMINDER') return null;
    final date = DateTime.tryParse('${data['date']}');
    if (date == null) return null;
    return AppointmentReminderDetails(
      reminderType: '${data['reminderType']}',
      doctorName: '${data['doctorName'] ?? ''}',
      clinicName: '${data['clinicName'] ?? ''}',
      clinicAddress: '${data['clinicAddress'] ?? ''}',
      date: date,
      startTime: '${data['startTime'] ?? ''}',
    );
  }
}

/// The appointment a clinic just cancelled.
String? appointmentUpdateId(Map<String, dynamic> data) =>
    data['type'] == 'APPOINTMENT_UPDATE'
        ? data['appointmentId'] as String?
        : null;

bool isMedicationReminder(Map<String, dynamic> data) =>
    data['type'] == 'MEDICATION_REMINDER';

/// The doctor wrote the medical report the patient asked for (CLI-142).
bool isMedicalReportReady(Map<String, dynamic> data) =>
    data['type'] == 'MEDICAL_REPORT_READY';

/// Registers this phone with the backend for Firebase Cloud Messaging and
/// routes reminders the patient receives or taps.
class PushNotificationService {
  PushNotificationService({
    Dio? dio,
    FirebaseMessaging? messaging,
    Future<String> Function()? tokenProvider,
  })  : _dio = dio ?? createApiClient(),
        _messaging = messaging,
        _tokenProvider = tokenProvider;

  final Dio _dio;
  final FirebaseMessaging? _messaging;
  final Future<String> Function()? _tokenProvider;
  final List<StreamSubscription<dynamic>> _subscriptions = [];
  bool _initialMessageHandled = false;

  FirebaseMessaging get _fcm => _messaging ?? FirebaseMessaging.instance;

  /// Called after sign-in. A refused permission leaves the phone unregistered,
  /// which the backend records as a failed delivery.
  Future<void> start({
    required void Function(RemoteMessage message) onForeground,
    required void Function(RemoteMessage message) onOpened,
  }) async {
    await stopListening();
    final settings = await _fcm.requestPermission();
    if (settings.authorizationStatus == AuthorizationStatus.denied) return;
    final token = await _fcm.getToken();
    if (token != null) await _register(token);
    _subscriptions
      ..add(_fcm.onTokenRefresh.listen(_register))
      ..add(FirebaseMessaging.onMessage.listen(onForeground))
      ..add(FirebaseMessaging.onMessageOpenedApp.listen(onOpened));
    // Firebase keeps returning the notification that launched the app, so a
    // later sign-in would otherwise reopen it.
    if (_initialMessageHandled) return;
    _initialMessageHandled = true;
    final initial = await _fcm.getInitialMessage();
    if (initial != null) onOpened(initial);
  }

  /// Called before sign-out so reminders stop reaching this phone.
  Future<void> stop() async {
    await stopListening();
    try {
      final token = await _fcm.getToken();
      if (token != null) {
        await _dio.delete<void>('/api/v1/notifications/device',
            queryParameters: {'token': token}, options: await _options());
      }
      await _fcm.deleteToken();
    } catch (error) {
      debugPrint('Push notification sign-out failed: $error');
    }
  }

  Future<void> stopListening() async {
    for (final subscription in _subscriptions) {
      await subscription.cancel();
    }
    _subscriptions.clear();
  }

  Future<bool> appointmentRemindersEnabled() async {
    final response = await _dio.get<Map<String, dynamic>>(
        '/api/v1/notifications/preferences',
        options: await _options());
    return response.data?['appointmentReminders'] == true;
  }

  Future<bool> setAppointmentReminders(bool enabled) async {
    final response = await _dio.put<Map<String, dynamic>>(
        '/api/v1/notifications/preferences',
        data: {'appointmentReminders': enabled},
        options: await _options());
    return response.data?['appointmentReminders'] == true;
  }

  Future<void> _register(String token) async {
    try {
      await _dio.put<void>('/api/v1/notifications/device',
          data: {
            'token': token,
            'platform':
                defaultTargetPlatform == TargetPlatform.iOS ? 'IOS' : 'ANDROID',
          },
          options: await _options());
    } catch (error) {
      debugPrint('Push notification registration failed: $error');
    }
  }

  Future<Options> _options() async {
    final provider = _tokenProvider;
    final token = provider == null
        ? await FirebaseAuth.instance.currentUser?.getIdToken()
        : await provider();
    if (token == null) throw StateError('No Firebase session is available.');
    return Options(headers: {'Authorization': 'Bearer $token'});
  }
}
