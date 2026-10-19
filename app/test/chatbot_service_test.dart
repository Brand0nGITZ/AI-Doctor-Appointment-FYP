import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';

/// Replies to every request with the given server-sent-event body.
class _SseAdapter implements HttpClientAdapter {
  _SseAdapter(this.body);

  final String body;

  @override
  Future<ResponseBody> fetch(RequestOptions options,
      Stream<Uint8List>? requestStream, Future<void>? cancelFuture) async {
    return ResponseBody(
      Stream.value(Uint8List.fromList(utf8.encode(body))),
      200,
      headers: {
        Headers.contentTypeHeader: ['text/event-stream'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

ChatbotService _serviceReplying(String reply) {
  final sse = 'event:token\ndata:${jsonEncode({'text': reply})}\n\n'
      'event:done\ndata:{"text":""}\n\n';
  final dio = Dio(BaseOptions(baseUrl: 'http://test'))
    ..httpClientAdapter = _SseAdapter(sse);
  return ChatbotService(dio: dio, tokenProvider: () async => 'token');
}

void main() {
  test('accepts a reply ending with full-width Chinese punctuation', () async {
    final events = await _serviceReplying('您的皮疹有扩散吗？')
        .streamMessage(sessionId: 1, message: '皮肤很痒')
        .toList();

    expect(events.whereType<TriageTokenEvent>().single.text, '您的皮疹有扩散吗？');
    expect(events.last, isA<TriageStreamDoneEvent>());
  });

  test('still rejects a reply that was cut off mid-sentence', () async {
    expect(
      _serviceReplying('Is the rash spreading or')
          .streamMessage(sessionId: 1, message: 'rash')
          .toList(),
      throwsA(isA<Exception>()),
    );
  });
}
