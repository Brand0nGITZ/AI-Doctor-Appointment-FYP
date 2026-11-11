import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';

class RescheduleAppointmentScreen extends StatefulWidget {
  const RescheduleAppointmentScreen({
    super.key,
    this.appointment = AppointmentDraft.sample,
    this.service,
  });

  final AppointmentDraft appointment;
  final BookingService? service;

  @override
  State<RescheduleAppointmentScreen> createState() =>
      _RescheduleAppointmentScreenState();
}

class _RescheduleAppointmentScreenState
    extends State<RescheduleAppointmentScreen> {
  late final BookingService _service;
  late Future<List<AppointmentSlotOption>> _slots;
  DateTime? _selectedDate;
  AppointmentSlotOption? _selectedSlot;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? BookingService();
    _loadSlots();
  }

  void _loadSlots() {
    final doctorId = widget.appointment.slot?.doctorId;
    _slots = doctorId == null
        ? Future.value(const <AppointmentSlotOption>[])
        : _service.doctorSlots(doctorId);
  }

  List<AppointmentSlotOption> _otherSlots(List<AppointmentSlotOption> all) {
    final currentSlotId = widget.appointment.slot?.id;
    return all.where((slot) => slot.id != currentSlotId).toList();
  }

  Future<void> _confirm() async {
    final appointmentId = widget.appointment.appointmentId;
    final slot = _selectedSlot;
    if (appointmentId == null || slot == null) return;
    setState(() => _saving = true);
    try {
      final updated = await _service.reschedule(
        appointmentId: appointmentId,
        slotId: slot.id,
      );
      if (!mounted) return;
      context.go('/appointments/details', extra: updated);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Appointment moved. Your new time is confirmed.'),
        ),
      );
    } catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(apiError(error))),
      );
      setState(() {
        _saving = false;
        _selectedSlot = null;
        _loadSlots();
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return _AppointmentManagementPage(
      title: 'Reschedule appointment',
      actions: FutureBuilder<List<AppointmentSlotOption>>(
        future: _slots,
        builder: (context, snapshot) {
          final canChoose =
              snapshot.hasData && _otherSlots(snapshot.data!).isNotEmpty;
          return Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (canChoose)
                CareLinkPrimaryButton(
                  label: _saving ? 'Saving...' : 'Confirm new appointment time',
                  onPressed: _saving || _selectedSlot == null ? null : _confirm,
                ),
              TextButton(
                onPressed: () => context.pop(),
                child: const Text('Keep current appointment'),
              ),
            ],
          );
        },
      ),
      children: [
        _AppointmentSummary(
          appointment: widget.appointment,
          band: 'CURRENT APPOINTMENT',
        ),
        FutureBuilder<List<AppointmentSlotOption>>(
          future: _slots,
          builder: (context, snapshot) {
            if (snapshot.connectionState == ConnectionState.waiting) {
              return const Padding(
                padding: EdgeInsets.symmetric(vertical: 32),
                child: Center(child: CircularProgressIndicator()),
              );
            }
            if (snapshot.hasError) {
              return Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  _NoticeCard(
                    title: apiError(snapshot.error!),
                    tone: _NoticeTone.red,
                  ),
                  const SizedBox(height: 12),
                  CareLinkSecondaryButton(
                    label: 'Try again',
                    onPressed: () => setState(_loadSlots),
                  ),
                ],
              );
            }
            return _slotChoices(_otherSlots(snapshot.data ?? const []));
          },
        ),
      ],
    );
  }

  Widget _slotChoices(List<AppointmentSlotOption> slots) {
    if (slots.isEmpty) {
      return const _NoticeCard(
        title: 'No other times are available',
        body: 'This doctor has no other open times right now. '
            'Your current appointment has not changed.',
        tone: _NoticeTone.amber,
      );
    }
    final dates = <DateTime>[];
    for (final slot in slots) {
      if (!dates.any((date) => DateUtils.isSameDay(date, slot.date))) {
        dates.add(slot.date);
      }
    }
    final selectedDate = dates.firstWhere(
      (date) => DateUtils.isSameDay(date, _selectedDate),
      orElse: () => dates.first,
    );
    final daySlots = slots
        .where((slot) => DateUtils.isSameDay(slot.date, selectedDate))
        .toList();
    final selectedSlot = _selectedSlot;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const SizedBox(height: 8),
        const _SectionHeading('Choose a new date'),
        const SizedBox(height: 10),
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: Row(
            children: dates.map((date) {
              final label = appointmentDateLabel(date).split(', ');
              final dayMonth = label[1].split(' ');
              return Padding(
                padding: const EdgeInsets.only(right: 8),
                child: _DateChoice(
                  weekday: label[0],
                  day: dayMonth.first,
                  month: dayMonth.length > 1 ? dayMonth[1] : '',
                  selected: DateUtils.isSameDay(date, selectedDate),
                  onTap: () => setState(() {
                    _selectedDate = date;
                    _selectedSlot = null;
                  }),
                ),
              );
            }).toList(),
          ),
        ),
        const SizedBox(height: 20),
        const _SectionHeading('Available times'),
        const SizedBox(height: 10),
        GridView.count(
          crossAxisCount: 3,
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          mainAxisSpacing: 8,
          crossAxisSpacing: 8,
          childAspectRatio: 110 / 48,
          children: daySlots
              .map(
                (slot) => _TimeChoice(
                  label: appointmentTimeLabel(slot.startTime),
                  selected: selectedSlot?.id == slot.id,
                  onTap: () => setState(() => _selectedSlot = slot),
                ),
              )
              .toList(),
        ),
        const SizedBox(height: 16),
        const _NoticeCard(
          title: 'Your current slot is still reserved',
          body: 'It only changes when you confirm. The new time is confirmed '
              'straight away, and you get a new attendance QR for it.',
          tone: _NoticeTone.plain,
        ),
      ],
    );
  }
}

