import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';
import 'package:qr_flutter/qr_flutter.dart';

class AppointmentTimeScreen extends StatefulWidget {
  const AppointmentTimeScreen({
    super.key,
    this.doctor = DoctorListing.sample,
    this.service,
    this.triageSessionId,
    this.chatbotService,
  });

  final DoctorListing doctor;
  final BookingService? service;

  /// When set, the visit reason comes from this completed symptom assessment
  /// and cannot be edited.
  final int? triageSessionId;
  final ChatbotService? chatbotService;

  @override
  State<AppointmentTimeScreen> createState() => _AppointmentTimeScreenState();
}

class _AppointmentTimeScreenState extends State<AppointmentTimeScreen> {
  final _reasonController = TextEditingController();
  late final BookingService _service;
  late Future<List<AppointmentSlotOption>> _slots;
  Future<TriageSessionDetail>? _triage;
  DateTime? _selectedDate;
  AppointmentSlotOption? _selectedSlot;
  bool _booking = false;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? BookingService();
    final triageSessionId = widget.triageSessionId;
    if (triageSessionId != null) {
      _triage = (widget.chatbotService ?? ChatbotService())
          .fetchSessionDetail(triageSessionId);
    }
    _loadSlots();
  }

  void _loadSlots() {
    _slots = _service.doctorSlots(widget.doctor.id);
  }

  @override
  void dispose() {
    _reasonController.dispose();
    super.dispose();
  }

  Future<void> _book() async {
    final reason = _reasonController.text.trim();
    if (_selectedSlot == null) {
      _message('Choose an available appointment time.');
      return;
    }
    if (widget.triageSessionId == null && reason.isEmpty) {
      _message('Enter a reason for your visit.');
      return;
    }
    setState(() => _booking = true);
    try {
      final appointment = await _service.book(
        clinic: widget.doctor.clinic,
        slot: _selectedSlot!,
        reason: reason,
        triageSessionId: widget.triageSessionId,
      );
      if (!mounted) return;
      context.go('/book/confirmed', extra: appointment);
    } catch (error) {
      if (!mounted) return;
      _message(apiError(error));
      setState(() {
        _booking = false;
        _selectedSlot = null;
        _loadSlots();
      });
    }
  }

  void _message(String message) {
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text(message)));
  }

  @override
  Widget build(BuildContext context) {
    return _BookingPage(
      title: 'Select appointment time',
      children: [
        CareLinkInfoCard(
          icon: Icons.person_outline_rounded,
          title: widget.doctor.name,
          subtitle: widget.doctor.speciality,
          meta:
              '${widget.doctor.clinic.name} • ${widget.doctor.clinic.fullAddress}',
        ),
        const SizedBox(height: 16),
        FutureBuilder<List<AppointmentSlotOption>>(
          future: _slots,
          builder: (context, snapshot) {
            if (snapshot.connectionState == ConnectionState.waiting) {
              return const Padding(
                padding: EdgeInsets.symmetric(vertical: 48),
                child: Center(child: CircularProgressIndicator()),
              );
            }
            if (snapshot.hasError) {
              return _SlotMessage(
                message: apiError(snapshot.error!),
                onRetry: () => setState(_loadSlots),
              );
            }
            final slots = snapshot.data ?? const [];
            if (slots.isEmpty) {
              return const _SlotMessage(
                message:
                    'This doctor has no available times right now. Clinic staff may publish more later.',
              );
            }
            final dates = <DateTime>[];
            for (final slot in slots) {
              if (!dates.any((date) => _sameDay(date, slot.date))) {
                dates.add(slot.date);
              }
            }
            final selectedDate = _selectedDate != null &&
                    dates.any((date) => _sameDay(date, _selectedDate!))
                ? _selectedDate!
                : dates.first;
            final daySlots = slots
                .where((slot) => _sameDay(slot.date, selectedDate))
                .toList();
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                const CareLinkSectionTitle('Available dates'),
                const SizedBox(height: 8),
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: dates.map((date) {
                      final selected = _sameDay(date, selectedDate);
                      return Padding(
                        padding: const EdgeInsets.only(right: 8),
                        child: InkWell(
                          onTap: () => setState(() {
                            _selectedDate = date;
                            _selectedSlot = null;
                          }),
                          borderRadius: BorderRadius.circular(14),
                          child: Container(
                            width: 68,
                            height: 72,
                            decoration: BoxDecoration(
                              color: selected
                                  ? AppTheme.primaryTeal
                                  : Colors.white,
                              border: selected
                                  ? null
                                  : Border.all(color: AppTheme.borderColor),
                              borderRadius: BorderRadius.circular(14),
                            ),
                            child: Column(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: [
                                Text(_weekday(date),
                                    style: _choiceStyle(selected, 12)),
                                const SizedBox(height: 3),
                                Text('${date.day} ${_month(date)}',
                                    style: _choiceStyle(selected, 13)),
                              ],
                            ),
                          ),
                        ),
                      );
                    }).toList(),
                  ),
                ),
                const SizedBox(height: 16),
                const CareLinkSectionTitle('Available times'),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 9,
                  children: daySlots.map((slot) {
                    final selected = _selectedSlot?.id == slot.id;
                    return ChoiceChip(
                      selected: selected,
                      onSelected: (_) => setState(() => _selectedSlot = slot),
                      selectedColor: AppTheme.primaryTeal,
                      backgroundColor: Colors.white,
                      side: BorderSide(
                        color: selected
                            ? AppTheme.primaryTeal
                            : AppTheme.borderColor,
                      ),
                      label: Text(_timeLabel(slot.startTime),
                          style: _choiceStyle(selected, 13)),
                    );
                  }).toList(),
                ),
                if (_selectedSlot != null) ...[
                  const SizedBox(height: 12),
                  Text(
                    '${_selectedSlot!.appointmentType} • ${_selectedSlot!.remainingCapacity} place${_selectedSlot!.remainingCapacity == 1 ? '' : 's'} left',
                    style: _body14,
                  ),
                ],
                const SizedBox(height: 16),
                if (_triage != null)
                  _TriageReason(triage: _triage!)
                else
                  CareLinkTextField(
                    controller: _reasonController,
                    label: 'Reason for visit',
                    hintText: 'Describe your main symptom',
                    supportingText: 'Visible to the clinic before your visit.',
                    maxLength: 500,
                    textInputAction: TextInputAction.done,
                  ),
                CareLinkPrimaryButton(
                  label: _booking ? 'Booking...' : 'Book this appointment',
                  onPressed: _booking ? null : _book,
                ),
              ],
            );
          },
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
            child: const Icon(Icons.check_rounded,
                color: Color(0xFF16A34A), size: 40),
          ),
        ),
        Text('Appointment confirmed',
            textAlign: TextAlign.center,
            style: GoogleFonts.outfit(
                color: AppTheme.textDark,
                fontSize: 24,
                fontWeight: FontWeight.w600)),
        Text('Your slot is booked. Show your attendance QR at the clinic on the day.',
            textAlign: TextAlign.center, style: _body14),
        const Align(
            child: CareLinkStatusBadge(
                label: 'Confirmed',
                backgroundColor: Color(0xFFECFDF5),
                foregroundColor: Color(0xFF166534))),
        CareLinkInfoCard(
          icon: Icons.local_hospital_outlined,
          title: appointment.clinicName,
          subtitle:
              '${appointment.doctor.name} • ${appointment.doctor.specialty}',
          meta:
              '${appointment.dateLabel} • ${appointment.timeLabel} • Ref ${appointment.reference}',
        ),
        Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Text(
            'Arrive 10 minutes early and bring your MyKad or passport.',
            style: _body14,
          ),
        ),
        CareLinkPrimaryButton(
          label: 'View appointment details',
          onPressed: () =>
              context.push('/appointments/details', extra: appointment),
        ),
        CareLinkSecondaryButton(
          label: 'Return to home',
          onPressed: () => context.go('/home'),
        ),
      ],
    );
  }
}

