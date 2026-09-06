import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';

class ChatScreen extends StatefulWidget {
  const ChatScreen({super.key, this.service});

  final ChatbotService? service;

  @override
  State<ChatScreen> createState() => _ChatScreenState();
}

class _ChatScreenState extends State<ChatScreen> {
  late final ChatbotService _chatbotService;
  final TextEditingController _messageController = TextEditingController();
  final ScrollController _scrollController = ScrollController();
  final List<_ChatMessage> _messages = [
    const _ChatMessage(
      text: 'Tell me the main symptom bothering you today. I’ll ask one '
          'question at a time to understand it safely.',
      isMe: false,
    ),
  ];

  bool _isSending = false;
  bool _hasStartedReply = false;

  @override
  void initState() {
    super.initState();
    _chatbotService = widget.service ?? ChatbotService();
  }

  @override
  void dispose() {
    _messageController.dispose();
    _scrollController.dispose();
    super.dispose();
  }

  Future<void> _sendMessage([String? quickReply]) async {
    final message = (quickReply ?? _messageController.text).trim();
    if (message.isEmpty || _isSending) return;

    final availableHistory = _messages
        .where((entry) => !entry.isError)
        .map(
          (entry) => ChatHistoryMessage(
            role: entry.isMe ? 'user' : 'assistant',
            text: entry.text,
          ),
        )
        .toList(growable: false);
    final history = availableHistory.length <= 20
        ? availableHistory
        : availableHistory.sublist(availableHistory.length - 20);

    setState(() {
      _messages.add(_ChatMessage(text: message, isMe: true));
      _isSending = true;
      _hasStartedReply = false;
      _messageController.clear();
    });
    _scrollToBottom();

    int? replyIndex;
    try {
      await for (final chunk in _chatbotService.streamMessage(
        message: message,
        history: history,
      )) {
        if (!mounted) return;
        setState(() {
          if (replyIndex == null) {
            _messages.add(_ChatMessage(text: chunk, isMe: false));
            replyIndex = _messages.length - 1;
            _hasStartedReply = true;
          } else {
            final current = _messages[replyIndex!];
            _messages[replyIndex!] =
                current.copyWith(text: current.text + chunk);
          }
        });
        _scrollToBottom();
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
        setState(() {
          _isSending = false;
          _hasStartedReply = false;
        });
        _scrollToBottom();
      }
    }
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
    if (_messages.length == 1 || _isSending || _messages.last.isMe) return [];
    final prompt = _messages.last.text.toLowerCase();
    if (prompt.contains('severity') || prompt.contains('0–10')) {
      return ['Mild 1–3', 'Moderate 4–6', 'Severe 7–10'];
    }
    if (prompt.contains('when') || prompt.contains('started')) {
      return ['Today', 'A few days', 'Over a week'];
    }
    return ['No', 'Yes', 'Not sure'];
  }

  @override
  Widget build(BuildContext context) {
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
                        return _MessageBubble(message: _messages[index]);
                      },
                    ),
                  ),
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
                            enabled: !_isSending,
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
                              hintText: 'Type your answer…',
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
                            onPressed: _isSending ? null : _sendMessage,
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

class _MessageBubble extends StatelessWidget {
  const _MessageBubble({required this.message});

  final _ChatMessage message;

  @override
  Widget build(BuildContext context) {
    final isAssistant = !message.isMe;
    final backgroundColor = message.isError
        ? const Color(0xFFFEF2F2)
        : message.isMe
            ? AppTheme.primaryTeal
            : AppTheme.surfaceColor;
    return Align(
      alignment: message.isMe ? Alignment.centerRight : Alignment.centerLeft,
      child: Container(
        margin: const EdgeInsets.only(bottom: 12),
        padding: const EdgeInsets.all(14),
        constraints: BoxConstraints(
          maxWidth:
              MediaQuery.sizeOf(context).width - (message.isMe ? 104 : 70),
        ),
        decoration: BoxDecoration(
          color: backgroundColor,
          borderRadius: BorderRadius.circular(16),
          border: isAssistant
              ? Border.all(
                  color: message.isError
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
                message.isError ? 'TRY AGAIN' : 'CARELINK AI',
                style: GoogleFonts.inter(
                  color: message.isError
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
              message.text,
              style: GoogleFonts.inter(
                color: message.isMe ? Colors.white : AppTheme.textDark,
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
