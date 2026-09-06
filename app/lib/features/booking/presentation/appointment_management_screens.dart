import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';

class RescheduleAppointmentScreen extends StatefulWidget {
  const RescheduleAppointmentScreen({
    super.key,
    this.appointment = AppointmentDraft.sample,
  });

  final AppointmentDraft appointment;

  @override
  State<RescheduleAppointmentScreen> createState() =>
      _RescheduleAppointmentScreenState();
}

class _RescheduleAppointmentScreenState
    extends State<RescheduleAppointmentScreen> {
  static const _dates = [
    ('Fri', '14'),
    ('Sat', '15'),
    ('Mon', '17'),
    ('Tue', '18')
  ];
  static const _times = ['10:30 AM', '2:00 PM', '3:30 PM', '4:15 PM'];
  int _selectedDate = 0;
  String _selectedTime = '3:30 PM';

  void _confirm() {
    final date = _dates[_selectedDate];
    final updated = AppointmentDraft(
      doctor: widget.appointment.doctor,
      dateLabel: '${date.$1}, ${date.$2} Aug',
      timeLabel: _selectedTime,
      reason: widget.appointment.reason,
      reference: widget.appointment.reference,
      appointmentId: widget.appointment.appointmentId,
      clinic: widget.appointment.clinic,
      slot: widget.appointment.slot,
    );
    context.go('/appointments/details', extra: updated);
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Appointment time updated.')),
    );
  }

  @override
  Widget build(BuildContext context) {
    return _AppointmentManagementPage(
      title: 'Reschedule appointment',
      children: [
        _AppointmentSummary(
          appointment: widget.appointment,
          eyebrow: 'CURRENT APPOINTMENT',
        ),
        const _SectionHeading('Choose a new date'),
        Row(
          children: List.generate(_dates.length, (index) {
            final selected = _selectedDate == index;
            return Expanded(
              child: Padding(
                padding: EdgeInsets.only(right: index == 3 ? 0 : 8),
                child: _DateChoice(
                  weekday: _dates[index].$1,
                  day: _dates[index].$2,
                  selected: selected,
                  onTap: () => setState(() => _selectedDate = index),
                ),
              ),
            );
          }),
        ),
        const _SectionHeading('Available times'),
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: _times
              .map(
                (time) => _TimeChoice(
                  label: time,
                  selected: _selectedTime == time,
                  onTap: () => setState(() => _selectedTime = time),
                ),
              )
              .toList(),
        ),
        const _NoticeCard(
          title: 'Your current slot is still reserved',
          body: 'It will only change after you confirm the new time.',
          background: Color(0xFFFFFBEB),
          titleColor: Color(0xFFB45309),
        ),
        CareLinkPrimaryButton(
          label: 'Confirm new appointment time',
          onPressed: _confirm,
        ),
        CareLinkSecondaryButton(
          label: 'Keep current appointment',
          onPressed: () => context.pop(),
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
      children: [
        _AppointmentSummary(appointment: widget.appointment),
        const _NoticeCard(
          title: 'Cancellation policy',
          body:
              'Cancellation is free until 7:00 AM. Late cancellations may require clinic review.',
          background: Color(0xFFFFFBEB),
          titleColor: Color(0xFFB45309),
        ),
        const _SectionHeading('Why are you cancelling?'),
        ..._reasons.map(
          (reason) => _ReasonChoice(
            label: reason,
            selected: _reason == reason,
            onTap: () => setState(() => _reason = reason),
          ),
        ),
        const _NoticeCard(
          title: 'This action will release your selected time slot.',
          background: Color(0xFFFEF2F2),
          titleColor: Color(0xFFB91C1C),
        ),
        CareLinkDestructiveButton(
          label: _cancelling ? 'Cancelling...' : 'Cancel this appointment',
          onPressed: _cancelling ? null : _cancel,
        ),
        CareLinkSecondaryButton(
          label: 'Keep my appointment',
          onPressed: () => context.pop(),
        ),
      ],
    );
  }
}

class _AppointmentManagementPage extends StatelessWidget {
  const _AppointmentManagementPage({
    required this.title,
    required this.children,
  });

  final String title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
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
      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.fromLTRB(24, 4, 24, 12),
        child: CareLinkBottomNavigation(
          activeIndex: 2,
          onSelected: (index) => _navigateFromBottomBar(context, index),
        ),
      ),
    );
  }
}

class _AppointmentSummary extends StatelessWidget {
  const _AppointmentSummary({required this.appointment, this.eyebrow});

