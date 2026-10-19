import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:patient_app/features/chatbot/presentation/triage_assessment_details.dart';

class ChatHistoryScreen extends StatefulWidget {
  const ChatHistoryScreen({super.key});

  @override
  State<ChatHistoryScreen> createState() => _ChatHistoryScreenState();
}

class _ChatHistoryScreenState extends State<ChatHistoryScreen> {
  final _searchController = TextEditingController();
  final ChatbotService _chatbotService = ChatbotService();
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
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 390),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(16, 0, 16, 12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: 'Chat history',
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 12),
                  SizedBox(
                    height: 48,
                    child: TextField(
                      controller: _searchController,
                      onChanged: (_) => setState(() {}),
                      style: _body14,
                      decoration: const InputDecoration(
                        hintText: 'Search symptom conversations',
                        prefixIcon: Icon(Icons.search_rounded, size: 20),
                        contentPadding: EdgeInsets.symmetric(horizontal: 16),
                      ),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Wrap(
                    spacing: 8,
                    children: ['All', 'Recent', 'Urgent']
                        .map(
                          (filter) => ChoiceChip(
                            label: Text(filter),
                            selected: _filter == filter,
                            onSelected: (_) => setState(() => _filter = filter),
                          ),
                        )
                        .toList(),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Previous conversations',
                    style: GoogleFonts.outfit(
                      color: AppTheme.textDark,
                      fontSize: 18,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Expanded(
                    child: _buildSessionList(sessions),
                  ),
                  const SizedBox(height: 8),
                  CareLinkBottomNavigation(
                    activeIndex: 0,
                    onSelected: (index) {
                      switch (index) {
                        case 0:
                          context.go('/home');
                        case 1:
                          context.go('/records');
                        case 2:
                          context.go('/appointments/details');
                        case 3:
                          context.go('/profile');
                      }
                    },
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
              child: Text(_error!, style: _body14, textAlign: TextAlign.center),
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
          style: _body14,
        ),
      );
    }
    return RefreshIndicator(
      onRefresh: _loadSessions,
      child: ListView.separated(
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

  Color get _statusColor {
    if (session.isActive) return AppTheme.brandText;
    if (session.urgencyLevel == TriageResultData.emergency) {
      return const Color(0xFFB91C1C);
    }
    if (session.urgencyLevel == TriageResultData.urgent) {
      return const Color(0xFFB45309);
    }
    return const Color(0xFF16A34A);
  }

  Color get _statusBackground {
    if (session.isActive) return const Color(0xFFE8F8F6);
    if (session.urgencyLevel == TriageResultData.emergency) {
      return const Color(0xFFFEF2F2);
    }
    if (session.urgencyLevel == TriageResultData.urgent) {
      return const Color(0xFFFFFBEB);
    }
    return const Color(0xFFECFDF5);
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
    final urgency = session.urgencyLevel ?? 'COMPLETED';
    return '$urgency • ${session.symptomSummary ?? 'Assessment completed'}';
  }

  @override
  Widget build(BuildContext context) => InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: Colors.white,
            border: Border.all(color: AppTheme.borderColor),
            borderRadius: BorderRadius.circular(12),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Text(
                      session.preview,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: _body14.copyWith(
                        color: AppTheme.textDark,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                  Text(
                    _formatDate(session.startedAt),
                    style: _label11,
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Text(
                _summaryText,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: _label12,
              ),
              const SizedBox(height: 8),
              CareLinkStatusBadge(
                label: _statusLabel,
                backgroundColor: _statusBackground,
                foregroundColor: _statusColor,
              ),
            ],
          ),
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
  const ChatSessionDetailScreen({super.key, required this.sessionId});

  final int sessionId;

  @override
  State<ChatSessionDetailScreen> createState() =>
      _ChatSessionDetailScreenState();
}

class _ChatSessionDetailScreenState extends State<ChatSessionDetailScreen> {
  final ChatbotService _chatbotService = ChatbotService();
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
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 390),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: 'Past assessment',
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 12),
                  Expanded(
                    child: _isLoading
                        ? const Center(child: CircularProgressIndicator())
                        : _error != null
                            ? Center(
                                child: Column(
                                  mainAxisAlignment: MainAxisAlignment.center,
                                  children: [
                                    Text(_error!,
                                        style: _body14,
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
    final isEmergency = urgency == TriageResultData.emergency;
    final isUrgent = urgency == TriageResultData.urgent;
    final resultColor = isEmergency
        ? const Color(0xFFB91C1C)
        : isUrgent
            ? const Color(0xFFB45309)
            : const Color(0xFF16A34A);
    return Column(
      children: [
        Expanded(
          child: ListView(
            padding: const EdgeInsets.only(bottom: 12),
            children: detail.messages
                .map((message) => Container(
                      margin: const EdgeInsets.only(bottom: 10),
                      padding: const EdgeInsets.all(12),
                      decoration: BoxDecoration(
                        color: message.isPatient
                            ? AppTheme.primaryTeal
                            : AppTheme.surfaceColor,
                        borderRadius: BorderRadius.circular(12),
                      ),
                      alignment: message.isPatient
                          ? Alignment.centerRight
                          : Alignment.centerLeft,
                      child: Align(
                        alignment: message.isPatient
                            ? Alignment.centerRight
                            : Alignment.centerLeft,
                        child: Text(
                          message.text,
                          style: GoogleFonts.inter(
                            color: message.isPatient
                                ? Colors.white
                                : AppTheme.textDark,
                            fontSize: 13,
                            height: 18 / 13,
                          ),
                        ),
                      ),
                    ))
                .toList(),
          ),
        ),
        if (urgency != null) ...[
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: const Color(0xFFECFDF5),
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: resultColor.withValues(alpha: 0.35)),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  urgency,
                  style: GoogleFonts.outfit(
                    color: resultColor,
                    fontSize: 16,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                if ((detail.symptomSummary ?? '').isNotEmpty) ...[
                  const SizedBox(height: 4),
                  Text(
                    detail.symptomSummary!,
                    style: _body14,
                  ),
                ],
                if ((detail.suggestedAction ?? '').isNotEmpty) ...[
                  const SizedBox(height: 6),
                  Text(
                    detail.suggestedAction!,
                    style: _body14.copyWith(fontWeight: FontWeight.w600),
                  ),
                ],
                if ((detail.specialist ?? '').isNotEmpty) ...[
                  const SizedBox(height: 4),
                  Text('Suggested care: ${detail.specialist}', style: _label11),
                ],
                TriageAssessmentDetails(
                  rationale: detail.rationale,
                  symptoms: detail.symptoms,
                ),
              ],
            ),
          ),
          const SizedBox(height: 12),
        ],
        FilledButton.icon(
          style: FilledButton.styleFrom(
            backgroundColor: AppTheme.primaryTeal,
          ),
          onPressed: () => context.go('/chat'),
          icon: const Icon(Icons.add_rounded, size: 16),
          label: const Text('Start a new assessment'),
        ),
      ],
    );
  }
}

TextStyle get _body14 => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 14,
      height: 20 / 14,
    );

TextStyle get _label12 => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 12,
      height: 16 / 12,
    );

TextStyle get _label11 => GoogleFonts.inter(
      color: AppTheme.textMuted,
      fontSize: 11,
      fontWeight: FontWeight.w500,
    );
