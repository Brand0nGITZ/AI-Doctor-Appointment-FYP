import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/services/push_notification_service.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/medication/data/medication_service.dart';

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
                color: AppTheme.deepTeal,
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
                color: AppTheme.deepTeal,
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
          label: 'Appointment reminders',
          detail: _enabled
              ? '1 day and 1 hour before each visit'
              : 'Push notifications turned off',
          value: _enabled,
          onChanged: _saving ? null : _setEnabled,
        ),
        CareLinkPrimaryButton(
          label: 'View appointment',
          onPressed: () => context.push('/appointments/details'),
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
  const MedicineReminderScreen({super.key, this.service});

  final MedicationService? service;

  @override
  State<MedicineReminderScreen> createState() => _MedicineReminderScreenState();
}

class _MedicineReminderScreenState extends State<MedicineReminderScreen> {
  late final MedicationService _service = widget.service ?? MedicationService();
  MedicationSchedule? _schedule;
  bool _loadFailed = false;
  bool _busy = false;
  String? _notice;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loadFailed = false);
    try {
      final schedule = await _service.today();
      if (mounted) setState(() => _schedule = schedule);
    } catch (_) {
      if (mounted) setState(() => _loadFailed = true);
    }
  }

  /// Runs a change on the server. The server's reply is the new schedule.
  Future<void> _update(
    Future<MedicationSchedule> Function() change,
    String Function(MedicationSchedule schedule) success,
  ) async {
    setState(() {
      _busy = true;
      _notice = null;
    });
    try {
      final schedule = await change();
      if (!mounted) return;
      setState(() {
        _schedule = schedule;
        _notice = success(schedule);
      });
    } catch (error) {
      if (mounted) setState(() => _notice = _problem(error));
      await _load();
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  String _problem(Object error) {
    if (error is DioException) {
      final data = error.response?.data;
      if (data is Map && data['message'] is String) {
        return data['message'] as String;
      }
    }
    return 'Could not save that. Please try again.';
  }

  Future<void> _setEnabled(bool value) async {
    final schedule = _schedule;
    if (schedule == null) return;
    setState(() => _busy = true);
    try {
      final saved = await _service.setReminders(value);
      if (!mounted) return;
      setState(() => _schedule = MedicationSchedule(
            doses: schedule.doses,
            asNeeded: schedule.asNeeded,
            nextDoseLabel: schedule.nextDoseLabel,
            remindersEnabled: saved,
          ));
    } catch (_) {
      if (mounted) {
        setState(
            () => _notice = 'Could not update reminders. Please try again.');
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final schedule = _schedule;
    return _ReminderPage(
      title: 'Medicine reminder',
      activeIndex: 0,
      children: schedule == null
          ? [
              _Card(children: [
                _Line(
                  _loadFailed
                      ? 'Could not load your medicine'
                      : 'Loading your medicine...',
                  14,
                ),
                if (_loadFailed)
                  TextButton(onPressed: _load, child: const Text('Try again')),
              ]),
            ]
          : _content(schedule),
    );
  }

  List<Widget> _content(MedicationSchedule schedule) {
    if (!schedule.active) {
      return const [
        _Hero(
          eyebrow: 'NO ACTIVE COURSE',
          title: 'No medicine to take',
          subtitle: 'Reminders start after you pay for a treatment.',
        ),
      ];
    }
    final due = schedule.due;
    final next = schedule.nextDoseLabel;
    return [
      _Hero(
        bandColor: due.isNotEmpty ? AppTheme.amberInk : AppTheme.deepTeal,
        eyebrow: due.isNotEmpty
            ? 'DUE NOW • ${due.first.timeLabel}'
            : next != null
                ? 'NEXT DOSE • ${next.toUpperCase()}'
                : 'TODAY',
        title:
            due.isNotEmpty ? 'Time to take your medicine' : 'You’re up to date',
      ),
      if (_notice != null) _Line(_notice!, 13, strong: true, centered: true),
      if (schedule.doses.isNotEmpty) ...[
        const _SectionTitle('Today’s schedule'),
        for (final dose in schedule.doses)
          _DoseCard(
            dose: dose,
            onTaken: dose.isDue && !_busy
                ? () => _update(
                      () => _service.markTaken(dose.id),
                      (_) => '${dose.medicationName} marked as taken.',
                    )
                : null,
          ),
      ],
      if (due.isNotEmpty)
        CareLinkSecondaryButton(
          label: 'Snooze for 10 minutes',
          onPressed: _busy
              ? null
              : () => _update(
                    _service.snooze,
                    (_) => 'We’ll remind you again in 10 minutes.',
                  ),
        ),
      if (schedule.asNeeded.isNotEmpty) ...[
        const _SectionTitle('Take when needed'),
        for (final medicine in schedule.asNeeded)
          _Card(children: [
            _Line(medicine.medicationName, 15, heading: true),
            _Line(medicine.dosage, 13),
            _Line('Prescribed by ${medicine.doctorName}', 11, muted: true),
          ]),
      ],
      const _Warning(
        title: 'Medicine safety',
        body:
            'If you miss a dose, do not double the next dose. Follow your prescription instructions.',
      ),
      _ToggleCard(
        label: 'Medicine reminders',
        detail: schedule.remindersEnabled
            ? 'A notification at each dose time'
            : 'Push notifications turned off',
        value: schedule.remindersEnabled,
        onChanged: _busy ? null : _setEnabled,
      ),
      if (next != null)
        _Line('Next dose: $next', 11, muted: true, centered: true),
    ];
  }
}

class _DoseCard extends StatelessWidget {
  const _DoseCard({required this.dose, required this.onTaken});
  final MedicationDose dose;
  final VoidCallback? onTaken;

  @override
  Widget build(BuildContext context) {
    final (label, tone) = dose.isTaken
        ? ('Taken', StampTone.teal)
        : dose.isMissed
            ? ('Missed', StampTone.red)
            : dose.isDue
                ? ('Due now', StampTone.amber)
                : ('Upcoming', StampTone.muted);
    return _Card(
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(child: _Line(dose.medicationName, 16, heading: true)),
            const SizedBox(width: 8),
            CareLinkStamp(label: label, tone: tone, large: false),
          ],
        ),
        _Line(dose.instruction, 15, strong: true, color: AppTheme.deepTeal),
        Text(
          '${dose.timeLabel} • Dose ${dose.doseNumber} of ${dose.totalDoses}',
          style: AppType.mono(
            color: AppTheme.textLight,
            fontSize: 14,
            fontWeight: FontWeight.w500,
          ),
        ),
        if (dose.isDue)
          CareLinkPrimaryButton(
            label: 'Mark as taken',
            icon: Icons.check_rounded,
            onPressed: onTaken,
          ),
      ],
    );
  }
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
          bottom: false,
          child: Align(
            alignment: Alignment.topCenter,
            child: SingleChildScrollView(
              padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 390),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    CareLinkAppBar(title: title, onBack: () => context.pop()),
                    for (var index = 0; index < children.length; index++) ...[
                      SizedBox(height: index == 0 ? 8 : 12),
                      children[index],
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
        bottomNavigationBar: CareLinkBottomNavigation(
          activeIndex: activeIndex,
          onSelected: (index) => _navigate(context, index),
        ),
      );
}

/// The reminder's headline on a ticket: when it is, then what to do.
class _Hero extends StatelessWidget {
  const _Hero({
    required this.eyebrow,
    required this.title,
    this.subtitle,
    this.bandColor = AppTheme.deepTeal,
  });
  final String eyebrow;
  final String title;
  final String? subtitle;
  final Color bandColor;

  @override
  Widget build(BuildContext context) => CareLinkTicket(
        bandTitle: eyebrow,
        bandColor: bandColor,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              title,
              style: AppType.text(
                color: AppTheme.textDark,
                fontSize: 22,
                fontWeight: FontWeight.w700,
                height: 28 / 22,
              ),
            ),
            if (subtitle != null) ...[
              const SizedBox(height: 4),
              _Line(subtitle!, 15),
            ],
          ],
        ),
      );
}

