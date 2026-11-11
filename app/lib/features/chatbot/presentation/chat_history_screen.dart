import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:patient_app/features/chatbot/presentation/chat_screen.dart';

class ChatHistoryScreen extends StatefulWidget {
  const ChatHistoryScreen({super.key, this.service});

  final ChatbotService? service;

  @override
  State<ChatHistoryScreen> createState() => _ChatHistoryScreenState();
}

class _ChatHistoryScreenState extends State<ChatHistoryScreen> {
  final _searchController = TextEditingController();
  late final ChatbotService _chatbotService =
      widget.service ?? ChatbotService();
  String _filter = 'All';
  bool _isLoading = true;
  String? _error;
  List<TriageSessionSummary> _sessions = [];

  @override
  void initState() {
    super.initState();
    _loadSessions();
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _loadSessions() async {
    setState(() {
      _isLoading = true;
      _error = null;
    });
    try {
      final sessions = await _chatbotService.fetchSessions();
      if (!mounted) return;
      setState(() {
        _sessions = sessions;
        _isLoading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _error = error.toString().replaceFirst('Exception: ', '');
        _isLoading = false;
      });
    }
  }

  List<TriageSessionSummary> get _filtered {
    final query = _searchController.text.trim().toLowerCase();
    final now = DateTime.now();
    return _sessions.where((session) {
      final matchesSearch = query.isEmpty ||
          session.preview.toLowerCase().contains(query) ||
          (session.symptomSummary ?? '').toLowerCase().contains(query);
      final isToday = session.startedAt.year == now.year &&
          session.startedAt.month == now.month &&
          session.startedAt.day == now.day;
      final matchesFilter = _filter == 'All' ||
          (_filter == 'Recent' && isToday) ||
          (_filter == 'Urgent' &&
              (session.urgencyLevel == TriageResultData.urgent ||
                  session.urgencyLevel == TriageResultData.emergency));
      return matchesSearch && matchesFilter;
    }).toList();
  }

  Future<void> _openSession(TriageSessionSummary session) async {
    if (session.isActive) {
      try {
        final detail =
            await _chatbotService.fetchSessionDetail(session.sessionId);
        if (!mounted) return;
        context.push('/chat',
            extra: ResumedTriageSession(
                sessionId: detail.sessionId,
                status: detail.status,
                messages: detail.messages));
      } catch (error) {
        if (!mounted) return;
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
              content: Text(error.toString().replaceFirst('Exception: ', ''))),
        );
      }
      return;
    }
    context.push('/chat/history/${session.sessionId}');
  }

  @override
  Widget build(BuildContext context) {
    final sessions = _filtered;
    return Scaffold(
      bottomNavigationBar: CareLinkBottomNavigation(
        activeIndex: 0,
        onSelected: (index) {
          switch (index) {
            case 0:
              context.go('/home');
            case 1:
              context.go('/records');
            case 2:
              context.go('/appointments');
            case 3:
              context.go('/profile');
          }
        },
      ),
      body: SafeArea(
        bottom: false,
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 390),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: 'Chat history',
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _searchController,
                    onChanged: (_) => setState(() {}),
                    style: _body.copyWith(color: AppTheme.textDark),
                    decoration: InputDecoration(
                      hintText: 'Search symptom conversations',
                      hintStyle: _body.copyWith(color: AppTheme.textMuted),
                      prefixIcon: const Icon(Icons.search_rounded,
                          size: 22, color: AppTheme.textLight),
                      filled: true,
                      fillColor: AppTheme.surfaceColor,
                      contentPadding: const EdgeInsets.symmetric(
                          horizontal: 16, vertical: 14),
                      border: _searchBorder,
                      enabledBorder: _searchBorder,
                      focusedBorder: _searchBorder.copyWith(
                        borderSide: const BorderSide(
                            color: AppTheme.deepTeal, width: 2),
                      ),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Wrap(
                    spacing: 8,
                    children: [
                      for (final filter in ['All', 'Recent', 'Urgent'])
                        CareLinkPill(
                          label: filter,
                          selected: _filter == filter,
                          onTap: () => setState(() => _filter = filter),
                        ),
                    ],
                  ),
                  const SizedBox(height: 20),
                  Text(
                    'Previous conversations',
                    style: AppType.text(
                      color: AppTheme.textDark,
                      fontSize: 17,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 10),
                  Expanded(
                    child: _buildSessionList(sessions),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildSessionList(List<TriageSessionSummary> sessions) {
    if (_isLoading) {
      return const Center(child: CircularProgressIndicator());
    }
    if (_error != null) {
      return Center(
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 24),
              child: Text(_error!, style: _body, textAlign: TextAlign.center),
            ),
            const SizedBox(height: 12),
            TextButton(onPressed: _loadSessions, child: const Text('Retry')),
          ],
        ),
      );
    }
    if (sessions.isEmpty) {
      return Center(
        child: Text(
          'No conversations found.',
          style: _body,
        ),
      );
    }
    return RefreshIndicator(
      onRefresh: _loadSessions,
      child: ListView.separated(
        padding: const EdgeInsets.only(bottom: 16),
        itemCount: sessions.length,
        separatorBuilder: (_, __) => const SizedBox(height: 12),
        itemBuilder: (context, index) => _SessionCard(
          session: sessions[index],
          onTap: () => _openSession(sessions[index]),
        ),
      ),
    );
  }
}

