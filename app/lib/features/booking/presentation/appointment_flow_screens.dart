import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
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
    required this.doctor,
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
      bottomBar: CareLinkPrimaryButton(
        label: _booking ? 'Booking...' : 'Book this appointment',
        onPressed: _booking ? null : _book,
      ),
      children: [
        CareLinkCard(
          padding: const EdgeInsets.all(14),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              _InitialsAvatar(name: widget.doctor.name),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(widget.doctor.name, style: _title17),
                    Text(widget.doctor.speciality, style: _body15),
                    Text(
                      '${widget.doctor.clinic.name} • ${widget.doctor.clinic.fullAddress}',
                      style: _body15,
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),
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
                Text('Available dates', style: _section17),
                const SizedBox(height: 10),
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: dates.map((date) {
                      final selected = _sameDay(date, selectedDate);
                      final ink = selected ? Colors.white : AppTheme.textDark;
                      final soft = selected ? Colors.white : AppTheme.textLight;
                      return Padding(
                        padding: const EdgeInsets.only(right: 8),
                        child: Semantics(
                          selected: selected,
                          button: true,
                          child: Material(
                            color: selected
                                ? AppTheme.deepTeal
                                : AppTheme.surfaceColor,
                            shape: RoundedRectangleBorder(
                              side: BorderSide(
                                color: selected
                                    ? AppTheme.deepTeal
                                    : AppTheme.borderColor,
                              ),
                              borderRadius: BorderRadius.circular(12),
                            ),
                            child: InkWell(
                              onTap: () => setState(() {
                                _selectedDate = date;
                                _selectedSlot = null;
                              }),
                              borderRadius: BorderRadius.circular(12),
                              child: SizedBox(
                                width: 64,
                                height: 76,
                                child: Column(
                                  mainAxisAlignment: MainAxisAlignment.center,
                                  children: [
                                    Text(_weekday(date),
                                        style: AppType.text(
                                            color: soft, fontSize: 13)),
                                    Text('${date.day}',
                                        style: AppType.mono(
                                            color: ink,
                                            fontSize: 22,
                                            height: 28 / 22)),
                                    Text(_month(date),
                                        style: AppType.text(
                                            color: soft, fontSize: 13)),
                                  ],
                                ),
                              ),
                            ),
                          ),
                        ),
                      );
                    }).toList(),
                  ),
                ),
                const SizedBox(height: 20),
                Text('Available times', style: _section17),
                const SizedBox(height: 10),
                GridView.count(
                  crossAxisCount: 3,
                  shrinkWrap: true,
                  physics: const NeverScrollableScrollPhysics(),
                  mainAxisSpacing: 8,
                  crossAxisSpacing: 8,
                  childAspectRatio: 110 / 48,
                  children: daySlots.map((slot) {
                    final selected = _selectedSlot?.id == slot.id;
                    return Semantics(
                      selected: selected,
                      button: true,
                      child: Material(
                        color: selected
                            ? AppTheme.deepTeal
                            : AppTheme.surfaceColor,
                        shape: RoundedRectangleBorder(
                          side: BorderSide(
                            color: selected
                                ? AppTheme.deepTeal
                                : AppTheme.borderColor,
                          ),
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: InkWell(
                          onTap: () => setState(() => _selectedSlot = slot),
                          borderRadius: BorderRadius.circular(12),
                          child: Center(
                            child: FittedBox(
                              fit: BoxFit.scaleDown,
                              child: Text(
                                _timeLabel(slot.startTime),
                                style: AppType.mono(
                                  color: selected
                                      ? Colors.white
                                      : AppTheme.textDark,
                                  fontSize: 15,
                                ),
                              ),
                            ),
                          ),
                        ),
                      ),
                    );
                  }).toList(),
                ),
                if (_selectedSlot != null) ...[
                  const SizedBox(height: 10),
                  Text(
                    '${_selectedSlot!.appointmentType} • ${_selectedSlot!.remainingCapacity} place${_selectedSlot!.remainingCapacity == 1 ? '' : 's'} left',
                    style: _body15,
                  ),
                ],
                const SizedBox(height: 20),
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
    required this.appointment,
  });

  final AppointmentDraft appointment;

  @override
  Widget build(BuildContext context) {
    return _BookingPage(
      title: 'Appointment booked',
      children: [
        Align(
          alignment: Alignment.centerLeft,
          child: Container(
            width: 64,
            height: 64,
            decoration: const BoxDecoration(
              color: AppTheme.tealWash,
              shape: BoxShape.circle,
            ),
            alignment: Alignment.center,
            child: const Icon(Icons.check_rounded,
                color: AppTheme.deepTeal, size: 34),
          ),
        ),
        const SizedBox(height: 18),
        Text('Appointment confirmed',
            style: AppType.text(
                color: AppTheme.textDark,
                fontSize: 24,
                fontWeight: FontWeight.w700,
                height: 30 / 24)),
        const SizedBox(height: 6),
        Text(
            'Your slot is booked. Show your attendance QR at the clinic on the day.',
            style: _body15),
        const SizedBox(height: 20),
        CareLinkTicket(
          bandTitle: appointment.clinicName,
          bodyPadding: const EdgeInsets.fromLTRB(16, 18, 16, 12),
          stub: Text('Ref ${appointment.reference}',
              style: AppType.mono(fontSize: 14, color: AppTheme.textLight)),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    _BigTime(appointment.timeLabel),
                    const SizedBox(height: 6),
                    Text(appointment.dateLabel, style: _title17),
                    const SizedBox(height: 10),
                    Text(
                      '${appointment.doctor.name} • ${appointment.doctor.specialty}',
                      style: _body15.copyWith(color: AppTheme.textDark),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 12),
              const CareLinkStamp(label: 'Confirmed'),
            ],
          ),
        ),
        const SizedBox(height: 16),
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Padding(
              padding: EdgeInsets.only(top: 1),
              child: Icon(Icons.badge_outlined,
                  size: 20, color: AppTheme.primaryTeal),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Text(
                'Arrive 10 minutes early and bring your MyKad or passport.',
                style: _body15.copyWith(color: AppTheme.textDark),
              ),
            ),
          ],
        ),
        const SizedBox(height: 24),
        CareLinkPrimaryButton(
          label: 'View appointment details',
          onPressed: () =>
              context.push('/appointments/details', extra: appointment),
        ),
        const SizedBox(height: 10),
        CareLinkSecondaryButton(
          label: 'Return to home',
          onPressed: () => context.go('/home'),
        ),
      ],
    );
  }
}

