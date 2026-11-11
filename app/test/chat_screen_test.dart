import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:patient_app/features/chatbot/presentation/chat_screen.dart';

class _InterruptedChatbotService extends ChatbotService {
  _InterruptedChatbotService()
      : super(dio: Dio(), tokenProvider: () async => 'test-token');

  @override
  Future<TriageSession> startSession() async =>
      const TriageSession(id: 42, initialPrompt: 'Test prompt');

  @override
  Stream<TriageStreamEvent> streamMessage({
    required int sessionId,
    required String message,
  }) async* {
    yield const TriageTokenEvent('Based on these symptoms, your');
    throw Exception('The AI response ended early. Please retry.');
  }
}

class _CompletingChatbotService extends ChatbotService {
  _CompletingChatbotService()
      : super(dio: Dio(), tokenProvider: () async => 'test-token');

  @override
  Future<TriageSession> startSession() async =>
      const TriageSession(id: 42, initialPrompt: 'Test prompt');

  @override
  Stream<TriageStreamEvent> streamMessage({
    required int sessionId,
    required String message,
  }) async* {
    yield const TriageTokenEvent(
        'Thank you. I have everything I need to finish the assessment.');
    yield const TriageMetaEvent(TriageCompleteness(
      collectedFields: [
        'symptom',
        'duration',
        'severity',
        'progression',
        'red flags',
        'medical context'
      ],
      missingFields: [],
      interviewComplete: true,
    ));
    yield const TriageResultReceivedEvent(TriageResultData(
      sessionId: 42,
      urgency: TriageResultData.urgent,
      symptomSummary: 'Headache for 2 days, moderate severity.',
      suggestedAction: 'See a doctor within 24 hours.',
      specialist: 'General Practitioner',
      rationale: 'Persistent moderate headache without red flags.',
      symptoms: [
        TriageSymptom(
            name: 'headache',
            status: TriageSymptom.present,
            primary: true,
            duration: '2 days'),
        TriageSymptom(name: 'vision changes', status: TriageSymptom.denied),
      ],
    ));
    yield const TriageStreamDoneEvent();
  }
}

class _DelayedPostProcessingChatbotService extends ChatbotService {
  _DelayedPostProcessingChatbotService()
      : super(dio: Dio(), tokenProvider: () async => 'test-token');

  final postProcessing = Completer<void>();
  final sentMessages = <String>[];

  @override
  Future<TriageSession> startSession() async =>
      const TriageSession(id: 42, initialPrompt: 'Test prompt');

  @override
  Stream<TriageStreamEvent> streamMessage({
    required int sessionId,
    required String message,
  }) async* {
    sentMessages.add(message);
    if (sentMessages.length > 1) {
      yield const TriageTokenEvent('Has it been getting worse?');
      yield const TriageStreamDoneEvent();
      return;
    }
    yield const TriageTokenEvent('How severe is the pain from 0 to 10?');
    await postProcessing.future;
    yield const TriageMetaEvent(TriageCompleteness(
      collectedFields: ['symptom'],
      missingFields: ['severity'],
      interviewComplete: false,
    ));
    yield const TriageStreamDoneEvent();
  }
}

void main() {
  testWidgets('hides assessment progress while the keyboard is open',
      (tester) async {
    final service = _DelayedPostProcessingChatbotService();
    service.postProcessing.complete();
    await tester.pumpWidget(
      MediaQuery(
        data: const MediaQueryData(
          size: Size(390, 800),
          viewInsets: EdgeInsets.only(bottom: 300),
        ),
        child: MaterialApp(home: ChatScreen(service: service)),
      ),
    );

    await tester.enterText(find.byType(TextField), 'Headache');
    await tester.tap(find.byTooltip('Send symptoms'));
    await tester.pumpAndSettle();

    expect(find.textContaining('Assessment progress:'), findsNothing);
    expect(find.text('How severe is the pain from 0 to 10?'), findsOneWidget);
  });

  testWidgets('allows typing the next answer while metadata is processed',
      (tester) async {
    final service = _DelayedPostProcessingChatbotService();
    await tester.pumpWidget(MaterialApp(home: ChatScreen(service: service)));

    await tester.enterText(find.byType(TextField), 'Headache');
    await tester.tap(find.byTooltip('Send symptoms'));
    await tester.pump();
    await tester.pump();

    expect(find.text('How severe is the pain from 0 to 10?'), findsOneWidget);
    await tester.enterText(find.byType(TextField), '7');
    expect(find.text('7'), findsOneWidget);
    final sendButton = find.widgetWithIcon(
      IconButton,
      Icons.arrow_forward_rounded,
    );
    expect(tester.widget<IconButton>(sendButton).onPressed, isNotNull);
    await tester.tap(sendButton);
    await tester.pump();

    service.postProcessing.complete();
    await tester.pumpAndSettle();
    expect(service.sentMessages, ['Headache', '7']);
    expect(find.text('Has it been getting worse?'), findsOneWidget);
  });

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
    expect(find.text('The AI response ended early. Please retry.'),
        findsOneWidget);
  });

  testWidgets(
      'shows structured result with booking CTA when assessment completes',
      (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
      MaterialApp(
        home: ChatScreen(service: _CompletingChatbotService()),
      ),
    );

    await tester.enterText(find.byType(TextField), 'Headache for 2 days');
    await tester.tap(find.byTooltip('Send symptoms'));
    await tester.pumpAndSettle();

    expect(find.text('URGENT'), findsOneWidget);
    expect(
        find.text('Headache for 2 days, moderate severity.'), findsOneWidget);
    expect(find.text('See a doctor within 24 hours.'), findsOneWidget);
    expect(find.text('Book an appointment'), findsOneWidget);
    expect(find.text('Assessment complete'), findsOneWidget);

    await tester.tap(find.text('Why this result'));
    await tester.pumpAndSettle();
    expect(find.text('Persistent moderate headache without red flags.'),
        findsOneWidget);
    expect(find.text('Headache'), findsOneWidget);
    expect(find.text('2 days'), findsOneWidget);
    expect(find.text('Ruled out'), findsOneWidget);
    expect(find.text('Vision changes'), findsOneWidget);

    expect(find.byTooltip('Send symptoms'), findsOneWidget);
    final sendButton = find.widgetWithIcon(
      IconButton,
      Icons.arrow_forward_rounded,
    );
    expect(
      tester.widget<IconButton>(sendButton).onPressed,
      isNull,
    );
  });
}
