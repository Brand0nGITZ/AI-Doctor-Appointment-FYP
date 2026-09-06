import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:flutter/foundation.dart';

class ChatHistoryMessage {
  const ChatHistoryMessage({required this.role, required this.text});

  final String role;
  final String text;

  Map<String, String> toJson() => {'role': role, 'text': text};
}

class ChatbotService {
  ChatbotService({
    Dio? dio,
    FirebaseAuth? firebaseAuth,
    Future<String?> Function()? tokenProvider,
  })  : _dio = dio ?? Dio(_defaultOptions()),
        _tokenProvider = tokenProvider ??
            (() async => (firebaseAuth ?? FirebaseAuth.instance)
                .currentUser
                ?.getIdToken());

  final Dio _dio;
  final Future<String?> Function() _tokenProvider;

  static BaseOptions _defaultOptions() {
    const configuredUrl = String.fromEnvironment('API_BASE_URL');

    String baseUrl;
    if (configuredUrl.isNotEmpty) {
      baseUrl = configuredUrl;
    } else if (!kIsWeb && defaultTargetPlatform == TargetPlatform.android) {
      baseUrl = 'http://10.0.2.2:8080';
    } else {
      baseUrl = 'http://localhost:8080';
    }

    return BaseOptions(
      baseUrl: baseUrl,
      connectTimeout: const Duration(seconds: 10),
      receiveTimeout: const Duration(seconds: 60),
      headers: const {'Content-Type': 'application/json'},
    );
  }

  Stream<String> streamMessage({
    required String message,
    required List<ChatHistoryMessage> history,
  }) async* {
    try {
      final token = await _tokenProvider();
      if (token == null || token.isEmpty) {
        throw Exception('Please sign in before using symptom triage.');
      }

      final response = await _dio.post<ResponseBody>(
        '/api/ai/chat/stream',
        data: {
          'message': message,
          'history': history.map((entry) => entry.toJson()).toList(),
        },
        options: Options(
          responseType: ResponseType.stream,
          headers: {
            'Accept': 'text/event-stream',
            'Authorization': 'Bearer $token',
          },
        ),
      );

      final body = response.data;
      if (body == null) {
        throw const FormatException('The backend returned an empty AI stream.');
      }

      String eventName = '';
      var streamCompleted = false;
      final reply = StringBuffer();
      await for (final line in body.stream
          .cast<List<int>>()
          .transform(utf8.decoder)
          .transform(const LineSplitter())) {
        if (line.startsWith('event:')) {
          eventName = line.substring(6).trim();
          continue;
        }
        if (!line.startsWith('data:')) continue;

        final data = jsonDecode(line.substring(5).trim());
        final text = data is Map<String, dynamic> ? data['text'] : null;
        if (eventName == 'token' && text is String && text.isNotEmpty) {
          reply.write(text);
          yield text;
        } else if (eventName == 'done') {
          streamCompleted = true;
        } else if (eventName == 'error') {
          throw Exception(
            text is String && text.isNotEmpty
                ? text
                : 'The AI response could not be completed.',
          );
        }
      }
      if (!streamCompleted) {
        throw const FormatException('The AI stream ended without completion.');
      }
      if (!_isCompleteReply(reply.toString())) {
        throw Exception('The AI response ended early. Please retry.');
      }
    } on DioException catch (error) {
      final status = error.response?.statusCode;
      if (status == 401) {
        throw Exception(
          'Your Firebase session expired. Sign in again and retry.',
        );
      }
      if (status == 403) {
        throw Exception(
          'The backend AI route is unavailable. Restart the updated Spring Boot server.',
        );
      }
      if (error.type == DioExceptionType.connectionError ||
          error.type == DioExceptionType.connectionTimeout) {
        throw Exception(
          'Cannot reach CareLink backend. Make sure Spring Boot is running on port 8080.',
        );
      }

      throw Exception(
          'AI request failed${status == null ? '' : ' (HTTP $status)'}.');
    } on FormatException {
      throw Exception('The backend returned an invalid AI stream.');
    }
  }

  bool _isCompleteReply(String reply) {
    final trimmed = reply.trimRight();
    return trimmed.isNotEmpty && RegExp(r'''[.!?]["')\]]?$''').hasMatch(trimmed);
  }
}