class CancelAppointmentScreen extends StatefulWidget {
  const CancelAppointmentScreen({
    super.key,
    this.appointment = AppointmentDraft.sample,
    this.service,
  });

  final AppointmentDraft appointment;
  final BookingService? service;

  @override
  State<CancelAppointmentScreen> createState() =>
      _CancelAppointmentScreenState();
}

class _CancelAppointmentScreenState extends State<CancelAppointmentScreen> {
  static const _reasons = [
    'I am feeling better',
    'I need a different time',
    'Other reason',
  ];
  String _reason = _reasons[1];
  late final BookingService _service;
  bool _cancelling = false;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? BookingService();
  }

  Future<void> _cancel() async {
    final appointmentId = widget.appointment.appointmentId;
    if (appointmentId == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
            content: Text('This appointment cannot be cancelled online.')),
      );
      return;
    }
    setState(() => _cancelling = true);
    try {
      await _service.cancel(appointmentId);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Appointment cancelled: $_reason.')),
      );
      context.go('/home');
    } catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(apiError(error))),
      );
      setState(() => _cancelling = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return _AppointmentManagementPage(
      title: 'Cancel appointment',
      actions: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          CareLinkDestructiveButton(
            label: _cancelling ? 'Cancelling...' : 'Cancel this appointment',
            onPressed: _cancelling ? null : _cancel,
          ),
          TextButton(
            onPressed: () => context.pop(),
            child: const Text('Keep my appointment'),
          ),
        ],
      ),
      children: [
        _AppointmentSummary(
          appointment: widget.appointment,
          band: widget.appointment.clinicName,
        ),
        const SizedBox(height: 4),
        const _NoticeCard(
          title: 'Cancellation policy',
          body:
              'Cancellation is free until 7:00 AM. Late cancellations may require clinic review.',
          tone: _NoticeTone.amber,
        ),
        const SizedBox(height: 8),
        const _SectionHeading('Why are you cancelling?'),
        Semantics(
          container: true,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              for (final reason in _reasons) ...[
                _ReasonChoice(
                  label: reason,
                  selected: _reason == reason,
                  onTap: () => setState(() => _reason = reason),
                ),
                const SizedBox(height: 10),
              ],
            ],
          ),
        ),
        Text(
          'This action will release your selected time slot.',
          style: _body15,
        ),
      ],
    );
  }
}

class _AppointmentManagementPage extends StatelessWidget {
  const _AppointmentManagementPage({
    required this.title,
    required this.children,
    required this.actions,
  });

  final String title;
  final List<Widget> children;

  /// The screen's decision, pinned above the system navigation.
  final Widget actions;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(title: title, onBack: () => context.pop()),
                  const SizedBox(height: 12),
                  for (var index = 0; index < children.length; index++) ...[
                    if (index > 0) const SizedBox(height: 12),
                    children[index],
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
      bottomNavigationBar: CareLinkActionBar(child: actions),
    );
  }
}

/// The appointment being changed, on a grey band: it is the old state.
class _AppointmentSummary extends StatelessWidget {
  const _AppointmentSummary({required this.appointment, required this.band});

  final AppointmentDraft appointment;
  final String band;

  @override
  Widget build(BuildContext context) {
    return CareLinkTicket(
      bandTitle: band,
      bandColor: AppTheme.mutedBand,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            appointment.doctor.name,
            style: AppType.text(
              color: AppTheme.textDark,
              fontSize: 17,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 2),
          Text(
            '${appointment.doctor.specialty} • ${appointment.clinicName}',
            style: _body15,
          ),
          const SizedBox(height: 8),
          Text(
            '${appointment.dateLabel} 2026 • ${appointment.timeLabel}',
            style: AppType.mono(color: AppTheme.textDark, fontSize: 16),
          ),
        ],
      ),
    );
  }
}