class _Card extends StatelessWidget {
  const _Card({required this.children});
  final List<Widget> children;

  @override
  Widget build(BuildContext context) => CareLinkCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            for (var index = 0; index < children.length; index++) ...[
              if (index > 0) const SizedBox(height: 6),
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
        style: AppType.text(
          color: color ??
              (heading
                  ? AppTheme.textDark
                  : muted
                      ? AppTheme.textMuted
                      : AppTheme.textLight),
          // Older patients read these; nothing goes below 14.
          fontSize: size < 14 ? 14 : size,
          fontWeight: heading || strong ? FontWeight.w700 : FontWeight.w400,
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
          Container(
            width: 24,
            height: 24,
            decoration: const BoxDecoration(
              color: AppTheme.tealWash,
              shape: BoxShape.circle,
            ),
            child: const Icon(Icons.check_rounded,
                size: 16, color: AppTheme.deepTeal),
          ),
          const SizedBox(width: 10),
          Expanded(child: _Line(text, 15, color: AppTheme.textDark)),
        ],
      );
}

class _ToggleCard extends StatelessWidget {
  const _ToggleCard({
    required this.label,
    required this.detail,
    required this.value,
    required this.onChanged,
  });
  final String label;
  final String detail;
  final bool value;
  final ValueChanged<bool>? onChanged;

  @override
  Widget build(BuildContext context) => CareLinkCard(
        padding: const EdgeInsets.fromLTRB(16, 12, 12, 12),
        child: Row(
          children: [
            const Icon(Icons.notifications_none_rounded,
                size: 22, color: AppTheme.deepTeal),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  _Line(label, 15, heading: true),
                  _Line(detail, 14),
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
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(top: 8),
        child: Text(
          text,
          style: AppType.text(
            color: AppTheme.textDark,
            fontSize: 17,
            fontWeight: FontWeight.w700,
          ),
        ),
      );
}

class _Warning extends StatelessWidget {
  const _Warning({required this.title, required this.body});
  final String title;
  final String body;

  @override
  Widget build(BuildContext context) => CareLinkCard(
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Icon(Icons.info_outline_rounded,
                size: 20, color: AppTheme.amberInk),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  _Line(title, 15, heading: true),
                  const SizedBox(height: 2),
                  _Line(body, 15),
                ],
              ),
            ),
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
      context.go('/appointments');
    case 3:
      context.go('/profile');
  }
}