class AppointmentDetailsScreen extends StatefulWidget {
  const AppointmentDetailsScreen({
    super.key,
    this.appointment = AppointmentDraft.sample,
    this.appointmentId,
    this.service,
  });

  final AppointmentDraft appointment;

  /// Opens this appointment instead, for example from a tapped alert.
  final String? appointmentId;
  final BookingService? service;

  @override
  State<AppointmentDetailsScreen> createState() =>
      _AppointmentDetailsScreenState();
}

class _AppointmentDetailsScreenState extends State<AppointmentDetailsScreen> {
  late final BookingService _bookingService;
  late AppointmentDraft _appointment;
  Timer? _refreshTimer;
  bool _refreshing = false;
  bool _loadingLatest = false;
  bool _noAppointment = false;
  String? _refreshError;

  @override
  void initState() {
    super.initState();
    _bookingService = widget.service ?? BookingService();
    _appointment = widget.appointment;
    if (_appointment.appointmentId != null) {
      _refresh();
      _refreshTimer = Timer.periodic(
        const Duration(seconds: 5),
        (_) => _refresh(silent: true),
      );
    } else {
      _loadLatest();
    }
  }

  Future<void> _loadLatest() async {
    setState(() => _loadingLatest = true);
    try {
      final id = widget.appointmentId;
      final latest = id == null
          ? await _bookingService.latestAppointment()
          : await _bookingService.appointmentById(id);
      if (!mounted) return;
      if (latest == null) {
        setState(() => _noAppointment = true);
        return;
      }
      setState(() => _appointment = latest);
      _refreshTimer = Timer.periodic(
          const Duration(seconds: 5), (_) => _refresh(silent: true));
    } catch (_) {
      if (mounted) {
        setState(
            () => _refreshError = 'Could not load your latest appointment.');
      }
    } finally {
      if (mounted) {
        setState(() => _loadingLatest = false);
      }
    }
  }

