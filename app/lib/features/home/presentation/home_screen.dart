import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/medication/data/medication_service.dart';
import 'package:provider/provider.dart';

import '../../auth/presentation/auth_provider.dart';
import '../../booking/data/booking_service.dart';
import '../../booking/domain/booking_models.dart';
import '../../booking/presentation/appointment_flow_screens.dart';
import '../../chatbot/data/chatbot_service.dart';

const _monthsShort = [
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
  'Dec',
];

class HomeScreen extends StatelessWidget {
  const HomeScreen({
    super.key,
    this.chatbotService,
    this.bookingService,
    this.medicationService,
  });

  final ChatbotService? chatbotService;
  final BookingService? bookingService;
  final MedicationService? medicationService;

  String _firstName(String? fullName) {
    final value = fullName?.trim() ?? '';
    return value.isEmpty ? 'there' : value.split(RegExp(r'\s+')).first;
  }

  String _initials(String? fullName) {
    final parts = (fullName ?? '')
        .trim()
        .split(RegExp(r'\s+'))
        .where((part) => part.isNotEmpty)
        .toList();
    if (parts.isEmpty) return 'CL';
    if (parts.length == 1) return parts.first.substring(0, 1).toUpperCase();
    return '${parts.first[0]}${parts.last[0]}'.toUpperCase();
  }

  String _greeting() {
    final hour = DateTime.now().hour;
    if (hour < 12) return 'Good morning';
    if (hour < 18) return 'Good afternoon';
    return 'Good evening';
  }

  String _dateLabel() {
    const weekdays = [
      'Monday',
      'Tuesday',
      'Wednesday',
      'Thursday',
      'Friday',
      'Saturday',
      'Sunday',
    ];
    const months = [
      'January',
      'February',
      'March',
      'April',
      'May',
      'June',
      'July',
      'August',
      'September',
      'October',
      'November',
      'December',
    ];
    final now = DateTime.now();
    return '${weekdays[now.weekday - 1]}, ${now.day} ${months[now.month - 1]}';
  }

