import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:patient_app/features/chatbot/presentation/triage_assessment_details.dart';

class ChatScreen extends StatefulWidget {
  const ChatScreen({super.key, this.service, this.resume});

  final ChatbotService? service;
  final ResumedTriageSession? resume;

  @override
  State<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends State<ChatScreen> {
  late final ChatbotService _chatbotService;
  final TextEditingController _messageController = TextEditingController();
  final FocusNode _messageFocusNode = FocusNode();
  final ScrollController _scrollController = ScrollController();
  final List<_ChatMessage> _messages = [];

  bool _isSending = false;
  bool _hasStartedReply = false;
  int? _sessionId;
  TriageCompleteness? _completeness;
  TriageResultData? _result;
  String? _queuedMessage;

  static const _initialPrompt = 'What symptoms are you experiencing today? '
      'You can describe everything in your own words, including more than one symptom.';

  @override
  void initState() {
    super.initState();
    _chatbotService = widget.service ?? ChatbotService();
    final resume = widget.resume;
    if (resume != null) {
      _sessionId = resume.sessionId;
      _messages.addAll(resume.messages.map((message) =>
          _ChatMessage(text: message.text, isMe: message.isPatient)));
    } else {
      _messages.add(const _ChatMessage(text: _initialPrompt, isMe: false));
    }
  }

  @override
  void dispose() {
    _messageController.dispose();
    _messageFocusNode.dispose();
    _scrollController.dispose();
    super.dispose();
  }

  Future<void> _sendMessage([
    String? quickReply,
    bool messageAlreadyAdded = false,
  ]) async {
    final message = (quickReply ?? _messageController.text).trim();
    if (message.isEmpty) return;
    if (_isSending) {
      if (!_hasStartedReply || _queuedMessage != null) return;
      setState(() {
        _messages.add(_ChatMessage(text: message, isMe: true));
        _queuedMessage = message;
        _messageController.clear();
      });
      _scrollToBottom();
      return;
    }

    setState(() {
      if (!messageAlreadyAdded) {
        _messages.add(_ChatMessage(text: message, isMe: true));
      }
      _isSending = true;
      _hasStartedReply = false;
      _messageController.clear();
    });
    _scrollToBottom();

    int? replyIndex;
    try {
      if (_sessionId == null) {
        final session = await _chatbotService.startSession();
        if (!mounted) return;
        setState(() => _sessionId = session.id);
      }
      await for (final event in _chatbotService.streamMessage(
        sessionId: _sessionId!,
        message: message,
      )) {
        if (!mounted) return;
        if (event is TriageTokenEvent) {
          final isFirstToken = replyIndex == null;
          setState(() {
            if (isFirstToken) {
              _messages.add(_ChatMessage(text: event.text, isMe: false));
              replyIndex = _messages.length - 1;
              _hasStartedReply = true;
            } else {
              final current = _messages[replyIndex!];
              _messages[replyIndex!] =
                  current.copyWith(text: current.text + event.text);
            }
          });
          if (isFirstToken) {
            _focusMessageField();
          }
          _scrollToBottom();
        } else if (event is TriageMetaEvent) {
          setState(() => _completeness = event.completeness);
        } else if (event is TriageResultReceivedEvent) {
          setState(() => _result = event.result);
        }
      }
      if (replyIndex == null) {
        throw Exception('The backend returned an empty AI response.');
      }
    } catch (error) {
      if (!mounted) return;
      setState(() {
        if (replyIndex != null && replyIndex! < _messages.length) {
          _messages.removeAt(replyIndex!);
        }
        _messages.add(_ChatMessage(
          text: error.toString().replaceFirst('Exception: ', ''),
          isMe: false,
          isError: true,
        ));
      });
    } finally {
      if (mounted) {
        final queuedMessage = _queuedMessage;
        setState(() {
          _isSending = false;
          _hasStartedReply = false;
          _queuedMessage = null;
        });
        if (_result == null && queuedMessage == null) {
          _focusMessageField();
        }
        _scrollToBottom();
        if (_result == null && queuedMessage != null) {
          unawaited(_sendMessage(queuedMessage, true));
        }
      }
    }
  }

  void _focusMessageField() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && _result == null) {
        _messageFocusNode.requestFocus();
      }
    });
  }

  void _scrollToBottom() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!_scrollController.hasClients) return;
      _scrollController.animateTo(
        _scrollController.position.maxScrollExtent,
        duration: const Duration(milliseconds: 250),
        curve: Curves.easeOut,
      );
    });
  }

  List<String> get _quickReplies {
    if (_messages.isEmpty || _isSending || _result != null) return [];
    final last = _messages.last;
    if (last.isMe) return [];
    return _completeness?.quickReplies ?? const [];
  }

  @override
  Widget build(BuildContext context) {
    final keyboardVisible = MediaQuery.viewInsetsOf(context).bottom > 0;
    final sendBlocked = _result != null ||
        (_isSending && (!_hasStartedReply || _queuedMessage != null));
    return Scaffold(
      body: SafeArea(
        child: Column(
          children: [
            Expanded(
              child: Align(
                alignment: Alignment.topCenter,
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 390),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 20),
                    child: Column(
                      children: [
                        CareLinkAppBar(
                          title: 'AI symptom triage',
                          onBack: () => context.pop(),
                          trailing: IconButton(
                            tooltip: 'Chat history',
                            onPressed: () => context.push('/chat/history'),
                            color: AppTheme.deepTeal,
                            icon: const Icon(Icons.history_rounded),
                          ),
                        ),
                        if (!keyboardVisible) ...[
                          const SizedBox(height: 4),
                          const _EmergencyWarning(),
                        ],
                        const SizedBox(height: 12),
                        Expanded(
                          child: ListView.builder(
                            controller: _scrollController,
                            padding: EdgeInsets.zero,
                            itemCount: _messages.length +
                                (_isSending && !_hasStartedReply ? 1 : 0),
                            itemBuilder: (context, index) {
                              if (_isSending &&
                                  !_hasStartedReply &&
                                  index == _messages.length) {
                                return const _TypingBubble();
                              }
                              final message = _messages[index];
                              return ChatMessageBubble(
                                text: message.text,
                                isMe: message.isMe,
                                isError: message.isError,
                              );
                            },
                          ),
                        ),
                        if (_result != null) ...[
                          const SizedBox(height: 8),
                          TriageResultTicket(
                            urgency: _result!.isEmergency
                                ? TriageResultData.emergency
                                : _result!.urgency,
                            summary: _result!.symptomSummary,
                            suggestedAction: _result!.suggestedAction,
                            specialist: _result!.specialist,
                            rationale: _result!.rationale,
                            symptoms: _result!.symptoms,
                            action: _result!.isEmergency
                                ? SizedBox(
                                    height: 52,
                                    child: ElevatedButton.icon(
                                      style: ElevatedButton.styleFrom(
                                        backgroundColor: AppTheme.redInk,
                                      ),
                                      onPressed: _showCall999Dialog,
                                      icon: const Icon(Icons.call_rounded,
                                          size: 20),
                                      label: const Text('Call 999 now'),
                                    ),
                                  )
                                : CareLinkPrimaryButton(
                                    label: 'Book an appointment',
                                    onPressed: () => context.go(
                                        '/book?triageSessionId=${_result!.sessionId}'),
                                  ),
                          ),
                        ] else if (_completeness != null &&
                            !keyboardVisible) ...[
                          const SizedBox(height: 8),
                          _ProgressCard(completeness: _completeness!),
                        ],
                        const SizedBox(height: 12),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            Container(
              decoration: const BoxDecoration(
                color: AppTheme.surfaceColor,
                border: Border(top: BorderSide(color: AppTheme.borderColor)),
              ),
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
              child: Center(
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 390),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      if (_quickReplies.isNotEmpty) ...[
                        SingleChildScrollView(
                          scrollDirection: Axis.horizontal,
                          child: Row(
                            children: [
                              for (final reply in _quickReplies)
                                Padding(
                                  padding: const EdgeInsets.only(right: 8),
                                  child: CareLinkPill(
                                    label: reply,
                                    selected: false,
                                    onTap: () => _sendMessage(reply),
                                  ),
                                ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 10),
                      ],
                      Row(
                        children: [
                          Expanded(
                            child: TextField(
                              controller: _messageController,
                              focusNode: _messageFocusNode,
                              // Home's symptom box opens a new chat ready to type.
                              autofocus: widget.resume == null,
                              enabled: _result == null,
                              readOnly: (_isSending && !_hasStartedReply) ||
                                  _queuedMessage != null,
                              minLines: 1,
                              maxLines: 3,
                              textInputAction: TextInputAction.send,
                              onSubmitted: (_) => _sendMessage(),
                              style: AppType.text(
                                color: AppTheme.textDark,
                                fontSize: 16,
                                height: 22 / 16,
                              ),
                              decoration: InputDecoration(
                                isDense: true,
                                filled: true,
                                fillColor: AppTheme.backgroundColor,
                                contentPadding: const EdgeInsets.symmetric(
                                    horizontal: 18, vertical: 14),
                                border: _composerBorder,
                                enabledBorder: _composerBorder,
                                disabledBorder: _composerBorder,
                                focusedBorder: _composerBorder.copyWith(
                                  borderSide: const BorderSide(
                                      color: AppTheme.deepTeal, width: 2),
                                ),
                                hintText: _result == null
                                    ? 'Type your answer…'
                                    : 'Assessment complete',
                                hintStyle: AppType.text(
                                  color: AppTheme.textMuted,
                                  fontSize: 16,
                                ),
                              ),
                            ),
                          ),
                          const SizedBox(width: 10),
                          IconButton.filled(
                            tooltip: 'Send symptoms',
                            onPressed: sendBlocked ? null : _sendMessage,
                            style: IconButton.styleFrom(
                              fixedSize: const Size.square(52),
                              backgroundColor: AppTheme.deepTeal,
                              foregroundColor: Colors.white,
                              disabledBackgroundColor: AppTheme.borderColor,
                              disabledForegroundColor: AppTheme.surfaceColor,
                            ),
                            icon: const Icon(Icons.arrow_forward_rounded),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  void _showCall999Dialog() {
    showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Emergency care'),
        content: const Text(
          'Please call 999 or go to the nearest emergency department now. '
          'Do not wait for this assessment.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Close'),
          ),
        ],
      ),
    );
  }
}

class _ChatMessage {
  const _ChatMessage({
    required this.text,
    required this.isMe,
    this.isError = false,
  });

  final String text;
  final bool isMe;
  final bool isError;

  _ChatMessage copyWith({String? text}) {
    return _ChatMessage(
      text: text ?? this.text,
      isMe: isMe,
      isError: isError,
    );
  }
}

final _composerBorder = OutlineInputBorder(
  borderRadius: BorderRadius.circular(999),
  borderSide: const BorderSide(color: AppTheme.borderColor),
);

class _EmergencyWarning extends StatelessWidget {
  const _EmergencyWarning();

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppTheme.redWash,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: const Color(0xFFEBC5C7)),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Icon(Icons.warning_amber_rounded,
              size: 22, color: AppTheme.redInk),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Emergency warning',
                  style: AppType.text(
                    color: AppTheme.redInk,
                    fontSize: 16,
                    fontWeight: FontWeight.w700,
                    height: 22 / 16,
                  ),
                ),
                Text(
                  'For chest pain, trouble breathing, severe bleeding, or collapse, call 999 now.',
                  style: AppType.text(
                    color: AppTheme.textDark,
                    fontSize: 15,
                    height: 20 / 15,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// One chat message; also used to replay past assessments in chat history.
class ChatMessageBubble extends StatelessWidget {
  const ChatMessageBubble({
    super.key,
    required this.text,
    required this.isMe,
    this.isError = false,
  });

  final String text;
  final bool isMe;
  final bool isError;

  @override
  Widget build(BuildContext context) {
    final bubble = Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      constraints: BoxConstraints(
        maxWidth: MediaQuery.sizeOf(context).width - (isMe ? 92 : 64),
      ),
      decoration: BoxDecoration(
        color: isError
            ? AppTheme.redWash
            : isMe
                ? AppTheme.deepTeal
                : AppTheme.surfaceColor,
        borderRadius: BorderRadius.circular(16),
        border: isMe
            ? null
            : Border.all(
                color: isError ? const Color(0xFFEBC5C7) : AppTheme.borderColor,
              ),
      ),
      child: Text(
        text,
        style: AppType.text(
          color: isMe ? Colors.white : AppTheme.textDark,
          fontSize: 16,
          height: 22 / 16,
        ),
      ),
    );
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Column(
        crossAxisAlignment:
            isMe ? CrossAxisAlignment.end : CrossAxisAlignment.start,
        children: [
          if (!isMe) ...[
            Text(
              isError ? 'Try again' : 'CareLink AI',
              style: AppType.text(
                color: isError ? AppTheme.redInk : AppTheme.textLight,
                fontSize: 14,
                fontWeight: FontWeight.w700,
                height: 18 / 14,
              ),
            ),
            const SizedBox(height: 4),
          ],
          bubble,
        ],
      ),
    );
  }
}

class _TypingBubble extends StatelessWidget {
  const _TypingBubble();

  @override
  Widget build(BuildContext context) {
    return Align(
      alignment: Alignment.centerLeft,
      child: Container(
        margin: const EdgeInsets.only(bottom: 12),
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: AppTheme.surfaceColor,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(color: AppTheme.borderColor),
        ),
        child: const SizedBox.square(
          dimension: 18,
          child: CircularProgressIndicator(strokeWidth: 2),
        ),
      ),
    );
  }
}

class _ProgressCard extends StatelessWidget {
  const _ProgressCard({required this.completeness});

  final TriageCompleteness completeness;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: AppTheme.tealWash,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Assessment progress: ${completeness.collectedFields.length}'
            '/${completeness.totalFields} details collected',
            style: AppType.text(
              color: AppTheme.deepTeal,
              fontSize: 15,
              fontWeight: FontWeight.w700,
              height: 20 / 15,
            ),
          ),
          if (completeness.missingFields.isNotEmpty) ...[
            const SizedBox(height: 8),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: [
                for (final field in completeness.missingFields)
                  Container(
                    padding:
                        const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                    decoration: BoxDecoration(
                      color: AppTheme.surfaceColor,
                      borderRadius: BorderRadius.circular(999),
                    ),
                    child: Text(
                      'Missing: $field',
                      style: AppType.text(
                        color: AppTheme.textLight,
                        fontSize: 13,
                      ),
                    ),
                  ),
              ],
            ),
          ],
        ],
      ),
    );
  }
}

/// A finished assessment as a ticket: suggested care, urgency stamp and the
/// reasoning behind it. Used live in the chat and when replaying history.
class TriageResultTicket extends StatelessWidget {
  const TriageResultTicket({
    super.key,
    required this.urgency,
    required this.summary,
    required this.suggestedAction,
    required this.specialist,
    required this.rationale,
    required this.symptoms,
    this.action,
  });

  final String? urgency;
  final String summary;
  final String suggestedAction;
  final String specialist;
  final String? rationale;
  final List<TriageSymptom> symptoms;
  final Widget? action;

  bool get _emergency => urgency == TriageResultData.emergency;

  @override
  Widget build(BuildContext context) {
    final urgent = urgency == TriageResultData.urgent;
    final stamp = CareLinkStamp(
      label: _emergency
          ? 'Emergency care needed'
          : urgent
              ? 'Urgent'
              : 'Routine',
      tone: _emergency
          ? StampTone.red
          : urgent
              ? StampTone.amber
              : StampTone.teal,
    );
    final title = Text(
      specialist.isNotEmpty ? 'Suggested care: $specialist' : suggestedAction,
      style: AppType.text(
        color: AppTheme.textDark,
        fontSize: 20,
        fontWeight: FontWeight.w700,
        height: 26 / 20,
      ),
    );
    final body = AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );
    return CareLinkTicket(
      bandTitle: 'Symptom assessment result',
      bandColor: _emergency ? AppTheme.redInk : AppTheme.deepTeal,
      stub: const Text('Suggestion only, not a medical diagnosis.'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          // The long emergency stamp gets its own line.
          if (_emergency) ...[
            Align(alignment: Alignment.centerLeft, child: stamp),
            const SizedBox(height: 10),
            title,
          ] else
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(child: title),
                const SizedBox(width: 12),
                stamp,
              ],
            ),
          if (summary.isNotEmpty) ...[
            const SizedBox(height: 6),
            Text(summary, style: body),
          ],
          if (specialist.isNotEmpty && suggestedAction.isNotEmpty) ...[
            const SizedBox(height: 6),
            Text(
              suggestedAction,
              style: body.copyWith(
                color: AppTheme.textDark,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
          TriageAssessmentDetails(rationale: rationale, symptoms: symptoms),
          if (action != null) ...[
            const SizedBox(height: 4),
            action!,
          ],
        ],
      ),
    );
  }
}