  @override
  void dispose() {
    _refreshTimer?.cancel();
    super.dispose();
  }

  Future<void> _refresh({bool silent = false}) async {
    if (_refreshing || _appointment.appointmentId == null) return;
    _refreshing = true;
    if (!silent && mounted) setState(() => _refreshError = null);
    try {
      final updated = await _bookingService.refreshAppointment(_appointment);
      if (mounted) {
        setState(() {
          _appointment = updated;
          _refreshError = null;
        });
      }
    } catch (_) {
      if (!silent && mounted) {
        setState(() => _refreshError =
            'Could not refresh the clinic decision. Pull again in a moment.');
      }
    } finally {
      _refreshing = false;
    }
  }

  /// The window comes from the server, so the label always matches what reception accepts.
  String _checkInWindowLabel() {
    final from = _appointment.attendanceValidFrom;
    final until = _appointment.attendanceValidUntil;
    if (from == null || until == null) {
      return 'Check in from 30 minutes before your appointment until it ends.';
    }
    return 'Check-in open ${clinicTimeLabel(from)} – ${clinicTimeLabel(until)}';
  }

  void _showQr(BuildContext context) {
    final payload = _appointment.attendanceQrPayload;
    if (payload == null) return;
    showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        // The details under the QR make it tall, so it scrolls on small phones.
        scrollable: true,
        title: const Text('Clinic check-in QR'),
        content: SizedBox(
          width: 260,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              SizedBox.square(
                dimension: 220,
                child: QrImageView(
                  data: payload,
                  backgroundColor: Colors.white,
                ),
              ),
              const SizedBox(height: 12),
              Text("Can't scan? Give reception this code:",
                  textAlign: TextAlign.center, style: _body14),
              const SizedBox(height: 4),
              SelectableText(_appointment.reference,
                  style: GoogleFonts.inter(
                      fontSize: 18, fontWeight: FontWeight.w700)),
              const SizedBox(height: 12),
              _QrDetails(appointment: _appointment),
              const SizedBox(height: 8),
              Text(_checkInWindowLabel(),
                  textAlign: TextAlign.center, style: _body14),
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (_loadingLatest) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    if (_noAppointment) {
      return _BookingPage(
        title: 'Appointment details',
        children: [
          const SizedBox(height: 40),
          const Icon(Icons.event_busy_outlined,
              size: 58, color: Color(0xFF8291A5)),
          const SizedBox(height: 16),
          Text('No appointments yet',
              textAlign: TextAlign.center, style: _heading20),
          const SizedBox(height: 8),
          Text(
              'Book an appointment first, then the clinic decision and attendance QR will appear here.',
              textAlign: TextAlign.center,
              style: _body14),
        ],
      );
    }
    final appointment = _appointment;
    final qrAvailable = appointment.attendanceQrPayload != null &&
        appointment.attendanceQrState == 'AVAILABLE';
    final attendanceColor = appointment.attendanceQrState == 'CHECKED_IN'
        ? const Color(0xFFE7F8EE)
        : appointment.attendanceQrState == 'AVAILABLE'
            ? const Color(0xFFE8F8F6)
            : appointment.attendanceQrState == 'PENDING_APPROVAL'
                ? const Color(0xFFFFF6DF)
                : const Color(0xFFFDECEC);
    return _BookingPage(
      title: 'Appointment details',
      children: [
        Align(child: AppointmentStatusBadge(appointment: appointment, large: true)),
        if (_refreshError != null) ...[
          const SizedBox(height: 10),
          Text(_refreshError!,
              style: _body14.copyWith(color: Colors.red.shade700)),
        ],
        if (appointment.decisionMessage != null &&
            appointment.decisionMessage!.isNotEmpty) ...[
          const SizedBox(height: 10),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
                color: const Color(0xFFFDECEC),
                borderRadius: BorderRadius.circular(12)),
            child: Text('Clinic message: ${appointment.decisionMessage!}',
                style: _body14),
          ),
        ],
        const SizedBox(height: 13),
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
              color: attendanceColor, borderRadius: BorderRadius.circular(14)),
          child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Icon(appointment.attendanceQrState == 'CHECKED_IN'
                ? Icons.check_circle_outline
                : Icons.qr_code_2_rounded),
            const SizedBox(width: 12),
            Expanded(
                child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                  Text(
                      appointment.attendanceQrState == 'CHECKED_IN'
                          ? 'Attendance confirmed'
                          : qrAvailable
                              ? 'Attendance QR ready'
                              : 'Attendance QR',
                      style: _body14Medium),
                  const SizedBox(height: 5),
                  Text(appointment.attendanceQrMessage, style: _body14),
                ])),
            IconButton(
                tooltip: 'Refresh appointment status',
                onPressed: _refreshing ? null : () => _refresh(),
                icon: const Icon(Icons.refresh_rounded)),
          ]),
        ),
        const SizedBox(height: 13),
        CareLinkInfoCard(
          icon: Icons.medical_services_outlined,
          title: appointment.doctor.name,
          subtitle: '${appointment.doctor.specialty} • In person',
          meta:
              '${appointment.dateLabel} • ${appointment.timeLabel} • ${appointment.reference}',
        ),
        const SizedBox(height: 13),
        Container(
          padding: const EdgeInsets.all(16),
          decoration: _cardDecoration(),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(appointment.clinicName, style: _body14Medium),
              const SizedBox(height: 7),
              Text(appointment.clinicAddress, style: _body14),
            ],
          ),
        ),
        const SizedBox(height: 13),
        Container(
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
        if (qrAvailable) ...[
          CareLinkPrimaryButton(
              label: 'Show attendance QR', onPressed: () => _showQr(context)),
          const SizedBox(height: 13),
        ],
        if (appointment.status == 'REJECTED')
          CareLinkPrimaryButton(
            label: 'Back to home',
            onPressed: () => context.go('/home'),
          )
        else ...[
          if (appointment.upcoming && appointment.checkedInAt == null) ...[
            CareLinkSecondaryButton(
              label: 'Reschedule appointment',
              onPressed: () => context.push(
                '/appointments/reschedule',
                extra: appointment,
              ),
            ),
            const SizedBox(height: 13),
            CareLinkDestructiveButton(
              label: 'Cancel appointment',
              onPressed: () => context.push(
                '/appointments/cancel',
                extra: appointment,
              ),
            ),
          ],
        ],
      ],
    );
  }
}