/// Estimated wait (P-FR15). Shown only while the visit is still ahead.
class _WaitCard extends StatelessWidget {
  const _WaitCard(this.appointment);

  final AppointmentDraft appointment;

  @override
  Widget build(BuildContext context) {
    final String title;
    String? note;
    if (appointment.status == 'IN_CONSULTATION') {
      title = "You're with the doctor now";
    } else if (appointment.waitLabel != null) {
      title = appointment.waitLabel!;
      note =
          'The doctor may see more urgent patients first, so this time can change.';
    } else {
      title = 'Your wait time will show after you check in';
    }
    return CareLinkCard(
      radius: 14,
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Icon(Icons.schedule_rounded, color: AppTheme.deepTeal),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: _title17),
                if (note != null) ...[
                  const SizedBox(height: 4),
                  Text(note, style: _body15),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

/// Shows a symptom-check reason as a short heading and one point per
/// sentence. The backend saves it as
/// "AI symptom assessment (URGENT, General Practice): <summary>".
class _VisitReason extends StatelessWidget {
  const _VisitReason(this.reason);

  final String reason;

  static final _fromTriage = RegExp(
      r'^AI symptom assessment \(([A-Z_]+), ([^)]*)\):\s*(.*)$',
      dotAll: true);

  @override
  Widget build(BuildContext context) {
    final text = _body15.copyWith(color: AppTheme.textDark);
    final match = _fromTriage.firstMatch(reason);
    if (match == null) return Text(reason, style: text);
    final urgency = match.group(1)!;
    final points = match
        .group(3)!
        .split(RegExp(r'(?<=[.!?])\s+'))
        .map((point) => point.trim())
        .where((point) => point.isNotEmpty);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          'Symptom check: ${urgency[0]}${urgency.substring(1).toLowerCase()} · ${match.group(2)}',
          style: _title17,
        ),
        for (final point in points) ...[
          const SizedBox(height: 6),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('•  ', style: text),
              Expanded(child: Text(point, style: text)),
            ],
          ),
        ],
      ],
    );
  }
}

