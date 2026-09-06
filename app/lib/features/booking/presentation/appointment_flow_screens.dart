import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';

class DoctorProfileScreen extends StatelessWidget {
  const DoctorProfileScreen({super.key, this.doctor = DoctorOption.sarah});

  final DoctorOption doctor;

  @override
  Widget build(BuildContext context) {
    return _BookingPage(
      title: 'Doctor profile',
      children: [
        Container(
          constraints: const BoxConstraints(minHeight: 184),
          padding: const EdgeInsets.symmetric(vertical: 16),
          decoration: _cardDecoration(radius: 18),
          child: Column(
            children: [
              Container(
                width: 68,
                height: 68,
                decoration: const BoxDecoration(
                  color: Color(0xFFE8F8F6),
                  shape: BoxShape.circle,
                ),
                alignment: Alignment.center,
                child: const Icon(
                  Icons.medical_services_outlined,
                  color: AppTheme.brandText,
                  size: 32,
                ),
              ),
              const SizedBox(height: 6),
              Text(doctor.name, style: _heading20, textAlign: TextAlign.center),
              const SizedBox(height: 2),
              Text(
                '${doctor.specialty} • ${doctor.registrationNumber}',
                style: _body14,
                textAlign: TextAlign.center,
              ),
              const SizedBox(height: 6),
              CareLinkStatusBadge(label: '${doctor.matchPercent}% match'),
            ],
          ),
        ),
        const SizedBox(height: 13),
        Container(
          constraints: const BoxConstraints(minHeight: 72),
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(14),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              _Metric('${doctor.yearsExperience} yrs', 'Experience'),
              const _Metric('4.9', 'Rating'),
              _Metric('RM${doctor.fee}', 'From'),
            ],
          ),
        ),
        const SizedBox(height: 13),
        const CareLinkSectionTitle('About'),
        const SizedBox(height: 6),
        Text(
          'Experienced in primary care, women’s health, preventive medicine, '
          'and acute headache assessment. Languages: English, Malay, Mandarin.',
          style: _body14,
        ),
        const SizedBox(height: 13),
        const CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: 'Kuala Lumpur Family Clinic',
          subtitle: '12 Jalan Ampang • 1.2 km',
          meta: 'Open today until 8:00 PM',
        ),
        const SizedBox(height: 13),
        Text(
          'Next available: Today at 3:30 PM',
          style: GoogleFonts.inter(
            color: AppTheme.brandText,
            fontSize: 14,
            fontWeight: FontWeight.w500,
          ),
        ),
        const SizedBox(height: 13),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'Choose appointment time',
            onPressed: () => context.push('/book/time', extra: doctor),
          ),
        ),
      ],
    );
  }
}

class AppointmentTimeScreen extends StatefulWidget {
  const AppointmentTimeScreen({
    super.key,
    this.doctor = DoctorOption.sarah,
    this.existing,
  });

  final DoctorOption doctor;
  final AppointmentDraft? existing;

  @override
  State<AppointmentTimeScreen> createState() => _AppointmentTimeScreenState();
}

class _AppointmentTimeScreenState extends State<AppointmentTimeScreen> {
  final _reasonController = TextEditingController();
  int _selectedDate = 0;
  int _selectedTime = 4;

  static const _dates = [
    ('Thu', '13'),
    ('Fri', '14'),
    ('Sat', '15'),
    ('Mon', '17'),
    ('Tue', '18'),
  ];
  static const _times = [
    '9:00 AM',
    '10:30 AM',
    '11:45 AM',
    '2:00 PM',
    '3:30 PM',
    '5:15 PM',
  ];

  @override
  void initState() {
    super.initState();
    _reasonController.text = widget.existing?.reason ??
        'Severe headache since this morning, 7/10. No fever reported.';
    if (widget.existing != null) {
      final match = _times.indexOf(widget.existing!.timeLabel);
      if (match >= 0) _selectedTime = match;
    }
  }

  @override
  void dispose() {
    _reasonController.dispose();
    super.dispose();
  }