class MyAppointmentsScreen extends StatefulWidget {
  const MyAppointmentsScreen({super.key, this.service});

  final BookingService? service;

  @override
  State<MyAppointmentsScreen> createState() => _MyAppointmentsScreenState();
}

class _MyAppointmentsScreenState extends State<MyAppointmentsScreen> {
  late final BookingService _service = widget.service ?? BookingService();
  late Future<List<AppointmentDraft>> _appointments = _service.appointments();

  void _reload() {
    setState(() {
      _appointments = _service.appointments();
    });
  }

  Future<void> _open(AppointmentDraft appointment) async {
    await context.push('/appointments/details', extra: appointment);
    if (mounted) _reload();
  }

  void _navigate(int index) {
    switch (index) {
      case 0:
        context.go('/home');
      case 1:
        context.go('/records');
      case 3:
        context.go('/profile');
    }
  }

  List<Widget> _section(String title, List<AppointmentDraft> appointments) => [
        const SizedBox(height: 16),
        CareLinkSectionTitle(title),
        for (final appointment in appointments) ...[
          const SizedBox(height: 10),
          CareLinkInfoCard(
            height: 88,
            title: appointment.clinicName,
            subtitle: '${appointment.doctor.name} • ${appointment.doctor.specialty}',
            meta: '${appointment.dateLabel} • ${appointment.timeLabel}',
            badge: AppointmentStatusBadge(appointment: appointment),
            onTap: () => _open(appointment),
          ),
        ],
      ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.fromLTRB(24, 0, 24, 18),
        child: CareLinkBottomNavigation(activeIndex: 2, onSelected: _navigate),
      ),
      body: SafeArea(
        bottom: false,
        child: FutureBuilder<List<AppointmentDraft>>(
          future: _appointments,
          builder: (context, snapshot) {
            final appointments = snapshot.data ?? const <AppointmentDraft>[];
            final upcoming = appointments.where((item) => item.upcoming).toList();
            final past = appointments.where((item) => !item.upcoming).toList();
            return Align(
              alignment: Alignment.topCenter,
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 390),
                child: RefreshIndicator(
                  onRefresh: () async {
                    _reload();
                    await _appointments.catchError((Object _) => <AppointmentDraft>[]);
                  },
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(24, 24, 24, 18),
                    children: [
                      Text('My Appointments', style: _heading20.copyWith(fontSize: 24)),
                      if (snapshot.connectionState != ConnectionState.done)
                        const Padding(
                          padding: EdgeInsets.only(top: 40),
                          child: Center(child: CircularProgressIndicator()),
                        )
                      else if (snapshot.hasError) ...[
                        const SizedBox(height: 16),
                        Text('Could not load your appointments', style: _body14),
                        Align(
                          alignment: Alignment.centerLeft,
                          child: TextButton(onPressed: _reload, child: const Text('Try again')),
                        ),
                      ] else if (appointments.isEmpty) ...[
                        const SizedBox(height: 16),
                        Text('You have no appointments yet', style: _body14),
                      ] else ...[
                        if (upcoming.isNotEmpty) ..._section('Upcoming', upcoming),
                        if (past.isNotEmpty) ..._section('Past', past),
                      ],
                    ],
                  ),
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}

class AppointmentStatusBadge extends StatelessWidget {
  const AppointmentStatusBadge(
      {super.key, required this.appointment, this.large = false});

  final AppointmentDraft appointment;

  /// The prominent version at the top of the details screen.
  final bool large;

  @override
  Widget build(BuildContext context) {
    final label = appointment.statusLabel;
    final (background, foreground) = switch (label) {
      'Pending clinic review' => (const Color(0xFFFFF7E6), const Color(0xFF7A5200)),
      'Confirmed' || 'Checked in' || 'In consultation' =>
        (const Color(0xFFECFDF5), const Color(0xFF166534)),
      'Missed' || 'No-show' || 'Rejected' => (const Color(0xFFFEE2E2), const Color(0xFF991B1B)),
      _ => (const Color(0xFFE9EEF3), const Color(0xFF334155)),
    };
    return CareLinkStatusBadge(
      label: label,
      backgroundColor: background,
      foregroundColor: foreground,
      height: large ? 60 : 28,
      fontSize: large ? 20 : 12,
    );
  }
}

/// Readable details printed under the attendance QR, so the patient and the
/// front desk can confirm what the code is for.
class _QrDetails extends StatelessWidget {
  const _QrDetails({required this.appointment});

  final AppointmentDraft appointment;

  @override
  Widget build(BuildContext context) {
    final rows = <(String, String)>[
      if (appointment.attendancePatientName != null)
        ('Patient', appointment.attendancePatientName!),
      ('Clinic', appointment.attendanceClinicName ?? appointment.clinicName),
      ('Appointment', '${appointment.dateLabel}, ${appointment.timeLabel}'),
    ];
    final label = GoogleFonts.inter(fontSize: 12, color: AppTheme.textMuted);
    final value = GoogleFonts.inter(
        fontSize: 13, fontWeight: FontWeight.w600, color: AppTheme.textDark);
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: const Color(0xFFF5F8FA),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          for (final (name, text) in rows)
            Padding(
              padding: const EdgeInsets.only(bottom: 6),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  SizedBox(width: 92, child: Text(name, style: label)),
                  Expanded(child: Text(text, style: value)),
                ],
              ),
            ),
          if (appointment.attendanceHash != null) ...[
            Text('Verification hash (HMAC-SHA256)', style: label),
            const SizedBox(height: 2),
            SelectableText(appointment.attendanceHash!,
                style: GoogleFonts.robotoMono(
                    fontSize: 11, color: AppTheme.textDark)),
          ],
        ],
      ),
    );
  }
}