/// The page stops refreshing once the patient has been called in or the
/// visit is over.
bool _waitIsOver(AppointmentDraft appointment) =>
    !appointment.upcoming ||
    !const {'PENDING_REVIEW', 'WAITING'}.contains(appointment.status);

class AppointmentDetailsScreen extends StatefulWidget {
  const AppointmentDetailsScreen({
    super.key,
    this.appointment,
    this.appointmentId,
    this.service,
  });

  final AppointmentDraft? appointment;

  /// Opens this appointment instead, for example from a tapped alert.
  final String? appointmentId;
  final BookingService? service;

  @override
  State<AppointmentDetailsScreen> createState() =>
      _AppointmentDetailsScreenState();
}

class _AppointmentDetailsScreenState extends State<AppointmentDetailsScreen> {
  late final BookingService _bookingService;
  AppointmentDraft? _appointment;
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
    if (_appointment?.appointmentId != null) {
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
    final current = _appointment;
    if (_refreshing || current?.appointmentId == null) return;
    _refreshing = true;
    if (!silent && mounted) setState(() => _refreshError = null);
    try {
      final updated = await _bookingService.refreshAppointment(current!);
      if (mounted) {
        setState(() {
          _appointment = updated;
          _refreshError = null;
        });
        if (_waitIsOver(updated)) _refreshTimer?.cancel();
      }
    } catch (_) {
      if (!silent && mounted) {
        setState(() => _refreshError =
            'Could not refresh your appointment. Pull again in a moment.');
      }
    } finally {
      _refreshing = false;
    }
  }

