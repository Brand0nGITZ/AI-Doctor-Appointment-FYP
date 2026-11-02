import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/services/push_notification_service.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';

class AppointmentReminderScreen extends StatefulWidget {
  const AppointmentReminderScreen({super.key, this.details, this.service});

  /// The appointment from a tapped reminder; sample content is shown without it.
  final AppointmentReminderDetails? details;
  final PushNotificationService? service;

  @override
  State<AppointmentReminderScreen> createState() =>
      _AppointmentReminderScreenState();
}

class _AppointmentReminderScreenState extends State<AppointmentReminderScreen> {
  late final PushNotificationService _service =
      widget.service ?? PushNotificationService();
  bool _enabled = true;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _service.appointmentRemindersEnabled().then((enabled) {
      if (mounted) setState(() => _enabled = enabled);
    }).catchError((Object _) {});
  }

  Future<void> _setEnabled(bool value) async {
    setState(() {
      _enabled = value;
      _saving = true;
    });
    try {
      final saved = await _service.setAppointmentReminders(value);
      if (mounted) setState(() => _enabled = saved);
    } catch (_) {
      if (!mounted) return;
      setState(() => _enabled = !value);
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
          content: Text('Could not update reminders. Please try again.')));
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final details = widget.details;
    return _ReminderPage(
      title: 'Appointment reminder',
      activeIndex: 2,
      children: [
        if (details == null) ...const [
          _Hero(
            eyebrow: 'TOMORROW • 9:00 AM',
            title: 'Your appointment is coming up',
            subtitle: 'We’ll remind you again one hour before your visit.',
          ),
          _Card(
            children: [
              _Line('Dr. Sarah Tan', 17, heading: true),
              _Line('General medicine', 13),
              _Line('Kuala Lumpur Family Clinic', 14, strong: true),
              _Line('12 Jalan Ampang • 1.2 km', 12, muted: true),
              _Line(
                'In-person appointment • Confirmed',
                12,
                strong: true,
                color: Color(0xFF16A34A),
              ),
            ],
          ),
        ] else ...[
          _Hero(
            eyebrow:
                '${_dayLabel(details.date)} • ${_clockTime(details.startTime)}',
            title: 'Your appointment is coming up',
            subtitle: details.isHourBefore
                ? 'Your visit starts in about an hour.'
                : 'We’ll remind you again one hour before your visit.',
          ),
          _Card(
            children: [
              _Line(details.doctorName, 17, heading: true),
              _Line(details.clinicName, 14, strong: true),
              if (details.clinicAddress.isNotEmpty)
                _Line(details.clinicAddress, 12, muted: true),
              _Line(
                '${_longDate(details.date)} • ${_clockTime(details.startTime)}',
                12,
                strong: true,
                color: const Color(0xFF16A34A),
              ),
            ],
          ),
        ],
        const _Card(
          children: [
            _Line('Before you go', 15, heading: true),
            _Check('Bring your MyKad or passport'),
            _Check('Arrive 10 minutes early'),
            _Check('Show your clinic check-in QR at reception'),
          ],
        ),
        _ToggleCard(
          value: _enabled,
          onChanged: _saving ? null : _setEnabled,
        ),
        CareLinkPrimaryButton(
          label: 'View appointment',
          onPressed: () => context.push('/appointments/details'),
        ),
        CareLinkSecondaryButton(
          label: 'Reschedule',
          onPressed: () => context.push('/appointments/reschedule'),
        ),
      ],
    );
  }
}

/// "14:30" -> "2:30 PM".
String _clockTime(String hhmm) {
  final parts = hhmm.split(':');
  final hour = int.tryParse(parts.first);
  if (hour == null || parts.length < 2) return hhmm;
  final suffix = hour < 12 ? 'AM' : 'PM';
  final hour12 = hour % 12 == 0 ? 12 : hour % 12;
  return '$hour12:${parts[1].padLeft(2, '0')} $suffix';
}

