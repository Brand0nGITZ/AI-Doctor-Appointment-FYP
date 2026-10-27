import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import 'package:flutter/foundation.dart';

class TriageSession {
  const TriageSession({required this.id, required this.initialPrompt});

  final int id;
  final String initialPrompt;
}

class ResumedTriageSession {
  const ResumedTriageSession({
    required this.sessionId,
    required this.messages,
    required this.status,
  });

  final int sessionId;
  final String status;
  final List<TriageSessionMessage> messages;
}

class TriageSessionMessage {
  const TriageSessionMessage({required this.isPatient, required this.text});

  final bool isPatient;
  final String text;
}

class TriageCompleteness {
  const TriageCompleteness({
    required this.collectedFields,
    required this.missingFields,
    required this.interviewComplete,
    this.phase = 'COLLECTING',
    this.quickReplies = const [],
  });

  final List<String> collectedFields;
  final List<String> missingFields;
  final bool interviewComplete;
  final String phase;
  final List<String> quickReplies;

  int get totalFields => collectedFields.length + missingFields.length;
}

/// One entry of the symptom profile compiled during the interview.
class TriageSymptom {
  const TriageSymptom({
    required this.name,
    required this.status,
    this.primary = false,
    this.duration,
    this.severity,
    this.progression,
  });

  static const present = 'PRESENT';
  static const denied = 'DENIED';

  final String name;
  final String status;
  final bool primary;
  final String? duration;
  final String? severity;
  final String? progression;

  /// Short facts such as "2 weeks • mild • worsening".
  String get detail => [duration, severity, progression]
      .whereType<String>()
      .where((value) => value.trim().isNotEmpty)
      .join(' • ');

  static List<TriageSymptom> listFromJson(Object? value) {
    if (value is! List) return const [];
    return value
        .whereType<Map<String, dynamic>>()
        .where((item) => item['name'] is String)
        .map((item) => TriageSymptom(
              name: item['name'] as String,
              status: item['status'] as String? ?? 'UNCERTAIN',
              primary: item['primary'] as bool? ?? false,
              duration: item['duration'] as String?,
              severity: item['severity'] as String?,
              progression: item['progression'] as String?,
            ))
        .toList(growable: false);
  }
}

class TriageResultData {
  const TriageResultData({
    required this.sessionId,
    required this.urgency,
    required this.symptomSummary,
    required this.suggestedAction,
    required this.specialist,
    this.rationale,
    this.symptoms = const [],
  });

  static const emergency = 'EMERGENCY';
  static const urgent = 'URGENT';
  static const routine = 'ROUTINE';

  final int sessionId;
  final String urgency;
  final String symptomSummary;
  final String suggestedAction;
  final String specialist;
  final String? rationale;
  final List<TriageSymptom> symptoms;

  bool get isEmergency => urgency == emergency;
}

class TriageSessionSummary {
  const TriageSessionSummary({
    required this.sessionId,
    required this.status,
    required this.startedAt,
    required this.urgencyLevel,
    required this.symptomSummary,
    required this.preview,
  });

  final int sessionId;
  final String status;
  final DateTime startedAt;
  final String? urgencyLevel;
  final String? symptomSummary;
  final String preview;

  bool get isActive => status == 'ACTIVE';
}

class TriageSessionDetail {
  const TriageSessionDetail({
    required this.sessionId,
    required this.status,
    required this.urgencyLevel,
    required this.symptomSummary,
    required this.suggestedAction,
    required this.specialist,
    required this.messages,
    this.rationale,
    this.symptoms = const [],
  });

  final int sessionId;
  final String status;
  final String? urgencyLevel;
  final String? symptomSummary;
  final String? suggestedAction;
  final String? specialist;
  final String? rationale;
  final List<TriageSymptom> symptoms;
  final List<TriageSessionMessage> messages;
}

sealed class TriageStreamEvent {
  const TriageStreamEvent();
}