  void _continue() {
    final reason = _reasonController.text.trim();
    if (reason.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Enter a reason for your visit.')),
      );
      return;
    }
    final date = _dates[_selectedDate];
    final appointment = AppointmentDraft(
      doctor: widget.doctor,
      dateLabel: '${date.$1}, ${date.$2} Aug',
      timeLabel: _times[_selectedTime],
      reason: reason,
      reference: widget.existing?.reference ?? 'CL-88421',
    );
    context.push('/book/confirmed', extra: appointment);
  }

  @override
  Widget build(BuildContext context) {
    return _BookingPage(
      title: 'Select appointment time',
      children: [
        CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: widget.doctor.name,
          subtitle: '${widget.doctor.specialty} • KL Family Clinic',
          meta: 'In-person consultation • From RM${widget.doctor.fee}',
        ),
        const SizedBox(height: 13),
        const CareLinkSectionTitle('August 2026'),
        const SizedBox(height: 8),
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: List.generate(_dates.length, (index) {
            final selected = index == _selectedDate;
            return InkWell(
              onTap: () => setState(() => _selectedDate = index),
              borderRadius: BorderRadius.circular(14),
              child: Container(
                width: 62,
                height: 72,
                decoration: BoxDecoration(
                  color: selected ? AppTheme.primaryTeal : Colors.white,
                  border:
                      selected ? null : Border.all(color: AppTheme.borderColor),
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Text(
                      _dates[index].$1,
                      style: _choiceStyle(selected, 12),
                    ),
                    const SizedBox(height: 3),
                    Text(
                      _dates[index].$2,
                      style: _choiceStyle(selected, 14),
                    ),
                  ],
                ),
              ),
            );
          }),
        ),
        const SizedBox(height: 13),
        const CareLinkSectionTitle('Available times'),
        const SizedBox(height: 8),
        GridView.builder(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          itemCount: _times.length,
          gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: 3,
            crossAxisSpacing: 9,
            mainAxisSpacing: 12,
            mainAxisExtent: 44,
          ),
          itemBuilder: (context, index) {
            final selected = index == _selectedTime;
            return InkWell(
              onTap: () => setState(() => _selectedTime = index),
              borderRadius: BorderRadius.circular(12),
              child: Container(
                decoration: BoxDecoration(
                  color: selected ? AppTheme.primaryTeal : Colors.white,
                  border:
                      selected ? null : Border.all(color: AppTheme.borderColor),
                  borderRadius: BorderRadius.circular(12),
                ),
                alignment: Alignment.center,
                child: Text(_times[index], style: _choiceStyle(selected, 14)),
              ),
            );
          },
        ),
        const SizedBox(height: 13),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkTextField(
            controller: _reasonController,
            label: 'Reason for visit',
            hintText: 'Describe your main symptom',
            supportingText: 'Visible to the clinic before your visit.',
            maxLength: 500,
            textInputAction: TextInputAction.done,
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: widget.existing == null
                ? 'Review appointment'
                : 'Confirm new appointment time',
            onPressed: _continue,
          ),
        ),
      ],
    );
  }
}

class AppointmentBookedScreen extends StatelessWidget {
  const AppointmentBookedScreen({
    super.key,
    this.appointment = AppointmentDraft.sample,
  });

  final AppointmentDraft appointment;

  @override
  Widget build(BuildContext context) {
    return _BookingPage(
      title: 'Appointment booked',
      gap: 17,
      children: [
        Align(
          child: Container(
            width: 88,
            height: 88,
            decoration: BoxDecoration(
              color: const Color(0xFFECFDF5),
              borderRadius: BorderRadius.circular(28),
            ),
            alignment: Alignment.center,
            child: const Icon(
              Icons.check_rounded,
              color: Color(0xFF16A34A),
              size: 40,
            ),
          ),
        ),
        Text(
          'You’re all set',
          textAlign: TextAlign.center,
          style: GoogleFonts.outfit(
            color: AppTheme.textDark,
            fontSize: 24,
            fontWeight: FontWeight.w600,
          ),
        ),
        Text(
          'A confirmation has been sent to your email and phone.',
          textAlign: TextAlign.center,
          style: _body14,
        ),
        const Align(child: CareLinkStatusBadge(label: 'Confirmed')),
        CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: appointment.doctor.name,
          subtitle: 'KL Family Clinic • In person',
          meta:
              '${appointment.dateLabel} • ${appointment.timeLabel} • Ref ${appointment.reference}',
        ),
        Container(
          constraints: const BoxConstraints(minHeight: 148),
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Before your visit', style: _body14Medium),
              const SizedBox(height: 7),
              Text(
                '• Arrive 10 minutes early\n'
                '• Bring your MyKad/passport\n'
                '• Upload relevant reports before arrival',
                style: _body14,
              ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'View appointment details',
            onPressed: () =>
                context.push('/appointments/details', extra: appointment),
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkSecondaryButton(
            label: 'Return to home',
            onPressed: () => context.go('/home'),
          ),
        ),
      ],
    );
  }
}

class AppointmentDetailsScreen extends StatelessWidget {
  const AppointmentDetailsScreen({
    super.key,
    this.appointment = AppointmentDraft.sample,
  });