/// The reminder can be opened long after it arrived, so compare with today.
String _dayLabel(DateTime date) {
  final now = DateTime.now();
  final days = DateTime(date.year, date.month, date.day)
      .difference(DateTime(now.year, now.month, now.day))
      .inDays;
  if (days == 0) return 'TODAY';
  if (days == 1) return 'TOMORROW';
  return _longDate(date).toUpperCase();
}

String _longDate(DateTime date) {
  const days = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  const months = [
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
  return '${days[date.weekday - 1]} ${date.day} ${months[date.month - 1]}';
}

class MedicineReminderScreen extends StatefulWidget {
  const MedicineReminderScreen({super.key});

  @override
  State<MedicineReminderScreen> createState() => _MedicineReminderScreenState();
}

class _MedicineReminderScreenState extends State<MedicineReminderScreen> {
  bool _taken = false;

  @override
  Widget build(BuildContext context) => _ReminderPage(
        title: 'Medicine reminder',
        activeIndex: 0,
        children: [
          _Hero(
            eyebrow: _taken ? 'TAKEN • 8:00 PM' : 'DUE NOW • 8:00 PM',
            title: _taken
                ? 'Dose recorded successfully'
                : 'Time to take your medicine',
          ),
          const _Card(
            children: [
              _Line('Amoxicillin', 18, heading: true),
              _Line(
                '500 mg • 1 capsule',
                14,
                strong: true,
                color: AppTheme.brandText,
              ),
              _Line('Take after food with a full glass of water.', 13),
              _Line(
                'Prescribed by Dr. Sarah Tan • 5-day course',
                11,
                muted: true,
              ),
            ],
          ),
          const _SectionTitle('Today’s schedule'),
          Row(
            children: [
              const Expanded(child: _Dose('8 AM', 'Taken', true)),
              const SizedBox(width: 8),
              const Expanded(child: _Dose('2 PM', 'Taken', true)),
              const SizedBox(width: 8),
              Expanded(
                child: _Dose('8 PM', _taken ? 'Taken' : 'Due now', _taken),
              ),
            ],
          ),
          const _Warning(
            title: 'Medicine safety',
            body:
                'If you miss a dose, do not double the next dose. Follow your prescription instructions.',
          ),
          CareLinkPrimaryButton(
            label: _taken ? 'Dose marked as taken' : 'Mark as taken',
            onPressed: _taken
                ? null
                : () {
                    setState(() => _taken = true);
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(
                        content: Text('8:00 PM dose marked as taken.'),
                      ),
                    );
                  },
          ),
          CareLinkSecondaryButton(
            label: 'Snooze for 10 minutes',
            onPressed: _taken
                ? null
                : () => ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(
                        content: Text('Reminder snoozed for 10 minutes.'),
                      ),
                    ),
          ),
          const _Line(
            'Next dose: Tomorrow at 8:00 AM',
            11,
            muted: true,
            centered: true,
          ),
        ],
      );
}

class _ReminderPage extends StatelessWidget {
  const _ReminderPage({
    required this.title,
    required this.activeIndex,
    required this.children,
  });

  final String title;
  final int activeIndex;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Scaffold(
        body: SafeArea(
          child: Align(
            alignment: Alignment.topCenter,
            child: SingleChildScrollView(
              padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 342),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    CareLinkAppBar(title: title, onBack: () => context.pop()),
                    for (final child in children) ...[
                      const SizedBox(height: 12),
                      child,
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
        bottomNavigationBar: SafeArea(
          minimum: const EdgeInsets.fromLTRB(24, 4, 24, 12),
          child: CareLinkBottomNavigation(
            activeIndex: activeIndex,
            onSelected: (index) => _navigate(context, index),
          ),
        ),
      );
}

class _Hero extends StatelessWidget {
  const _Hero({required this.eyebrow, required this.title, this.subtitle});
  final String eyebrow;
  final String title;
  final String? subtitle;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(18),
        decoration: BoxDecoration(
          color: const Color(0xFFE8F8F6),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _Line(eyebrow, 11, strong: true, color: AppTheme.brandText),
            const SizedBox(height: 8),
            _Line(title, 20, heading: true),
            if (subtitle != null) ...[
              const SizedBox(height: 8),
              _Line(subtitle!, 13),
            ],
          ],
        ),
      );
}

class _Card extends StatelessWidget {
  const _Card({required this.children});
  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: Colors.white,
          border: Border.all(color: AppTheme.borderColor),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (var index = 0; index < children.length; index++) ...[
              if (index > 0) const SizedBox(height: 8),
              children[index],
            ],
          ],
        ),
      );
}