  void _showQr(BuildContext context) {
    final appointment = _appointment;
    final payload = appointment?.attendanceQrPayload;
    if (appointment == null || payload == null) return;
    showDialog<void>(
      context: context,
      builder: (context) =>
          _CheckInQrDialog(appointment: appointment, payload: payload),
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
              size: 58, color: AppTheme.textMuted),
          const SizedBox(height: 16),
          Text('No appointments yet',
              textAlign: TextAlign.center, style: _heading20),
          const SizedBox(height: 8),
          Text(
              'Book an appointment first, then its details and attendance QR will appear here.',
              textAlign: TextAlign.center,
              style: _body15),
        ],
      );
    }
    final appointment = _appointment;
    if (appointment == null) {
      return _BookingPage(
        title: 'Appointment details',
        children: [
          const SizedBox(height: 40),
          Text(_refreshError ?? 'Could not load your appointment.',
              textAlign: TextAlign.center, style: _body15),
        ],
      );
    }
    final qrAvailable = appointment.attendanceQrPayload != null &&
        appointment.attendanceQrState == 'AVAILABLE';
    final checkedIn = appointment.attendanceQrState == 'CHECKED_IN';
    final label = appointment.statusLabel;
    final tone = appointmentStampTone(label);
    return _BookingPage(
      title: 'Appointment details',
      trailing: IconButton(
        tooltip: 'Refresh appointment status',
        onPressed: _refreshing ? null : () => _refresh(),
        icon: const Icon(Icons.refresh_rounded, color: AppTheme.deepTeal),
      ),
      children: [
        if (_refreshError != null) ...[
          Text(_refreshError!, style: _body15.copyWith(color: AppTheme.redInk)),
          const SizedBox(height: 10),
        ],
        if (appointment.decisionMessage != null &&
            appointment.decisionMessage!.isNotEmpty) ...[
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: AppTheme.redWash,
              border: Border.all(color: const Color(0xFFEBC5C7)),
              borderRadius: BorderRadius.circular(12),
            ),
            child: Text('Clinic message: ${appointment.decisionMessage!}',
                style: _body15.copyWith(color: AppTheme.textDark)),
          ),
          const SizedBox(height: 12),
        ],
        CareLinkTicket(
          bandTitle: appointment.clinicName,
          bandColor:
              tone == StampTone.red ? AppTheme.mutedBand : AppTheme.deepTeal,
          bodyPadding: const EdgeInsets.fromLTRB(16, 18, 16, 12),
          stub: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Container(
                    width: 72,
                    height: 72,
                    padding: const EdgeInsets.all(4),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      border: Border.all(color: AppTheme.borderColor),
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: qrAvailable
                        ? QrImageView(
                            data: appointment.attendanceQrPayload!,
                            padding: EdgeInsets.zero,
                          )
                        : Icon(
                            checkedIn
                                ? Icons.check_circle_outline
                                : Icons.qr_code_2_rounded,
                            size: 36,
                            color: checkedIn
                                ? AppTheme.deepTeal
                                : AppTheme.textMuted,
                          ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                            checkedIn
                                ? 'Attendance confirmed'
                                : qrAvailable
                                    ? 'Attendance QR ready'
                                    : 'Attendance QR',
                            style: _title17),
                        const SizedBox(height: 2),
                        Text(appointment.attendanceQrMessage,
                            style: _body15.copyWith(fontSize: 14)),
                        const SizedBox(height: 2),
                        Text(appointment.reference,
                            style: AppType.mono(
                                fontSize: 14, color: AppTheme.textLight)),
                      ],
                    ),
                  ),
                ],
              ),
              if (qrAvailable) ...[
                const SizedBox(height: 14),
                CareLinkPrimaryButton(
                    label: 'Show attendance QR',
                    onPressed: () => _showQr(context)),
              ],
            ],
          ),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    _BigTime(appointment.timeLabel,
                        struck: tone == StampTone.red),
                    const SizedBox(height: 6),
                    Text(appointment.dateLabel, style: _title17),
                    const SizedBox(height: 10),
                    Text(appointment.doctor.name, style: _title17),
                    Text('${appointment.doctor.specialty} • In person',
                        style: _body15),
                  ],
                ),
              ),
              const SizedBox(width: 12),
              Flexible(
                  child: AppointmentStatusBadge(
                      appointment: appointment, large: true)),
            ],
          ),
        ),
        if (appointment.upcoming &&
            const {'WAITING', 'IN_CONSULTATION'}
                .contains(appointment.status)) ...[
          const SizedBox(height: 12),
          _WaitCard(appointment),
        ],
        const SizedBox(height: 20),
        Text(appointment.clinicName, style: _section17),
        const SizedBox(height: 8),
        CareLinkCard(
          radius: 14,
          child: Text(appointment.clinicAddress,
              style: _body15.copyWith(color: AppTheme.textDark)),
        ),
        const SizedBox(height: 20),
        Text('Reason for visit', style: _section17),
        const SizedBox(height: 8),
        CareLinkCard(
          radius: 14,
          child: _VisitReason(appointment.reason),
        ),
        const SizedBox(height: 24),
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
            const SizedBox(height: 10),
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

/// The check-in pass: a teal band, the QR, the manual code, a tear line, then
/// the readable details and the check-in window from the server.
class _CheckInQrDialog extends StatelessWidget {
  const _CheckInQrDialog({required this.appointment, required this.payload});

  final AppointmentDraft appointment;
  final String payload;

  /// The window comes from the server, so the label always matches what
  /// reception accepts.
  String _checkInWindowLabel() {
    final from = appointment.attendanceValidFrom;
    final until = appointment.attendanceValidUntil;
    if (from == null || until == null) {
      return 'Check in from 30 minutes before your appointment until it ends.';
    }
    return 'Check-in open ${clinicTimeLabel(from)} – ${clinicTimeLabel(until)}';
  }

