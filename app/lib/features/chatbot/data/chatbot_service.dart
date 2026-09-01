import 'package:dio/dio.dart';
import 'package:flutter/foundation.dart';

class ChatbotService {
  ChatbotService({Dio? dio}) : _dio = dio ?? Dio(_defaultOptions());

  final Dio _dio;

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

  Future<String> sendMessage(String message) async {
    try {
      final response = await _dio.post<Map<String, dynamic>>(
        '/api/ai/chat',
        data: {'message': message},
      );

      final reply = response.data?['reply'];
      if (reply is! String || reply.trim().isEmpty) {
        throw const FormatException('The backend returned an empty AI response.');
      }

      return reply.trim();
    } on DioException catch (error) {
      final status = error.response?.statusCode;
      if (status == 401 || status == 403) {
        throw Exception(
          'The prototype API is protected. Start Spring Boot with the prototype profile.',
        );
      }
      if (error.type == DioExceptionType.connectionError ||
          error.type == DioExceptionType.connectionTimeout) {
        throw Exception(
          'Cannot reach CareLink backend. Make sure Spring Boot is running on port 8080.',
        );
      }

      throw Exception('AI request failed${status == null ? '' : ' (HTTP $status)'}.');
    }
  }
}