/// Read-only visit reason taken from the patient's symptom assessment.
class _TriageReason extends StatelessWidget {
  const _TriageReason({required this.triage});

  final Future<TriageSessionDetail> triage;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      margin: const EdgeInsets.only(bottom: 16),
      padding: const EdgeInsets.all(14),
      decoration: _cardDecoration(),
      child: FutureBuilder<TriageSessionDetail>(
        future: triage,
        builder: (context, snapshot) {
          final detail = snapshot.data;
          final text = snapshot.hasError
              ? 'Your symptom assessment will be attached to this appointment.'
              : detail == null
                  ? 'Loading your symptom assessment...'
                  : '${detail.urgencyLevel ?? ''} • ${detail.specialist ?? ''}\n${detail.symptomSummary ?? ''}';
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Reason for visit', style: _body14Medium),
              const SizedBox(height: 4),
              Text(text, style: _body14),
              const SizedBox(height: 6),
              Text(
                'From your symptom assessment. The clinic receives this result before your visit.',
                style: GoogleFonts.inter(
                    color: AppTheme.textMuted, fontSize: 11, height: 15 / 11),
              ),
            ],
          );
        },
      ),
    );
  }
}

class _SlotMessage extends StatelessWidget {
  const _SlotMessage({required this.message, this.onRetry});

  final String message;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(18),
      decoration: _cardDecoration(),
      child: Column(
        children: [
          Text(message, textAlign: TextAlign.center, style: _body14),
          if (onRetry != null) ...[
            const SizedBox(height: 8),
            TextButton(onPressed: onRetry, child: const Text('Try again')),
          ],
        ],
      ),
    );
  }
}

class _BookingPage extends StatelessWidget {
  const _BookingPage(
      {required this.title, required this.children, this.gap = 0});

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
                    onBack: () =>
                        context.canPop() ? context.pop() : context.go('/home'),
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
      fontWeight: FontWeight.w600,
    );

const _months = [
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
];
const _weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];

bool _sameDay(DateTime left, DateTime right) =>
    left.year == right.year &&
    left.month == right.month &&
    left.day == right.day;
String _weekday(DateTime date) => _weekdays[date.weekday - 1];
String _month(DateTime date) => _months[date.month - 1];

String _timeLabel(String value) {
  final parts = value.split(':');
  final hour = int.parse(parts[0]);
  final displayHour = hour % 12 == 0 ? 12 : hour % 12;
  return '$displayHour:${parts[1]} ${hour < 12 ? 'AM' : 'PM'}';
}