  @override
  Widget build(BuildContext context) {
    return Dialog(
      insetPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 24),
      clipBehavior: Clip.antiAlias,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(22)),
      backgroundColor: AppTheme.surfaceColor,
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Container(
              color: AppTheme.deepTeal,
              padding: const EdgeInsets.fromLTRB(18, 8, 6, 8),
              child: Row(
                children: [
                  Expanded(
                    child: Text('Clinic check-in QR',
                        style: AppType.text(
                            color: Colors.white,
                            fontSize: 18,
                            fontWeight: FontWeight.w700)),
                  ),
                  IconButton(
                    tooltip: 'Close',
                    onPressed: () => Navigator.of(context).pop(),
                    icon: const Icon(Icons.close_rounded, color: Colors.white),
                  ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(18, 18, 18, 12),
              child: Column(
                children: [
                  Container(
                    width: 220,
                    height: 220,
                    padding: const EdgeInsets.all(10),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      border: Border.all(color: AppTheme.borderColor),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: QrImageView(
                      data: payload,
                      padding: EdgeInsets.zero,
                      backgroundColor: Colors.white,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text("Can't scan? Give reception this code:",
                      textAlign: TextAlign.center, style: _body15),
                  const SizedBox(height: 4),
                  SelectableText(appointment.reference,
                      style: AppType.mono(
                          fontSize: 24,
                          fontWeight: FontWeight.w500,
                          color: AppTheme.textDark)),
                ],
              ),
            ),
            const CareLinkPerforation(),
            Padding(
              padding: const EdgeInsets.fromLTRB(18, 10, 18, 18),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  _QrDetails(appointment: appointment),
                  const SizedBox(height: 8),
                  Container(
                    padding: const EdgeInsets.symmetric(
                        horizontal: 14, vertical: 12),
                    decoration: BoxDecoration(
                      color: AppTheme.tealWash,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Text(_checkInWindowLabel(),
                        textAlign: TextAlign.center,
                        style: AppType.text(
                            fontSize: 15,
                            fontWeight: FontWeight.w700,
                            color: AppTheme.textDark)),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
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
  bool _showPast = false;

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

  Widget _toggle(String label, bool selected, VoidCallback onTap) =>
      CareLinkPill(label: label, selected: selected, onTap: onTap);

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      bottomNavigationBar:
          CareLinkBottomNavigation(activeIndex: 2, onSelected: _navigate),
      body: SafeArea(
        bottom: false,
        child: FutureBuilder<List<AppointmentDraft>>(
          future: _appointments,
          builder: (context, snapshot) {
            final appointments = snapshot.data ?? const <AppointmentDraft>[];
            final upcoming =
                appointments.where((item) => item.upcoming).toList();
            final past = appointments.where((item) => !item.upcoming).toList();
            final shown = _showPast ? past : upcoming;
            return Align(
              alignment: Alignment.topCenter,
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 390),
                child: RefreshIndicator(
                  onRefresh: () async {
                    _reload();
                    await _appointments
                        .catchError((Object _) => <AppointmentDraft>[]);
                  },
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(20, 24, 20, 24),
                    children: [
                      Text('My Appointments',
                          style: _heading20.copyWith(fontSize: 24)),
                      const SizedBox(height: 14),
                      Row(
                        children: [
                          _toggle('Upcoming', !_showPast,
                              () => setState(() => _showPast = false)),
                          const SizedBox(width: 8),
                          _toggle('Past', _showPast,
                              () => setState(() => _showPast = true)),
                        ],
                      ),
                      if (snapshot.connectionState != ConnectionState.done)
                        const Padding(
                          padding: EdgeInsets.only(top: 40),
                          child: Center(child: CircularProgressIndicator()),
                        )
                      else if (snapshot.hasError) ...[
                        const SizedBox(height: 16),
                        Text('Could not load your appointments',
                            style: _body15),
                        Align(
                          alignment: Alignment.centerLeft,
                          child: TextButton(
                              onPressed: _reload,
                              child: const Text('Try again')),
                        ),
                      ] else if (appointments.isEmpty) ...[
                        const SizedBox(height: 16),
                        Text('You have no appointments yet', style: _body15),
                      ] else if (shown.isEmpty) ...[
                        const SizedBox(height: 16),
                        Text(
                            _showPast
                                ? 'You have no past appointments'
                                : 'You have no upcoming appointments',
                            style: _body15),
                      ] else
                        for (final appointment in shown) ...[
                          const SizedBox(height: 12),
                          Semantics(
                            button: true,
                            child: AppointmentTicket(
                              appointment: appointment,
                              bandTitle: appointment.clinicName,
                              bandTrailing: Text(appointment.dateLabel,
                                  style: AppType.mono(
                                      color: Colors.white, fontSize: 15)),
                              muted: _showPast,
                              showDate: false,
                              onTap: () => _open(appointment),
                            ),
                          ),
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
    return CareLinkStamp(
      label: label,
      tone: appointmentStampTone(label),
      large: large,
    );
  }
}

/// Teal for confirmed visits, amber for unconfirmed, red for missed or rejected.
StampTone appointmentStampTone(String statusLabel) => switch (statusLabel) {
      'Not confirmed' => StampTone.amber,
      'Confirmed' || 'Checked in' || 'In consultation' => StampTone.teal,
      'Missed' || 'No-show' || 'Rejected' => StampTone.red,
      _ => StampTone.muted,
    };

/// The appointment slip used on Home and in My Appointments: large mono time,
/// the day, the doctor, and the stamped status. Missed visits strike the time
/// through and grey the band.
class AppointmentTicket extends StatelessWidget {
  const AppointmentTicket({
    super.key,
    required this.appointment,
    required this.bandTitle,
    this.bandTrailing,
    this.showDate = true,
    this.muted = false,
    this.onTap,
  });

  final AppointmentDraft appointment;
  final String bandTitle;
  final Widget? bandTrailing;

  /// Past visits sit on a grey band.
  final bool muted;

  /// My Appointments carries the date in the band instead.
  final bool showDate;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final label = appointment.statusLabel;
    final tone = appointmentStampTone(label);
    final missed = tone == StampTone.red;
    return CareLinkTicket(
      bandTitle: bandTitle,
      bandTrailing: bandTrailing,
      bandColor: missed || muted ? AppTheme.mutedBand : AppTheme.deepTeal,
      onTap: onTap,
      bodyPadding: const EdgeInsets.fromLTRB(16, 18, 16, 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.center,
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    FittedBox(
                      fit: BoxFit.scaleDown,
                      alignment: Alignment.centerLeft,
                      child: Text(
                        appointment.timeLabel,
                        maxLines: 1,
                        style: AppType.mono(
                          color:
                              missed ? AppTheme.textLight : AppTheme.textDark,
                          fontSize: 34,
                          height: 36 / 34,
                          letterSpacing: -0.5,
                          decoration:
                              missed ? TextDecoration.lineThrough : null,
                          decorationColor: AppTheme.textLight,
                        ),
                      ),
                    ),
                    if (showDate) ...[
                      const SizedBox(height: 6),
                      Text(
                        appointment.dateLabel,
                        style: AppType.text(
                          color: AppTheme.textDark,
                          fontSize: 17,
                          fontWeight: FontWeight.w700,
                          height: 22 / 17,
                        ),
                      ),
                    ],
                    SizedBox(height: showDate ? 14 : 10),
                    Text(
                      appointment.doctor.name,
                      style: AppType.text(
                        color: AppTheme.textDark,
                        fontSize: 17,
                        fontWeight: FontWeight.w700,
                        height: 22 / 17,
                      ),
                    ),
                    Text(
                      appointment.doctor.specialty,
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
              Flexible(
                child: CareLinkStamp(label: label, tone: tone, large: showDate),
              ),
            ],
          ),
          if (appointment.waitLabel != null) ...[
            const SizedBox(height: 12),
            Row(
              children: [
                const Icon(Icons.schedule_rounded,
                    size: 18, color: AppTheme.deepTeal),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    appointment.waitLabel!,
                    style: AppType.text(
                      color: AppTheme.deepTeal,
                      fontSize: 15,
                      fontWeight: FontWeight.w700,
                      height: 20 / 15,
                    ),
                  ),
                ),
              ],
            ),
          ],
        ],
      ),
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
    final label = AppType.text(fontSize: 15, color: AppTheme.textLight);
    final value = AppType.text(
        fontSize: 15, fontWeight: FontWeight.w700, color: AppTheme.textDark);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final (name, text) in rows)
          Padding(
            padding: const EdgeInsets.only(bottom: 6),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                SizedBox(width: 104, child: Text(name, style: label)),
                Expanded(child: Text(text, style: value)),
              ],
            ),
          ),
      ],
    );
  }
}

/// Read-only visit reason taken from the patient's symptom assessment.
class _TriageReason extends StatelessWidget {
  const _TriageReason({required this.triage});

  final Future<TriageSessionDetail> triage;

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<TriageSessionDetail>(
      future: triage,
      builder: (context, snapshot) {
        final detail = snapshot.data;
        final heading = detail == null
            ? null
            : '${detail.urgencyLevel ?? ''} • ${detail.specialist ?? ''}';
        final text = snapshot.hasError
            ? 'Your symptom assessment will be attached to this appointment.'
            : detail == null
                ? 'Loading your symptom assessment...'
                : detail.symptomSummary ?? '';
        return Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('Reason for visit', style: _section17),
            const SizedBox(height: 8),
            CareLinkCard(
              radius: 14,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  if (heading != null)
                    Text(heading,
                        style: AppType.text(
                            color: AppTheme.textDark,
                            fontSize: 15,
                            fontWeight: FontWeight.w700)),
                  Text(text, style: _body15.copyWith(color: AppTheme.textDark)),
                ],
              ),
            ),
            const SizedBox(height: 8),
            Text(
              'From your symptom assessment. The clinic receives this result before your visit.',
              style: AppType.text(
                  color: AppTheme.textLight, fontSize: 13, height: 18 / 13),
            ),
          ],
        );
      },
    );
  }
}