  final AppointmentDraft appointment;

  void _showQr(BuildContext context) {
    showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Clinic check-in QR'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.qr_code_2_rounded, size: 180),
            const SizedBox(height: 12),
            Text(
              appointment.reference,
              style: GoogleFonts.inter(fontWeight: FontWeight.w600),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return _BookingPage(
      title: 'Appointment details',
      children: [
        const Align(child: CareLinkStatusBadge(label: 'Confirmed')),
        const SizedBox(height: 13),
        CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: appointment.doctor.name,
          subtitle: '${appointment.doctor.specialty} • In person',
          meta:
              '${appointment.dateLabel} • ${appointment.timeLabel} • ${appointment.reference}',
        ),
        const SizedBox(height: 13),
        Container(
          constraints: const BoxConstraints(minHeight: 128),
          padding: const EdgeInsets.all(16),
          decoration: _cardDecoration(),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Kuala Lumpur Family Clinic', style: _body14Medium),
              const SizedBox(height: 7),
              Text('12 Jalan Ampang, 50450 Kuala Lumpur', style: _body14),
              const SizedBox(height: 7),
              Text(
                'Open directions  →',
                style: GoogleFonts.inter(
                  color: AppTheme.brandText,
                  fontSize: 14,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 13),
        Container(
          constraints: const BoxConstraints(minHeight: 116),
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(14),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Reason for visit', style: _body14Medium),
              const SizedBox(height: 6),
              Text(appointment.reason, style: _body14),
            ],
          ),
        ),
        const SizedBox(height: 13),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'Show check-in QR',
            onPressed: () => _showQr(context),
          ),
        ),
        const SizedBox(height: 13),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkSecondaryButton(
            label: 'Reschedule appointment',
            onPressed: () => context.push(
              '/appointments/reschedule',
              extra: appointment,
            ),
          ),
        ),
        const SizedBox(height: 13),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkDestructiveButton(
            label: 'Cancel appointment',
            onPressed: () => context.push(
              '/appointments/cancel',
              extra: appointment,
            ),
          ),
        ),
        const SizedBox(height: 8),
        Text(
          'Free cancellation until 3:30 PM on 12 Aug. Late cancellation may incur a clinic fee.',
          textAlign: TextAlign.center,
          style: GoogleFonts.inter(
            color: AppTheme.textMuted,
            fontSize: 12,
            fontWeight: FontWeight.w500,
            height: 16 / 12,
            letterSpacing: 0.2,
          ),
        ),
      ],
    );
  }
}

class _BookingPage extends StatelessWidget {
  const _BookingPage({
    required this.title,
    required this.children,
    this.gap = 0,
  });

  final String title;
  final List<Widget> children;
  final double gap;

  @override
  Widget build(BuildContext context) {
    final content = gap == 0
        ? children
        : [
            for (var index = 0; index < children.length; index++) ...[
              if (index > 0) SizedBox(height: gap),
              children[index],
            ],
          ];
    return Scaffold(
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 0, 24, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 342),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: title,
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 13),
                  ...content,
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _Metric extends StatelessWidget {
  const _Metric(this.value, this.label);

  final String value;
  final String label;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 80,
      child: Column(
        children: [
          Text(value, style: _body14Medium),
          const SizedBox(height: 2),
          Text(
            label,
            style: GoogleFonts.inter(
              color: AppTheme.textLight,
              fontSize: 12,
              fontWeight: FontWeight.w500,
              letterSpacing: 0.2,
            ),
          ),
        ],
      ),
    );
  }
}

BoxDecoration _cardDecoration({double radius = 16}) => BoxDecoration(
      color: AppTheme.surfaceColor,
      border: Border.all(color: AppTheme.borderColor),
      borderRadius: BorderRadius.circular(radius),
    );

TextStyle get _heading20 => GoogleFonts.outfit(
      color: AppTheme.textDark,
      fontSize: 20,
      fontWeight: FontWeight.w600,
      height: 28 / 20,
    );

TextStyle get _body14 => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 14,
      height: 20 / 14,
    );

TextStyle get _body14Medium => GoogleFonts.inter(
      color: AppTheme.textDark,
      fontSize: 14,
      fontWeight: FontWeight.w500,
      height: 20 / 14,
    );

TextStyle _choiceStyle(bool selected, double size) => GoogleFonts.inter(
      color: selected ? Colors.white : AppTheme.textDark,
      fontSize: size,
      fontWeight: FontWeight.w500,
      height: 20 / size,
    );