class _SessionCard extends StatelessWidget {
  const _SessionCard({required this.session, required this.onTap});

  final TriageSessionSummary session;
  final VoidCallback onTap;

  StampTone get _tone {
    if (session.isActive) return StampTone.amber;
    if (session.urgencyLevel == TriageResultData.emergency) {
      return StampTone.red;
    }
    if (session.urgencyLevel == TriageResultData.urgent) return StampTone.amber;
    return StampTone.teal;
  }

  String get _statusLabel {
    if (session.isActive) return 'In progress';
    if (session.urgencyLevel == TriageResultData.emergency) {
      return 'Emergency';
    }
    if (session.urgencyLevel == TriageResultData.urgent) return 'Urgent';
    return 'Routine';
  }

  String get _summaryText {
    if (session.isActive) {
      return 'Assessment in progress • tap to continue';
    }
    final urgency = session.urgencyLevel == null ? 'Completed' : _statusLabel;
    return '$urgency • ${session.symptomSummary ?? 'Assessment completed'}';
  }

  @override
  Widget build(BuildContext context) => CareLinkCard(
        onTap: onTap,
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    _formatDate(session.startedAt),
                    style: AppType.mono(
                      color: AppTheme.textLight,
                      fontSize: 13,
                      fontWeight: FontWeight.w500,
                    ),
                  ),
                  const SizedBox(height: 4),
                  Text(
                    session.preview,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: AppType.text(
                      color: AppTheme.textDark,
                      fontSize: 16,
                      fontWeight: FontWeight.w700,
                      height: 21 / 16,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    _summaryText,
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                    style: _body,
                  ),
                ],
              ),
            ),
            const SizedBox(width: 12),
            CareLinkStamp(label: _statusLabel, tone: _tone, large: false),
          ],
        ),
      );

  String _formatDate(DateTime date) {
    final now = DateTime.now();
    final isToday =
        date.year == now.year && date.month == now.month && date.day == now.day;
    final month = [
      'Jan',
      'Feb',
      'Mar',
      'Apr',
      'May',
      'Jun',
      'Jul',
      'Aug',
      'Sep',
      'Oct',
      'Nov',
      'Dec'
    ][date.month - 1];
    final hour =
        date.hour > 12 ? date.hour - 12 : (date.hour == 0 ? 12 : date.hour);
    final minute = date.minute.toString().padLeft(2, '0');
    final period = date.hour >= 12 ? 'PM' : 'AM';
    if (isToday) return 'Today, $hour:$minute $period';
    return '${date.day} $month ${date.year}';
  }
}

class ChatSessionDetailScreen extends StatefulWidget {
  const ChatSessionDetailScreen(
      {super.key, required this.sessionId, this.service});

  final int sessionId;
  final ChatbotService? service;

  @override
  State<ChatSessionDetailScreen> createState() =>
      _ChatSessionDetailScreenState();
}

class _ChatSessionDetailScreenState extends State<ChatSessionDetailScreen> {
  late final ChatbotService _chatbotService =
      widget.service ?? ChatbotService();
  bool _isLoading = true;
  String? _error;
  TriageSessionDetail? _detail;

  @override
  void initState() {
    super.initState();
    _loadDetail();
  }

  Future<void> _loadDetail() async {
    setState(() {
      _isLoading = true;
      _error = null;
    });
    try {
      final detail = await _chatbotService.fetchSessionDetail(widget.sessionId);
      if (!mounted) return;
      setState(() {
        _detail = detail;
        _isLoading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _error = error.toString().replaceFirst('Exception: ', '');
        _isLoading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      bottomNavigationBar: CareLinkActionBar(
        child: CareLinkSecondaryButton(
          label: 'Start a new assessment',
          onPressed: () => context.go('/chat'),
        ),
      ),
      body: SafeArea(
        bottom: false,
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 390),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: 'Past assessment',
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 8),
                  Expanded(
                    child: _isLoading
                        ? const Center(child: CircularProgressIndicator())
                        : _error != null
                            ? Center(
                                child: Column(
                                  mainAxisAlignment: MainAxisAlignment.center,
                                  children: [
                                    Text(_error!,
                                        style: _body,
                                        textAlign: TextAlign.center),
                                    const SizedBox(height: 12),
                                    TextButton(
                                        onPressed: _loadDetail,
                                        child: const Text('Retry')),
                                  ],
                                ),
                              )
                            : _buildDetail(_detail!),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildDetail(TriageSessionDetail detail) {
    final urgency = detail.urgencyLevel;
    return ListView(
      padding: const EdgeInsets.only(bottom: 16),
      children: [
        for (final message in detail.messages)
          ChatMessageBubble(text: message.text, isMe: message.isPatient),
        if (urgency != null)
          TriageResultTicket(
            urgency: urgency,
            summary: detail.symptomSummary ?? '',
            suggestedAction: detail.suggestedAction ?? '',
            specialist: detail.specialist ?? '',
            rationale: detail.rationale,
            symptoms: detail.symptoms,
          ),
      ],
    );
  }
}

final _searchBorder = OutlineInputBorder(
  borderRadius: BorderRadius.circular(999),
  borderSide: const BorderSide(color: AppTheme.borderColor),
);

TextStyle get _body => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );
