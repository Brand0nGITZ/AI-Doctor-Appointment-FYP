import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:patient_app/features/chatbot/presentation/chat_screen.dart';

class _InterruptedChatbotService extends ChatbotService {
  _InterruptedChatbotService()
      : super(dio: Dio(), tokenProvider: () async => 'test-token');

  @override
  Stream<String> streamMessage({
    required String message,
    required List<ChatHistoryMessage> history,
  }) async* {
    yield 'Based on these symptoms, your';
    throw Exception('The AI response ended early. Please retry.');
  }
}

void main() {
  testWidgets('removes an interrupted assistant reply from the conversation',
      (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        home: ChatScreen(service: _InterruptedChatbotService()),
      ),
    );

    await tester.enterText(find.byType(TextField), 'Itchy groin');
    await tester.tap(find.byTooltip('Send symptoms'));
    await tester.pumpAndSettle();

    expect(find.text('Based on these symptoms, your'), findsNothing);
    expect(find.text('The AI response ended early. Please retry.'), findsOneWidget);
  });
}