class TriageTokenEvent extends TriageStreamEvent {
  const TriageTokenEvent(this.text);

  final String text;
}

class TriageMetaEvent extends TriageStreamEvent {
  const TriageMetaEvent(this.completeness);

  final TriageCompleteness completeness;
}

class TriageResultReceivedEvent extends TriageStreamEvent {
  const TriageResultReceivedEvent(this.result);

  final TriageResultData result;
}

class TriageStreamDoneEvent extends TriageStreamEvent {
  const TriageStreamDoneEvent();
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

  Future<TriageSession> startSession() async {
    try {
      final token = await _requiredToken();
      final response = await _dio.post<Map<String, dynamic>>(
        '/api/v1/triage/chats',
        options: Options(headers: {'Authorization': 'Bearer $token'}),
      );
      final data = response.data;
      final sessionId = data?['sessionId'];
      final initialPrompt = data?['initialPrompt'];
      if (sessionId is! num || initialPrompt is! String) {
        throw const FormatException(
            'The backend returned an invalid triage session.');
      }
      return TriageSession(id: sessionId.toInt(), initialPrompt: initialPrompt);
    } on DioException catch (error) {
      throw _requestException(error);
    } on FormatException {
      throw Exception('The backend returned an invalid triage session.');
    }
  }

  Future<List<TriageSessionSummary>> fetchSessions() async {
    final data = await _getAuthorizedJson('/api/v1/triage/chats');
    if (data is! List) {
      throw const FormatException(
          'The backend returned an invalid chat history.');
    }
    return data
        .map((item) => _sessionSummary(item as Map<String, dynamic>))
        .toList();
  }

  Future<TriageSessionDetail> fetchSessionDetail(int sessionId) async {
    final data = await _getAuthorizedJson('/api/v1/triage/chats/$sessionId');
    if (data is! Map<String, dynamic>) {
      throw const FormatException(
          'The backend returned an invalid triage session.');
    }
    final messages = (data['messages'] as List? ?? [])
        .map((message) => _sessionMessage(message as Map<String, dynamic>))
        .toList();
    return TriageSessionDetail(
      sessionId: (data['sessionId'] as num?)?.toInt() ?? sessionId,
      status: data['status'] as String? ?? 'ACTIVE',
      urgencyLevel: data['urgencyLevel'] as String?,
      symptomSummary: data['symptomSummary'] as String?,
      suggestedAction: data['suggestedAction'] as String?,
      specialist: data['specialist'] as String?,
      rationale: data['rationale'] as String?,
      symptoms: TriageSymptom.listFromJson(data['symptoms']),
      messages: messages,
    );
  }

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