class _Line extends StatelessWidget {
  const _Line(
    this.text,
    this.size, {
    this.heading = false,
    this.strong = false,
    this.muted = false,
    this.centered = false,
    this.color,
  });
  final String text;
  final double size;
  final bool heading;
  final bool strong;
  final bool muted;
  final bool centered;
  final Color? color;

  @override
  Widget build(BuildContext context) => Text(
        text,
        textAlign: centered ? TextAlign.center : TextAlign.start,
        style: (heading ? GoogleFonts.outfit() : GoogleFonts.inter()).copyWith(
          color: color ?? (muted ? AppTheme.textMuted : AppTheme.textLight),
          fontSize: size,
          fontWeight: heading || strong ? FontWeight.w600 : FontWeight.w400,
          height: 1.35,
        ),
      );
}

class _Check extends StatelessWidget {
  const _Check(this.text);
  final String text;

  @override
  Widget build(BuildContext context) => Row(
        children: [
          const Icon(Icons.check_rounded, size: 14, color: Color(0xFF16A34A)),
          const SizedBox(width: 8),
          Expanded(child: _Line(text, 12)),
        ],
      );
}

class _ToggleCard extends StatelessWidget {
  const _ToggleCard({required this.value, required this.onChanged});
  final bool value;
  final ValueChanged<bool>? onChanged;

  @override
  Widget build(BuildContext context) => Container(
        height: 80,
        padding: const EdgeInsets.symmetric(horizontal: 12),
        decoration: BoxDecoration(
          color: Colors.white,
          border: Border.all(color: AppTheme.borderColor),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Row(
          children: [
            Expanded(
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const _Line('Appointment reminders', 13, strong: true),
                  _Line(
                    value
                        ? '1 day and 1 hour before each visit'
                        : 'Push notifications turned off',
                    11,
                    muted: true,
                  ),
                ],
              ),
            ),
            Switch(value: value, onChanged: onChanged),
          ],
        ),
      );
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle(this.text);
  final String text;

  @override
  Widget build(BuildContext context) => Text(
        text,
        style: GoogleFonts.outfit(
          color: AppTheme.textDark,
          fontSize: 16,
          fontWeight: FontWeight.w600,
        ),
      );
}

class _Dose extends StatelessWidget {
  const _Dose(this.time, this.status, this.taken);
  final String time;
  final String status;
  final bool taken;

  @override
  Widget build(BuildContext context) {
    final color = taken ? const Color(0xFF16A34A) : const Color(0xFFB45309);
    return Container(
      height: 68,
      decoration: BoxDecoration(
        color: taken ? const Color(0xFFECFDF5) : const Color(0xFFFFFBEB),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Column(
        mainAxisAlignment: MainAxisAlignment.center,
        children: [
          _Line(time, 13, strong: true, color: color, centered: true),
          const SizedBox(height: 4),
          _Line(status, 11, color: color, centered: true),
        ],
      ),
    );
  }
}

class _Warning extends StatelessWidget {
  const _Warning({required this.title, required this.body});
  final String title;
  final String body;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: const Color(0xFFFFFBEB),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _Line(title, 12, strong: true, color: const Color(0xFFB45309)),
            const SizedBox(height: 4),
            _Line(body, 12),
          ],
        ),
      );
}

void _navigate(BuildContext context, int index) {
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
}
