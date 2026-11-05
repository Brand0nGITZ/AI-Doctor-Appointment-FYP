import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/medication/data/medication_service.dart';
import 'package:provider/provider.dart';

import '../../auth/presentation/auth_provider.dart';
import '../../booking/data/booking_service.dart';
import '../../booking/domain/booking_models.dart';
import '../../booking/presentation/appointment_flow_screens.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen({super.key});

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
      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.fromLTRB(24, 0, 24, 18),
        child: CareLinkBottomNavigation(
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
      ),
      body: SafeArea(
        bottom: false,
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 24, 24, 18),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 342),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  SizedBox(
                    height: 58,
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Expanded(
                          child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                '${_greeting()}, ${_firstName(user?.fullName)}',
                                overflow: TextOverflow.ellipsis,
                                style: GoogleFonts.outfit(
                                  color: AppTheme.textDark,
                                  fontSize: 24,
                                  fontWeight: FontWeight.w600,
                                  height: 32 / 24,
                                  letterSpacing: -0.1,
                                ),
                              ),
                              Text(
                                _dateLabel(),
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: GoogleFonts.inter(
                                  color: AppTheme.textLight,
                                  fontSize: 14,
                                  height: 20 / 14,
                                ),
                              ),
                            ],
                          ),
                        ),
                        InkWell(
                          onTap: () => context.push('/profile'),
                          borderRadius: BorderRadius.circular(999),
                          child: Container(
                            width: 44,
                            height: 44,
                            decoration: const BoxDecoration(
                              color: AppTheme.primaryTeal,
                              shape: BoxShape.circle,
                            ),
                            alignment: Alignment.center,
                            child: Text(
                              _initials(user?.fullName),
                              style: GoogleFonts.inter(
                                color: Colors.white,
                                fontSize: 12,
                                fontWeight: FontWeight.w600,
                                letterSpacing: 0.2,
                              ),
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 14),
                  Material(
                    color: AppTheme.primaryTeal,
                    borderRadius: BorderRadius.circular(18),
                    child: InkWell(
                      onTap: () => context.push('/chat'),
                      borderRadius: BorderRadius.circular(18),
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(minHeight: 112),
                        child: Padding(
                          padding: const EdgeInsets.all(18),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                'Not feeling well?',
                                style: GoogleFonts.outfit(
                                  color: Colors.white,
                                  fontSize: 20,
                                  fontWeight: FontWeight.w600,
                                  height: 28 / 20,
                                ),
                              ),
                              const SizedBox(height: 6),
                              Text(
                                'Describe your symptoms and get safe next-step guidance.',
                                style: GoogleFonts.inter(
                                  color: Colors.white,
                                  fontSize: 14,
                                  height: 20 / 14,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(height: 14),
                  const CareLinkSectionTitle('Quick actions'),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: _QuickAction(
                          title: 'AI symptom chat',
                          subtitle: 'Triage safely',
                          color: const Color(0xFFCCF3EE),
                          onTap: () => context.push('/chat'),
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: _QuickAction(
                          title: 'Book a doctor',
                          subtitle: 'Find a doctor',
                          color: const Color(0xFFDBEAFE),
                          onTap: () => context.push('/book'),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  Row(
                    children: [
                      Expanded(
                        child: _QuickAction(
                          title: 'Medical records',
                          subtitle: 'Upload & view',
                          color: const Color(0xFFEDE9FE),
                          onTap: () => context.push('/records'),
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: _QuickAction(
                          title: 'Bills & documents',
                          subtitle: 'Pay securely',
                          color: const Color(0xFFFEF3C7),
                          onTap: () => context.push('/payments'),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 14),
                  const TodaysMedicineCard(),
                  const CareLinkSectionTitle('Upcoming appointment'),
                  const SizedBox(height: 8),
                  const UpcomingAppointmentCard(),
                ],
              ),
            ),
          ),
        ),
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
  late final MedicationService _service =
      widget.service ?? MedicationService();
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
                : schedule.doses
                    .map((dose) => dose.medicationName)
                    .followedBy(
                        schedule.asNeeded.map((item) => item.medicationName)))
        .toSet()
        .join(', ');
    return Padding(
      padding: const EdgeInsets.only(bottom: 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const CareLinkSectionTitle('Today’s medicine'),
          const SizedBox(height: 8),
          CareLinkInfoCard(
            icon: Icons.medication_outlined,
            height: 88,
            title: due.isNotEmpty
                ? due.length == 1
                    ? '1 medicine due now'
                    : '${due.length} medicines due now'
                : next != null
                    ? 'Next dose: $next'
                    : 'Take when needed',
            subtitle: names,
            meta: schedule.doses.isEmpty
                ? 'No set times'
                : '$taken of ${schedule.doses.length} doses taken today',
            onTap: _open,
          ),
        ],
      ),
    );
  }
}

/// The patient's next visit. Refreshes on its own so a clinic decision or a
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

  Widget _message(String text, {Widget? action}) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppTheme.surfaceColor,
        border: Border.all(color: AppTheme.borderColor),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            text,
            style: GoogleFonts.inter(
              color: const Color(0xFF475569),
              fontSize: 14,
              height: 20 / 14,
            ),
          ),
          if (action != null) action,
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (_failed) {
      return _message(
        'Could not load your appointments',
        action: TextButton(onPressed: _load, child: const Text('Try again')),
      );
    }
    if (!_loaded) return _message('Loading your appointment...');
    final next = _next;
    if (next == null) return _message('You have no upcoming appointments');
    return CareLinkInfoCard(
      icon: Icons.calendar_month_outlined,
      height: 88,
      title: next.doctor.name,
      subtitle: '${next.doctor.specialty} • ${next.clinicName}',
      meta: '${next.dateLabel} • ${next.timeLabel}',
      badge: AppointmentStatusBadge(appointment: next),
      onTap: () => _open(next),
    );
  }
}

class _QuickAction extends StatelessWidget {
  const _QuickAction({
    required this.title,
    required this.subtitle,
    required this.color,
    required this.onTap,
  });

  final String title;
  final String subtitle;
  final Color color;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Material(
      color: color,
      borderRadius: BorderRadius.circular(16),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: ConstrainedBox(
          constraints: const BoxConstraints(minHeight: 94),
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: GoogleFonts.inter(
                    color: AppTheme.textDark,
                    fontSize: 14,
                    fontWeight: FontWeight.w500,
                    height: 20 / 14,
                  ),
                ),
                const SizedBox(height: 5),
                Text(
                  subtitle,
                  style: GoogleFonts.inter(
                    color: const Color(0xFF475569),
                    fontSize: 12,
                    fontWeight: FontWeight.w500,
                    height: 16 / 12,
                    letterSpacing: 0.2,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