  Stream<TriageStreamEvent> streamMessage({
    required int sessionId,
    required String message,
  }) async* {
    try {
      final token = await _requiredToken();

      final response = await _dio.post<ResponseBody>(
        '/api/v1/triage/chats/$sessionId/messages/stream',
        data: {'messageText': message},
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
        if (data is! Map<String, dynamic>) continue;

        if (eventName == 'token') {
          final text = data['text'];
          if (text is String && text.isNotEmpty) {
            reply.write(text);
            yield TriageTokenEvent(text);
          }
        } else if (eventName == 'meta') {
          final completeness = _completeness(data);
          if (completeness != null) {
            yield TriageMetaEvent(completeness);
          }
        } else if (eventName == 'result') {
          final result = _result(data);
          if (result != null) {
            yield TriageResultReceivedEvent(result);
          }
        } else if (eventName == 'done') {
          streamCompleted = true;
          yield const TriageStreamDoneEvent();
        } else if (eventName == 'error') {
          final text = data['text'];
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
      throw _requestException(error);
    } on FormatException {
      throw Exception('The backend returned an invalid AI stream.');
    }
  }

  Future<Object> _getAuthorizedJson(String path) async {
    try {
      final token = await _requiredToken();
      final response = await _dio.get<Object>(
        path,
        options: Options(headers: {'Authorization': 'Bearer $token'}),
      );
      return response.data as Object;
    } on DioException catch (error) {
      throw _requestException(error);
    }
  }

  TriageSessionSummary _sessionSummary(Map<String, dynamic> data) {
    final sessionId = data['sessionId'];
    final status = data['status'] as String? ?? 'ACTIVE';
    final startedAt = DateTime.tryParse(data['startedAt'] as String? ?? '');
    if (sessionId is! num || startedAt == null) {
      throw const FormatException('Invalid triage session.');
    }
    return TriageSessionSummary(
      sessionId: sessionId.toInt(),
      status: status,
      startedAt: startedAt.toLocal(),
      urgencyLevel: data['urgencyLevel'] as String?,
      symptomSummary: data['symptomSummary'] as String?,
      preview: data['preview'] as String? ?? 'Symptom assessment',
    );
  }

  TriageSessionMessage _sessionMessage(Map<String, dynamic> data) {
    return TriageSessionMessage(
      isPatient: data['senderType'] == 'PATIENT',
      text: data['text'] as String? ?? '',
    );
  }

  TriageCompleteness? _completeness(Map<String, dynamic> data) {
    final collected = data['collectedFields'];
    final missing = data['missingFields'];
    if (collected is! List || missing is! List) return null;
    return TriageCompleteness(
      collectedFields: collected.cast<String>(),
      missingFields: missing.cast<String>(),
      interviewComplete: data['interviewComplete'] as bool? ?? false,
      phase: data['phase'] as String? ?? 'COLLECTING',
      quickReplies: (data['quickReplies'] as List?)
              ?.whereType<String>()
              .take(4)
              .toList(growable: false) ??
          const [],
    );
  }

  TriageResultData? _result(Map<String, dynamic> data) {
    final sessionId = data['sessionId'];
    final urgency = data['urgency'];
    if (sessionId is! num || urgency is! String) return null;
    return TriageResultData(
      sessionId: sessionId.toInt(),
      urgency: urgency,
      symptomSummary: data['symptomSummary'] as String? ?? '',
      suggestedAction: data['suggestedAction'] as String? ?? '',
      specialist: data['specialist'] as String? ?? '',
      rationale: data['rationale'] as String?,
      symptoms: TriageSymptom.listFromJson(data['symptoms']),
    );
  }

  Future<String> _requiredToken() async {
    final token = await _tokenProvider();
    if (token == null || token.isEmpty) {
      throw Exception('Please sign in before using symptom triage.');
    }
    return token;
  }

  Exception _requestException(DioException error) {
    final status = error.response?.statusCode;
    if (status == 401) {
      return Exception(
          'Your Firebase session expired. Sign in again and retry.');
    }
    if (status == 403) {
      return Exception(
        'The backend triage route is unavailable. Restart the updated Spring Boot server.',
      );
    }
    if (status == 409) {
      return Exception(
        'Complete patient registration before starting symptom triage.',
      );
    }
    if (error.type == DioExceptionType.connectionError ||
        error.type == DioExceptionType.connectionTimeout) {
      return Exception(
        'Cannot reach CareLink backend. Check the configured API port.',
      );
    }
    if (error.type == DioExceptionType.receiveTimeout ||
        error.type == DioExceptionType.sendTimeout) {
      return Exception(
        'The triage service is taking too long to respond. Please try again.',
      );
    }
    return Exception(
      'Triage request failed${status == null ? '' : ' (HTTP $status)'}.',
    );
  }

  bool _isCompleteReply(String reply) {
    final trimmed = reply.trimRight();
    return trimmed.isNotEmpty &&
        // Includes full-width punctuation used by Chinese replies.
        RegExp(r'''[.!?。！？]["')\]」”]?$''').hasMatch(trimmed);
  }
}