  @override
  Widget build(BuildContext context) {
    final user = context.watch<AuthProvider>().currentUser;
    return Scaffold(
      bottomNavigationBar: CareLinkBottomNavigation(
        activeIndex: 0,
        onSelected: (index) {
          switch (index) {
            case 0:
              break;
            case 1:
              context.push('/records');
              break;
            case 2:
              context.push('/appointments');
              break;
            case 3:
              context.push('/profile');
              break;
          }
        },
      ),
      body: SafeArea(
        bottom: false,
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 24, 20, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              '${_greeting()}, ${_firstName(user?.fullName)}',
                              overflow: TextOverflow.ellipsis,
                              style: AppType.text(
                                color: AppTheme.textDark,
                                fontSize: 24,
                                fontWeight: FontWeight.w700,
                                height: 30 / 24,
                              ),
                            ),
                            const SizedBox(height: 2),
                            Text(
                              _dateLabel(),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: AppType.text(
                                color: AppTheme.textLight,
                                fontSize: 15,
                                height: 20 / 15,
                              ),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 12),
                      Semantics(
                        button: true,
                        label: 'Profile',
                        child: Material(
                          color: AppTheme.deepTeal,
                          shape: const CircleBorder(),
                          child: InkWell(
                            onTap: () => context.push('/profile'),
                            customBorder: const CircleBorder(),
                            child: SizedBox.square(
                              dimension: 48,
                              child: Center(
                                child: ExcludeSemantics(
                                  child: Text(
                                    _initials(user?.fullName),
                                    style: AppType.text(
                                      color: Colors.white,
                                      fontSize: 15,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                              ),
                            ),
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 20),
                  UpcomingAppointmentCard(service: bookingService),
                  const SizedBox(height: 16),
                  HomeTriageCard(service: chatbotService),
                  TodaysMedicineCard(service: medicationService),
                  Padding(
                    padding: const EdgeInsets.only(top: 28, bottom: 8),
                    child: Text(
                      'Quick actions',
                      style: AppType.text(
                        color: AppTheme.textLight,
                        fontSize: 15,
                        fontWeight: FontWeight.w700,
                        height: 20 / 15,
                      ),
                    ),
                  ),
                  CareLinkCard(
                    padding: EdgeInsets.zero,
                    radius: 14,
                    child: Column(
                      children: [
                        _QuickAction(
                          icon: Icons.calendar_month_outlined,
                          title: 'Book a doctor',
                          subtitle: 'Find a doctor',
                          onTap: () => context.push('/book'),
                        ),
                        const Divider(),
                        _QuickAction(
                          icon: Icons.description_outlined,
                          title: 'Medical records',
                          subtitle: 'Upload & view',
                          onTap: () => context.push('/records'),
                        ),
                        const Divider(),
                        _QuickAction(
                          icon: Icons.receipt_long_outlined,
                          title: 'Bills & documents',
                          subtitle: 'Pay securely',
                          onTap: () => context.push('/payments'),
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

/// The AI symptom triage block: the only dark surface on Home. The symptom
/// box is a large button into the chat; below it sits the latest assessment,
/// or a Continue button when one is still in progress.
class HomeTriageCard extends StatefulWidget {
  const HomeTriageCard({super.key, this.service});

  final ChatbotService? service;

  @override
  State<HomeTriageCard> createState() => _HomeTriageCardState();
}

class _HomeTriageCardState extends State<HomeTriageCard> {
  static const _ink = Color(0xFF123A3A);
  static const _soft = Color(0xFFCFE3DE);
  static const _accent = Color(0xFF9FDCD3);

  late final ChatbotService _service = widget.service ?? ChatbotService();
  TriageSessionSummary? _latest;
  String? _specialist;
  bool _resuming = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final sessions = await _service.fetchSessions();
      if (!mounted || sessions.isEmpty) return;
      final latest =
          sessions.reduce((a, b) => a.startedAt.isAfter(b.startedAt) ? a : b);
      setState(() => _latest = latest);
      if (!latest.isActive) {
        final detail = await _service.fetchSessionDetail(latest.sessionId);
        if (mounted) setState(() => _specialist = detail.specialist);
      }
    } catch (_) {
      // The latest assessment is optional; the symptom box still works.
    }
  }

  Future<void> _resume(TriageSessionSummary session) async {
    setState(() => _resuming = true);
    try {
      final detail = await _service.fetchSessionDetail(session.sessionId);
      if (!mounted) return;
      await context.push('/chat',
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
    } finally {
      if (mounted) setState(() => _resuming = false);
    }
    if (mounted) await _load();
  }

  Future<void> _startNew() async {
    await context.push('/chat');
    if (mounted) await _load();
  }

  String _dateLabel(DateTime date) =>
      '${date.day} ${_monthsShort[date.month - 1]} ${date.year}';

  String _todayTime(DateTime date) {
    final now = DateTime.now();
    final hour = date.hour % 12 == 0 ? 12 : date.hour % 12;
    final minute = date.minute.toString().padLeft(2, '0');
    final suffix = date.hour < 12 ? 'AM' : 'PM';
    final sameDay =
        date.year == now.year && date.month == now.month && date.day == now.day;
    return '${sameDay ? 'Today' : _dateLabel(date)}, $hour:$minute $suffix';
  }

  (String, Color) _urgency(String? level) => switch (level) {
        TriageResultData.emergency => ('Emergency', const Color(0xFFFFB4B0)),
        TriageResultData.urgent => ('Urgent', const Color(0xFFFFD27A)),
        _ => ('Routine', _soft),
      };

  @override
  Widget build(BuildContext context) {
    final latest = _latest;
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: _ink,
        borderRadius: BorderRadius.circular(18),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              const Icon(Icons.monitor_heart_outlined,
                  size: 18, color: _accent),
              const SizedBox(width: 8),
              Text(
                'AI symptom triage',
                style: AppType.text(
                  color: _accent,
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                  height: 19 / 14,
                ),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(
            'Not feeling well?',
            style: AppType.text(
              color: Colors.white,
              fontSize: 24,
              fontWeight: FontWeight.w700,
              height: 30 / 24,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'Describe your symptoms and get safe next-step guidance.',
            style: AppType.text(color: _soft, fontSize: 15, height: 20 / 15),
          ),
          const SizedBox(height: 14),
          Semantics(
            button: true,
            label: 'Describe your symptoms',
            child: Material(
              color: Colors.white,
              borderRadius: BorderRadius.circular(14),
              child: InkWell(
                onTap: _startNew,
                borderRadius: BorderRadius.circular(14),
                child: SizedBox(
                  height: 56,
                  child: Row(
                    children: [
                      const SizedBox(width: 16),
                      Expanded(
                        child: ExcludeSemantics(
                          child: Text(
                            'Describe your symptoms…',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: AppType.text(
                              color: AppTheme.textMuted,
                              fontSize: 16,
                            ),
                          ),
                        ),
                      ),
                      Container(
                        width: 44,
                        height: 44,
                        margin: const EdgeInsets.only(right: 6),
                        decoration: BoxDecoration(
                          color: AppTheme.deepTeal,
                          borderRadius: BorderRadius.circular(11),
                        ),
                        child: const Icon(Icons.arrow_forward_rounded,
                            size: 20, color: Colors.white),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
          if (latest != null) ...[
            const SizedBox(height: 14),
            const Divider(color: Color(0x29FFFFFF)),
            const SizedBox(height: 12),
            if (latest.isActive) _inProgress(latest) else _completed(latest),
          ],
        ],
      ),
    );
  }

  Widget _inProgress(TriageSessionSummary session) {
    return Row(
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  Container(
                    width: 7,
                    height: 7,
                    decoration: const BoxDecoration(
                      color: Color(0xFFF2B53A),
                      shape: BoxShape.circle,
                    ),
                  ),
                  const SizedBox(width: 6),
                  Flexible(
                    child: Text(
                      _todayTime(session.startedAt),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: AppType.text(
                          color: _soft, fontSize: 14, height: 19 / 14),
                    ),
                  ),
                ],
              ),
              Text(
                'Assessment in progress',
                style: AppType.text(
                  color: Colors.white,
                  fontSize: 15,
                  fontWeight: FontWeight.w700,
                  height: 20 / 15,
                ),
              ),
              Text(
                'Pick up where you left off.',
                style:
                    AppType.text(color: _soft, fontSize: 14, height: 19 / 14),
              ),
            ],
          ),
        ),
        const SizedBox(width: 12),
        FilledButton(
          onPressed: _resuming ? null : () => _resume(session),
          style: FilledButton.styleFrom(
            backgroundColor: Colors.white,
            foregroundColor: AppTheme.textDark,
            disabledBackgroundColor: const Color(0xFFDDE8E4),
            padding: const EdgeInsets.symmetric(horizontal: 16),
          ),
          child: const Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text('Continue'),
              SizedBox(width: 4),
              Icon(Icons.chevron_right_rounded, size: 20),
            ],
          ),
        ),
      ],
    );
  }

  Widget _completed(TriageSessionSummary session) {
    final (urgencyLabel, urgencyColor) = _urgency(session.urgencyLevel);
    return InkWell(
      onTap: () => context.push('/chat/history/${session.sessionId}'),
      borderRadius: BorderRadius.circular(8),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text.rich(
                  TextSpan(children: [
                    TextSpan(
                      text: _dateLabel(session.startedAt),
                      style: AppType.mono(color: _soft, fontSize: 14),
                    ),
                    const TextSpan(text: ' · '),
                    TextSpan(
                      text: urgencyLabel,
                      style: TextStyle(
                        color: urgencyColor,
                        fontWeight: urgencyColor == _soft
                            ? FontWeight.w400
                            : FontWeight.w700,
                      ),
                    ),
                  ]),
                  maxLines: 1,
                  style:
                      AppType.text(color: _soft, fontSize: 14, height: 19 / 14),
                ),
                Text(
                  session.symptomSummary ?? 'Assessment completed',
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: AppType.text(
                    color: Colors.white,
                    fontSize: 15,
                    fontWeight: FontWeight.w700,
                    height: 20 / 15,
                  ),
                ),
                if (_specialist != null && _specialist!.isNotEmpty)
                  Text(
                    'Suggested care: $_specialist',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: AppType.text(
                        color: _soft, fontSize: 14, height: 19 / 14),
                  ),
              ],
            ),
          ),
          const Icon(Icons.chevron_right_rounded, color: Colors.white),
        ],
      ),
    );
  }
}

/// Today's medicine at a glance. Hidden unless a course is active, so patients
/// who dismiss a notification can still reach Mark as taken.
class TodaysMedicineCard extends StatefulWidget {
  const TodaysMedicineCard({super.key, this.service});

  final MedicationService? service;

  @override
  State<TodaysMedicineCard> createState() => _TodaysMedicineCardState();
}

class _TodaysMedicineCardState extends State<TodaysMedicineCard> {
  late final MedicationService _service = widget.service ?? MedicationService();
  Timer? _timer;
  MedicationSchedule? _schedule;

  @override
  void initState() {
    super.initState();
    _load();
    _timer = Timer.periodic(const Duration(seconds: 15), (_) => _load());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final schedule = await _service.today();
      if (mounted) setState(() => _schedule = schedule);
    } catch (_) {
      // The card is optional, so a failed refresh just leaves it as it was.
    }
  }

  Future<void> _open() async {
    await context.push('/reminders/medicine');
    if (mounted) await _load();
  }

  @override
  Widget build(BuildContext context) {
    final schedule = _schedule;
    if (schedule == null || !schedule.active) return const SizedBox.shrink();
    final due = schedule.due;
    final next = schedule.nextDoseLabel;
    final taken = schedule.doses.where((dose) => dose.isTaken).length;
    // List only what the title is about, so the names match it.
    final names = (due.isNotEmpty
            ? due.map((dose) => dose.medicationName)
            : next != null
                ? schedule.nextDoseMedicines
                : schedule.doses.map((dose) => dose.medicationName).followedBy(
                    schedule.asNeeded.map((item) => item.medicationName)))
        .toSet()
        .join(', ');
    final title = due.isNotEmpty
        ? due.length == 1
            ? '1 medicine due now'
            : '${due.length} medicines due now'
        : next != null
            ? 'Next dose: $next'
            : 'Take when needed';
    final meta = schedule.doses.isEmpty
        ? 'No set times'
        : '$taken of ${schedule.doses.length} doses taken today';
    final secondary =
        AppType.text(color: AppTheme.textLight, fontSize: 14, height: 19 / 14);
    return Padding(
      padding: const EdgeInsets.only(top: 16),
      child: Semantics(
        label: 'Today’s medicine',
        child: CareLinkCard(
          radius: 14,
          padding: EdgeInsets.zero,
          onTap: _open,
          child: IntrinsicHeight(
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                // An amber edge marks a dose that needs attention today.
                Container(width: 4, color: AppTheme.amberInk),
                const SizedBox(width: 10),
                Center(
                  child: Container(
                    width: 40,
                    height: 40,
                    decoration: BoxDecoration(
                      color: AppTheme.amberWash,
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: const Icon(Icons.medication_outlined,
                        size: 22, color: AppTheme.amberInk),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 12),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          title,
                          style: AppType.text(
                            color: AppTheme.textDark,
                            fontSize: 16,
                            fontWeight: FontWeight.w700,
                            height: 21 / 16,
                          ),
                        ),
                        if (names.isNotEmpty) Text(names, style: secondary),
                        Text(meta, style: secondary),
                      ],
                    ),
                  ),
                ),
                const Padding(
                  padding: EdgeInsets.only(right: 12),
                  child: Icon(Icons.chevron_right_rounded,
                      color: AppTheme.deepTeal),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// The patient's next visit. Refreshes on its own so a clinic cancellation or a
/// booking made on another screen shows up without restarting the app.
class UpcomingAppointmentCard extends StatefulWidget {
  const UpcomingAppointmentCard({super.key, this.service});

  final BookingService? service;

  @override
  State<UpcomingAppointmentCard> createState() =>
      _UpcomingAppointmentCardState();
}

class _UpcomingAppointmentCardState extends State<UpcomingAppointmentCard> {
  late final BookingService _service = widget.service ?? BookingService();
  Timer? _timer;
  AppointmentDraft? _next;
  bool _loaded = false;
  bool _failed = false;

  @override
  void initState() {
    super.initState();
    _load();
    _timer = Timer.periodic(const Duration(seconds: 15), (_) => _load());
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final all = await _service.appointments();
      if (!mounted) return;
      setState(() {
        _next = all.isNotEmpty && all.first.upcoming ? all.first : null;
        _loaded = true;
        _failed = false;
      });
    } catch (_) {
      // A failed background refresh keeps the card already on screen.
      if (mounted && !_loaded) setState(() => _failed = true);
    }
  }

  Future<void> _open(AppointmentDraft appointment) async {
    await context.push('/appointments/details', extra: appointment);
    if (mounted) await _load();
  }

  static final _body =
      AppType.text(color: AppTheme.textLight, fontSize: 15, height: 20 / 15);

  @override
  Widget build(BuildContext context) {
    if (_failed) {
      return Container(
        padding: const EdgeInsets.fromLTRB(16, 8, 8, 8),
        decoration: BoxDecoration(
          color: AppTheme.surfaceColor,
          border: Border.all(color: const Color(0xFFEBC5C7)),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Row(
          children: [
            const Icon(Icons.error_outline_rounded,
                size: 20, color: AppTheme.redInk),
            const SizedBox(width: 10),
            Expanded(
              child: Text('Could not load your appointments',
                  style: _body.copyWith(color: AppTheme.textDark)),
            ),
            TextButton(onPressed: _load, child: const Text('Try again')),
          ],
        ),
      );
    }
    if (!_loaded) {
      return CareLinkCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Loading your appointment...', style: _body),
            const SizedBox(height: 12),
            Container(
              width: 150,
              height: 34,
              decoration: BoxDecoration(
                color: const Color(0xFFE3EAE7),
                borderRadius: BorderRadius.circular(8),
              ),
            ),
            const SizedBox(height: 10),
            Container(
              width: 200,
              height: 16,
              decoration: BoxDecoration(
                color: const Color(0xFFE3EAE7),
                borderRadius: BorderRadius.circular(8),
              ),
            ),
          ],
        ),
      );
    }
    final next = _next;
    if (next == null) {
      return CareLinkCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Upcoming appointment',
              style: AppType.text(
                color: AppTheme.textDark,
                fontSize: 17,
                fontWeight: FontWeight.w700,
                height: 22 / 17,
              ),
            ),
            const SizedBox(height: 8),
            Text('You have no upcoming appointments', style: _body),
            const SizedBox(height: 14),
            ElevatedButton.icon(
              onPressed: () => context.push('/book'),
              icon: const Icon(Icons.calendar_month_outlined, size: 20),
              label: const Text('Book a doctor'),
            ),
          ],
        ),
      );
    }
    return Semantics(
      button: true,
      child: AppointmentTicket(
        appointment: next,
        bandTitle: 'Upcoming appointment',
        bandTrailing: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 150),
              child: Text(
                next.clinicName,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            ),
            const SizedBox(width: 2),
            const Icon(Icons.chevron_right_rounded),
          ],
        ),
        onTap: () => _open(next),
      ),
    );
  }
}

class _QuickAction extends StatelessWidget {
  const _QuickAction({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.onTap,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 60),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 14),
          child: Row(
            children: [
              Icon(icon, size: 22, color: AppTheme.primaryTeal),
              const SizedBox(width: 14),
              Expanded(
                child: Text(
                  title,
                  style: AppType.text(
                    color: AppTheme.textDark,
                    fontSize: 16,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              Text(
                subtitle,
                style: AppType.text(color: AppTheme.textLight, fontSize: 14),
              ),
              const SizedBox(width: 8),
              const Icon(Icons.chevron_right_rounded,
                  size: 20, color: AppTheme.textLight),
            ],
          ),
        ),
      ),
    );
  }
}
