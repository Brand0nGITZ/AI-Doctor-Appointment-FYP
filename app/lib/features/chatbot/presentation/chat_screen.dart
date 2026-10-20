import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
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
    return Scaffold(
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 390),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
              child: Column(
                children: [
                  CareLinkAppBar(
                    title: 'AI symptom triage',
                    onBack: () => context.pop(),
                    trailing: IconButton(
                      tooltip: 'Chat history',
                      onPressed: () => context.push('/chat/history'),
                      icon: const Icon(Icons.history_rounded),
                    ),
                  ),
                  if (!keyboardVisible) ...[
                    const SizedBox(height: 12),
                    Container(
                      width: double.infinity,
                      constraints: const BoxConstraints(minHeight: 82),
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 12,
                      ),
                      decoration: BoxDecoration(
                        color: const Color(0xFFFFFBEB),
                        borderRadius: BorderRadius.circular(14),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Emergency warning',
                            style: GoogleFonts.inter(
                              color: const Color(0xFFB45309),
                              fontSize: 14,
                              fontWeight: FontWeight.w500,
                              height: 20 / 14,
                            ),
                          ),
                          const SizedBox(height: 5),
                          Text(
                            'For chest pain, trouble breathing, severe bleeding, or collapse, call 999 now.',
                            style: GoogleFonts.inter(
                              color: AppTheme.textDark,
                              fontSize: 12,
                              fontWeight: FontWeight.w500,
                              height: 16 / 12,
                              letterSpacing: 0.2,
                            ),
                          ),
                        ],
                      ),
                    ),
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
                    _ResultCard(
                      result: _result!,
                      onBookAppointment: () => context.go(
                          '/book?triageSessionId=${_result!.sessionId}'),
                      onCallEmergency: _showCall999Dialog,
                    ),
                  ] else if (_completeness != null && !keyboardVisible) ...[
                    const SizedBox(height: 8),
                    _ProgressCard(completeness: _completeness!),
                  ],
                  if (_quickReplies.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: Row(
                        children: _quickReplies
                            .map(
                              (reply) => Padding(
                                padding: const EdgeInsets.only(right: 18),
                                child: InkWell(
                                  onTap: () => _sendMessage(reply),
                                  child: Text(
                                    reply,
                                    style: GoogleFonts.inter(
                                      color: AppTheme.brandText,
                                      fontSize: 12,
                                      fontWeight: FontWeight.w600,
                                      height: 16 / 12,
                                      letterSpacing: 0.2,
                                    ),
                                  ),
                                ),
                              ),
                            )
                            .toList(),
                      ),
                    ),
                  ],
                  const SizedBox(height: 12),
                  Container(
                    height: 58,
                    padding: const EdgeInsets.fromLTRB(16, 4, 8, 4),
                    decoration: BoxDecoration(
                      color: AppTheme.surfaceColor,
                      border: Border.all(color: AppTheme.borderColor),
                      borderRadius: BorderRadius.circular(20),
                    ),
                    child: Row(
                      children: [
                        Expanded(
                          child: TextField(
                            controller: _messageController,
                            focusNode: _messageFocusNode,
                            enabled: _result == null,
                            readOnly: (_isSending && !_hasStartedReply) ||
                                _queuedMessage != null,
                            minLines: 1,
                            maxLines: 2,
                            textInputAction: TextInputAction.send,
                            onSubmitted: (_) => _sendMessage(),
                            style: GoogleFonts.inter(
                              color: AppTheme.textDark,
                              fontSize: 14,
                              height: 20 / 14,
                            ),
                            decoration: InputDecoration.collapsed(
                              hintText: _result == null
                                  ? 'Type your answer…'
                                  : 'Assessment complete',
                              hintStyle: GoogleFonts.inter(
                                color: AppTheme.textMuted,
                                fontSize: 14,
                              ),
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        SizedBox.square(
                          dimension: 40,
                          child: IconButton.filled(
                            tooltip: 'Send symptoms',
                            onPressed: _result != null ||
                                    (_isSending &&
                                        (!_hasStartedReply ||
                                            _queuedMessage != null))
                                ? null
                                : _sendMessage,
                            padding: EdgeInsets.zero,
                            icon: const Icon(Icons.arrow_upward_rounded,
                                size: 20),
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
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
    final isAssistant = !isMe;
    final backgroundColor = isError
        ? const Color(0xFFFEF2F2)
        : isMe
            ? AppTheme.primaryTeal
            : AppTheme.surfaceColor;
    return Align(
      alignment: isMe ? Alignment.centerRight : Alignment.centerLeft,
      child: Container(
        margin: const EdgeInsets.only(bottom: 12),
        padding: const EdgeInsets.all(14),
        constraints: BoxConstraints(
          maxWidth:
              MediaQuery.sizeOf(context).width - (isMe ? 104 : 70),
        ),
        decoration: BoxDecoration(
          color: backgroundColor,
          borderRadius: BorderRadius.circular(16),
          border: isAssistant
              ? Border.all(
                  color: isError
                      ? const Color(0xFFFECACA)
                      : AppTheme.borderColor,
                )
              : null,
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (isAssistant) ...[
              Text(
                isError ? 'TRY AGAIN' : 'CARELINK AI',
                style: GoogleFonts.inter(
                  color: isError
                      ? AppTheme.errorColor
                      : AppTheme.brandText,
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  height: 16 / 12,
                  letterSpacing: 0.2,
                ),
              ),
              const SizedBox(height: 6),
            ],
            Text(
              text,
              style: GoogleFonts.inter(
                color: isMe ? Colors.white : AppTheme.textDark,
                fontSize: 14,
                height: 20 / 14,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _TypingBubble extends StatelessWidget {
  const _TypingBubble();

  @override
  Widget build(BuildContext context) {
    return const Align(
      alignment: Alignment.centerLeft,
      child: Padding(
        padding: EdgeInsets.only(bottom: 12),
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: AppTheme.surfaceColor,
            borderRadius: BorderRadius.all(Radius.circular(16)),
          ),
          child: Padding(
            padding: EdgeInsets.all(14),
            child: SizedBox.square(
              dimension: 18,
              child: CircularProgressIndicator(strokeWidth: 2),
            ),
          ),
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
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
      decoration: BoxDecoration(
        color: const Color(0xFFE8F8F6),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Assessment progress: ${completeness.collectedFields.length}'
            '/${completeness.totalFields} details collected',
            style: GoogleFonts.inter(
              color: AppTheme.brandText,
              fontSize: 12,
              fontWeight: FontWeight.w600,
              height: 16 / 12,
            ),
          ),
          if (completeness.missingFields.isNotEmpty) ...[
            const SizedBox(height: 6),
            Wrap(
              spacing: 6,
              runSpacing: 6,
              children: completeness.missingFields
                  .map(
                    (field) => Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 8, vertical: 3),
                      decoration: BoxDecoration(
                        color: Colors.white,
                        borderRadius: BorderRadius.circular(8),
                      ),
                      child: Text(
                        'Missing: $field',
                        style: GoogleFonts.inter(
                          color: AppTheme.textMuted,
                          fontSize: 10,
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                    ),
                  )
                  .toList(),
            ),
          ],
        ],
      ),
    );
  }
}

class _ResultCard extends StatelessWidget {
  const _ResultCard({
    required this.result,
    required this.onBookAppointment,
    required this.onCallEmergency,
  });

  final TriageResultData result;
  final VoidCallback onBookAppointment;
  final VoidCallback onCallEmergency;

  Color get _urgencyColor {
    if (result.isEmergency) return const Color(0xFFB91C1C);
    if (result.urgency == TriageResultData.urgent) {
      return const Color(0xFFB45309);
    }
    return const Color(0xFF16A34A);
  }

  Color get _urgencyBackground {
    if (result.isEmergency) return const Color(0xFFFEF2F2);
    if (result.urgency == TriageResultData.urgent) {
      return const Color(0xFFFFFBEB);
    }
    return const Color(0xFFECFDF5);
  }

  String get _urgencyLabel {
    if (result.isEmergency) return 'EMERGENCY CARE NEEDED';
    if (result.urgency == TriageResultData.urgent) return 'URGENT';
    return 'ROUTINE';
  }

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: _urgencyBackground,
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: _urgencyColor.withValues(alpha: 0.35)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'SYMPTOM ASSESSMENT RESULT',
            style: GoogleFonts.inter(
              color: AppTheme.textMuted,
              fontSize: 10,
              fontWeight: FontWeight.w600,
              letterSpacing: 0.6,
              height: 14 / 10,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            _urgencyLabel,
            style: GoogleFonts.outfit(
              color: _urgencyColor,
              fontSize: 20,
              fontWeight: FontWeight.w700,
              height: 26 / 20,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            result.symptomSummary,
            style: GoogleFonts.inter(
              color: AppTheme.textDark,
              fontSize: 13,
              height: 18 / 13,
            ),
          ),
          const SizedBox(height: 8),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(Icons.recommend_rounded, size: 16, color: _urgencyColor),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  result.suggestedAction,
                  style: GoogleFonts.inter(
                    color: AppTheme.textDark,
                    fontSize: 13,
                    fontWeight: FontWeight.w600,
                    height: 18 / 13,
                  ),
                ),
              ),
            ],
          ),
          if (result.specialist.isNotEmpty) ...[
            const SizedBox(height: 6),
            Text(
              'Suggested care: ${result.specialist}',
              style: GoogleFonts.inter(
                color: AppTheme.textMuted,
                fontSize: 11,
                fontWeight: FontWeight.w500,
              ),
            ),
          ],
          const SizedBox(height: 12),
          TriageAssessmentDetails(
            rationale: result.rationale,
            symptoms: result.symptoms,
          ),
          const SizedBox(height: 8),
          SizedBox(
            width: double.infinity,
            child: result.isEmergency
                ? FilledButton.icon(
                    style: FilledButton.styleFrom(
                      backgroundColor: _urgencyColor,
                    ),
                    onPressed: onCallEmergency,
                    icon: const Icon(Icons.call_rounded, size: 16),
                    label: const Text('Call 999 now'),
                  )
                : FilledButton.icon(
                    style: FilledButton.styleFrom(
                      backgroundColor: AppTheme.primaryTeal,
                    ),
                    onPressed: onBookAppointment,
                    icon: const Icon(Icons.event_available_rounded, size: 16),
                    label: const Text('Book an appointment'),
                  ),
          ),
          const SizedBox(height: 6),
          Text(
            'Suggestion only, not a medical diagnosis.',
            style: GoogleFonts.inter(
              color: AppTheme.textMuted,
              fontSize: 10,
              height: 14 / 10,
            ),
          ),
        ],
      ),
    );
  }
}
