import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';

class ChatHistoryScreen extends StatefulWidget {
  const ChatHistoryScreen({super.key});

  @override
  State<ChatHistoryScreen> createState() => _ChatHistoryScreenState();
}

class _ChatHistoryScreenState extends State<ChatHistoryScreen> {
  final _searchController = TextEditingController();
  String _filter = 'All';

  static const _conversations = [
    _Conversation(
      title: 'Severe headache',
      date: 'Today, 8:42 AM',
      summary: 'Moderate urgency • Dr. Sarah Tan recommended',
      status: 'Moderate',
      statusBackground: Color(0xFFFFFBEB),
      statusColor: Color(0xFFB45309),
    ),
    _Conversation(
      title: 'Persistent cough',
      date: '8 Aug 2026',
      summary: 'Low urgency • Self-care guidance provided',
      status: 'Low',
      statusBackground: Color(0xFFECFDF5),
      statusColor: Color(0xFF16A34A),
    ),
    _Conversation(
      title: 'Stomach discomfort',
      date: '29 Jul 2026',
      summary: 'Consultation completed • 8 messages',
      status: 'Completed',
      statusBackground: Color(0xFFE8F8F6),
      statusColor: AppTheme.brandText,
    ),
  ];

  List<_Conversation> get _filtered {
    final query = _searchController.text.trim().toLowerCase();
    return _conversations.where((conversation) {
      final matchesSearch = query.isEmpty ||
          conversation.title.toLowerCase().contains(query) ||
          conversation.summary.toLowerCase().contains(query);
      final matchesFilter = _filter == 'All' ||
          (_filter == 'Recent' && conversation.date.contains('Today')) ||
          (_filter == 'Urgent' && conversation.status == 'Moderate');
      return matchesSearch && matchesFilter;
    }).toList();
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final conversations = _filtered;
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
                    child: conversations.isEmpty
                        ? Center(
                            child: Text(
                              'No conversations found.',
                              style: _body14,
                            ),
                          )
                        : ListView.separated(
                            itemCount: conversations.length,
                            separatorBuilder: (_, __) =>
                                const SizedBox(height: 12),
                            itemBuilder: (context, index) => _ConversationCard(
                              conversation: conversations[index],
                              onTap: () => context.push('/chat'),
                            ),
                          ),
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
}

class _ConversationCard extends StatelessWidget {
  const _ConversationCard({required this.conversation, required this.onTap});

  final _Conversation conversation;
  final VoidCallback onTap;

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
                      conversation.title,
                      style: _body14.copyWith(
                        color: AppTheme.textDark,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                  Text(
                    conversation.date,
                    style: _label11,
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Text(conversation.summary, style: _label12),
              const SizedBox(height: 8),
              CareLinkStatusBadge(
                label: conversation.status,
                backgroundColor: conversation.statusBackground,
                foregroundColor: conversation.statusColor,
              ),
            ],
          ),
        ),
      );
}

class _Conversation {
  const _Conversation({
    required this.title,
    required this.date,
    required this.summary,
    required this.status,
    required this.statusBackground,
    required this.statusColor,
  });

  final String title;
  final String date;
  final String summary;
  final String status;
  final Color statusBackground;
  final Color statusColor;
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