class _SlotMessage extends StatelessWidget {
  const _SlotMessage({required this.message, this.onRetry});

  final String message;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    return CareLinkCard(
      padding: const EdgeInsets.all(18),
      child: Column(
        children: [
          Text(message, textAlign: TextAlign.center, style: _body15),
          if (onRetry != null) ...[
            const SizedBox(height: 8),
            TextButton(onPressed: onRetry, child: const Text('Try again')),
          ],
        ],
      ),
    );
  }
}

/// A doctor's initials on a teal wash, skipping the "Dr." title.
class _InitialsAvatar extends StatelessWidget {
  const _InitialsAvatar({required this.name});

  final String name;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: 48,
      height: 48,
      decoration: const BoxDecoration(
        color: AppTheme.tealWash,
        shape: BoxShape.circle,
      ),
      alignment: Alignment.center,
      child: Text(careLinkInitials(name),
          style: AppType.text(
              color: AppTheme.deepTeal,
              fontSize: 16,
              fontWeight: FontWeight.w700)),
    );
  }
}

/// The large mono appointment time on a ticket.
class _BigTime extends StatelessWidget {
  const _BigTime(this.time, {this.struck = false});

  final String time;
  final bool struck;

  @override
  Widget build(BuildContext context) {
    return FittedBox(
      fit: BoxFit.scaleDown,
      alignment: Alignment.centerLeft,
      child: Text(
        time,
        maxLines: 1,
        style: AppType.mono(
          color: struck ? AppTheme.textLight : AppTheme.textDark,
          fontSize: 34,
          height: 36 / 34,
          letterSpacing: -0.5,
          decoration: struck ? TextDecoration.lineThrough : null,
          decorationColor: AppTheme.textLight,
        ),
      ),
    );
  }
}

class _BookingPage extends StatelessWidget {
  const _BookingPage({
    required this.title,
    required this.children,
    this.trailing,
    this.bottomBar,
  });

  final String title;
  final List<Widget> children;
  final Widget? trailing;

  /// A primary action pinned above the system navigation.
  final Widget? bottomBar;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      bottomNavigationBar:
          bottomBar == null ? null : CareLinkActionBar(child: bottomBar!),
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
                  CareLinkAppBar(
                    title: title,
                    trailing: trailing,
                    onBack: () =>
                        context.canPop() ? context.pop() : context.go('/home'),
                  ),
                  const SizedBox(height: 12),
                  ...children,
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

TextStyle get _heading20 => AppType.text(
      color: AppTheme.textDark,
      fontSize: 20,
      fontWeight: FontWeight.w700,
      height: 26 / 20,
    );

TextStyle get _section17 => AppType.text(
      color: AppTheme.textDark,
      fontSize: 17,
      fontWeight: FontWeight.w700,
      height: 22 / 17,
    );

TextStyle get _title17 => _section17;

TextStyle get _body15 => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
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