  final AppointmentDraft appointment;
  final String? eyebrow;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: _cardDecoration,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (eyebrow != null) ...[
            Text(
              eyebrow!,
              style: _label11.copyWith(color: AppTheme.brandText),
            ),
            const SizedBox(height: 8),
          ],
          Text(
            appointment.doctor.name,
            style: GoogleFonts.outfit(
              color: AppTheme.textDark,
              fontSize: 16,
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            '${appointment.doctor.specialty} • ${appointment.clinicName}',
            style: _label12,
          ),
          const SizedBox(height: 8),
          Text(
            '${appointment.dateLabel} 2026 • ${appointment.timeLabel}',
            style: _body13SemiBold,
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
        style: GoogleFonts.outfit(
          color: AppTheme.textDark,
          fontSize: 16,
          fontWeight: FontWeight.w600,
        ),
      );
}

class _DateChoice extends StatelessWidget {
  const _DateChoice({
    required this.weekday,
    required this.day,
    required this.selected,
    required this.onTap,
  });

  final String weekday;
  final String day;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Container(
          height: 58,
          decoration: BoxDecoration(
            color: selected ? const Color(0xFFE8F8F6) : Colors.white,
            border: Border.all(
              color: selected ? AppTheme.brandText : AppTheme.borderColor,
            ),
            borderRadius: BorderRadius.circular(12),
          ),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Text(
                weekday,
                style: _label11.copyWith(
                  color: selected ? AppTheme.brandText : AppTheme.textMuted,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                day,
                style: GoogleFonts.inter(
                  color: selected ? AppTheme.brandText : AppTheme.textDark,
                  fontSize: 16,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      );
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
  Widget build(BuildContext context) => InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Container(
          width: 167,
          height: 40,
          alignment: Alignment.center,
          decoration: BoxDecoration(
            color: selected ? AppTheme.primaryTeal : Colors.white,
            border: Border.all(
              color: selected ? AppTheme.primaryTeal : AppTheme.borderColor,
            ),
            borderRadius: BorderRadius.circular(12),
          ),
          child: Text(
            label,
            style: _body13SemiBold.copyWith(
              color: selected ? Colors.white : AppTheme.textDark,
              fontWeight: selected ? FontWeight.w600 : FontWeight.w500,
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
  Widget build(BuildContext context) => InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Container(
          height: 42,
          padding: const EdgeInsets.symmetric(horizontal: 12),
          decoration: BoxDecoration(
            color: Colors.white,
            border: Border.all(
              color: selected ? AppTheme.brandText : AppTheme.borderColor,
            ),
            borderRadius: BorderRadius.circular(12),
          ),
          child: Row(
            children: [
              Container(
                width: 18,
                height: 18,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: selected ? AppTheme.primaryTeal : Colors.transparent,
                  border: Border.all(
                    color: selected ? AppTheme.primaryTeal : AppTheme.textMuted,
                    width: 2,
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: _body13SemiBold.copyWith(
                    color: selected ? AppTheme.textDark : AppTheme.textLight,
                    fontWeight: selected ? FontWeight.w600 : FontWeight.w400,
                  ),
                ),
              ),
            ],
          ),
        ),
      );
}

class _NoticeCard extends StatelessWidget {
  const _NoticeCard({
    required this.title,
    required this.background,
    required this.titleColor,
    this.body,
  });

  final String title;
  final String? body;
  final Color background;
  final Color titleColor;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: background,
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(title,
                style: _label12.copyWith(
                    color: titleColor, fontWeight: FontWeight.w600)),
            if (body != null) ...[
              const SizedBox(height: 4),
              Text(body!, style: _label12.copyWith(color: AppTheme.textLight)),
            ],
          ],
        ),
      );
}

void _navigateFromBottomBar(BuildContext context, int index) {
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

BoxDecoration get _cardDecoration => BoxDecoration(
      color: AppTheme.surfaceColor,
      border: Border.all(color: AppTheme.borderColor),
      borderRadius: BorderRadius.circular(16),
    );

TextStyle get _label11 => GoogleFonts.inter(
      color: AppTheme.textMuted,
      fontSize: 11,
      fontWeight: FontWeight.w500,
    );

TextStyle get _label12 => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 12,
      height: 16 / 12,
    );

TextStyle get _body13SemiBold => GoogleFonts.inter(
      color: AppTheme.textDark,
      fontSize: 13,
      fontWeight: FontWeight.w600,
    );