class _SectionHeading extends StatelessWidget {
  const _SectionHeading(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Text(
        text,
        style: AppType.text(
          color: AppTheme.textDark,
          fontSize: 17,
          fontWeight: FontWeight.w700,
        ),
      );
}

class _DateChoice extends StatelessWidget {
  const _DateChoice({
    required this.weekday,
    required this.day,
    required this.month,
    required this.selected,
    required this.onTap,
  });

  final String weekday;
  final String day;
  final String month;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final ink = selected ? Colors.white : AppTheme.textDark;
    final soft = selected ? Colors.white : AppTheme.textLight;
    return Semantics(
      selected: selected,
      button: true,
      label: '$weekday $day $month',
      child: Material(
        color: selected ? AppTheme.deepTeal : AppTheme.surfaceColor,
        shape: RoundedRectangleBorder(
          side: BorderSide(
              color: selected ? AppTheme.deepTeal : AppTheme.borderColor),
          borderRadius: BorderRadius.circular(12),
        ),
        child: InkWell(
          onTap: onTap,
          borderRadius: BorderRadius.circular(12),
          child: SizedBox(
            width: 76,
            height: 76,
            child: ExcludeSemantics(
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Text(weekday, style: AppType.text(color: soft, fontSize: 13)),
                  Text(day,
                      style: AppType.mono(
                          color: ink, fontSize: 22, height: 28 / 22)),
                  Text(month, style: AppType.text(color: soft, fontSize: 13)),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _TimeChoice extends StatelessWidget {
  const _TimeChoice({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Semantics(
        selected: selected,
        button: true,
        child: Material(
          color: selected ? AppTheme.deepTeal : AppTheme.surfaceColor,
          shape: RoundedRectangleBorder(
            side: BorderSide(
                color: selected ? AppTheme.deepTeal : AppTheme.borderColor),
            borderRadius: BorderRadius.circular(12),
          ),
          child: InkWell(
            onTap: onTap,
            borderRadius: BorderRadius.circular(12),
            child: Center(
              child: FittedBox(
                fit: BoxFit.scaleDown,
                child: Text(
                  label,
                  style: AppType.mono(
                    color: selected ? Colors.white : AppTheme.textDark,
                    fontSize: 15,
                  ),
                ),
              ),
            ),
          ),
        ),
      );
}

class _ReasonChoice extends StatelessWidget {
  const _ReasonChoice({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Semantics(
        inMutuallyExclusiveGroup: true,
        checked: selected,
        child: Material(
          color: AppTheme.surfaceColor,
          shape: RoundedRectangleBorder(
            side: BorderSide(
              color: selected ? AppTheme.deepTeal : AppTheme.borderColor,
              width: selected ? 2 : 1,
            ),
            borderRadius: BorderRadius.circular(12),
          ),
          child: InkWell(
            onTap: onTap,
            borderRadius: BorderRadius.circular(12),
            child: Container(
              height: 54,
              padding: const EdgeInsets.symmetric(horizontal: 14),
              child: Row(
                children: [
                  Container(
                    width: 22,
                    height: 22,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      border: Border.all(
                        color:
                            selected ? AppTheme.deepTeal : AppTheme.textMuted,
                        width: 2,
                      ),
                    ),
                    alignment: Alignment.center,
                    child: selected
                        ? Container(
                            width: 10,
                            height: 10,
                            decoration: const BoxDecoration(
                              shape: BoxShape.circle,
                              color: AppTheme.deepTeal,
                            ),
                          )
                        : null,
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Text(
                      label,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: AppType.text(
                        color: AppTheme.textDark,
                        fontSize: 16,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
}

enum _NoticeTone { plain, amber, red }

class _NoticeCard extends StatelessWidget {
  const _NoticeCard({
    required this.title,
    required this.tone,
    this.body,
  });

  final String title;
  final String? body;
  final _NoticeTone tone;

  @override
  Widget build(BuildContext context) {
    final (background, border, ink, icon) = switch (tone) {
      _NoticeTone.plain => (
          AppTheme.surfaceColor,
          AppTheme.borderColor,
          AppTheme.deepTeal,
          Icons.info_outline_rounded,
        ),
      _NoticeTone.amber => (
          const Color(0xFFFFF6E5),
          const Color(0xFFF0D9A8),
          AppTheme.amberInk,
          Icons.info_outline_rounded,
        ),
      _NoticeTone.red => (
          AppTheme.redWash,
          const Color(0xFFEBC5C7),
          AppTheme.redInk,
          Icons.error_outline_rounded,
        ),
    };
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: background,
        border: Border.all(color: border),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.only(top: 1),
            child: Icon(icon, size: 18, color: ink),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title,
                    style: AppType.text(
                        color: tone == _NoticeTone.red
                            ? AppTheme.redInk
                            : AppTheme.textDark,
                        fontSize: 15,
                        fontWeight: FontWeight.w700,
                        height: 20 / 15)),
                if (body != null) ...[
                  const SizedBox(height: 2),
                  Text(body!, style: _body15),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

TextStyle get _body15 => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );
