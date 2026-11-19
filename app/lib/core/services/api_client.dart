import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:flutter/foundation.dart';

Dio createApiClient() {
  const configuredUrl = String.fromEnvironment('API_BASE_URL');
  final defaultUrl = !kIsWeb && defaultTargetPlatform == TargetPlatform.android
      ? 'http://10.0.2.2:8080'
      : 'http://localhost:8080';
  return Dio(BaseOptions(
      baseUrl: configuredUrl.isEmpty ? defaultUrl : configuredUrl,
      connectTimeout: const Duration(seconds: 10),
      receiveTimeout: const Duration(seconds: 60),
      headers: {'Content-Type': 'application/json'}));
}

String apiError(Object error) {
  if (error is FirebaseAuthException) {
    return switch (error.code) {
      'email-already-in-use' => 'An account already uses this email.',
      'invalid-email' => 'Enter a valid email address.',
      'weak-password' => 'Choose a stronger password.',
      'invalid-credential' => 'Incorrect email or password.',
      'too-many-requests' =>
        'Too many attempts. Wait a minute, then try again.',
      'network-request-failed' =>
        'Cannot reach Firebase. Check your connection.',
      _ => error.message ?? 'Firebase authentication failed.',
    };
  }
  if (error is DioException) {
    if (error.type == DioExceptionType.receiveTimeout ||
        error.type == DioExceptionType.sendTimeout) {
      return 'The server is taking longer than expected. Please wait, then check whether the request completed before trying again.';
    }
    var data = error.response?.data;
    // PDF downloads ask for bytes, so the backend's JSON error arrives as bytes.
    if (data is List<int>) {
      try {
        data = jsonDecode(utf8.decode(data));
      } catch (_) {}
    }
    if (data is Map && data['message'] is String) {
      return data['message'] as String;
    }
    if (error.response?.statusCode == 401) {
      return 'Session expired. Please sign in again.';
    }
    return 'Cannot complete the request. Check your connection and backend setup.';
  }
  return 'Unable to complete the request. Please try again.';
}
