import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';

class BookingScreen extends StatefulWidget {
  const BookingScreen({super.key, this.service, this.triageSessionId});

  final BookingService? service;

  /// Completed symptom assessment the patient is booking from, if any.
  final int? triageSessionId;

  @override
  State<BookingScreen> createState() => _BookingScreenState();
}

class _BookingScreenState extends State<BookingScreen> {
  late final BookingService _service;
  late Future<List<ClinicOption>> _clinics;
  int _selectedClinic = 0;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? BookingService();
    _load();
  }

  void _load() {
    _clinics = _service.clinics(triageSessionId: widget.triageSessionId);
  }

  void _retry() {
    setState(() {
      _selectedClinic = 0;
      _load();
    });
  }

  @override
  Widget build(BuildContext context) {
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
                    title: 'Choose a clinic',
                    onBack: () {
                      final router = GoRouter.of(context);
                      if (router.canPop()) {
                        router.pop();
                      } else {
                        router.go('/home');
                      }
                    },
                  ),
                  const SizedBox(height: 12),
                  Container(
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: const Color(0xFFE8F8F6),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Text(
                      'Only verified clinics with appointment slots published by their staff are shown.',
                      style: GoogleFonts.inter(
                        color: AppTheme.brandText,
                        fontSize: 13,
                        fontWeight: FontWeight.w500,
                        height: 18 / 13,
                      ),
                    ),
                  ),
                  const SizedBox(height: 16),
                  FutureBuilder<List<ClinicOption>>(
                    future: _clinics,
                    builder: (context, snapshot) {
                      if (snapshot.connectionState == ConnectionState.waiting) {
                        return const Padding(
                          padding: EdgeInsets.only(top: 64),
                          child: Center(child: CircularProgressIndicator()),
                        );
                      }
                      if (snapshot.hasError) {
                        return _BookingMessage(
                          icon: Icons.cloud_off_outlined,
                          title: 'Could not load clinics',
                          message: apiError(snapshot.error!),
                          actionLabel: 'Try again',
                          onAction: _retry,
                        );
                      }
                      final clinics = snapshot.data ?? const [];
                      if (clinics.isEmpty) {
                        return const _BookingMessage(
                          icon: Icons.calendar_month_outlined,
                          title: 'No appointment slots yet',
                          message:
                              'Verified clinics will appear here after clinic staff publish an available slot.',
                        );
                      }
                      final selectedIndex =
                          _selectedClinic.clamp(0, clinics.length - 1);
                      final selected = clinics[selectedIndex];
                      final matchedFor = clinics.first.recommendedFor;
                      return Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          if (widget.triageSessionId != null) ...[
                            _RecommendationNote(specialty: matchedFor),
                            const SizedBox(height: 12),
                          ],
                          Text(
                            '${clinics.length} clinic${clinics.length == 1 ? '' : 's'} available',
                            style: GoogleFonts.inter(
                              color: AppTheme.textLight,
                              fontSize: 13,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          const SizedBox(height: 10),
                          for (var index = 0;
                              index < clinics.length;
                              index++) ...[
                            DecoratedBox(
                              decoration: BoxDecoration(
                                borderRadius: BorderRadius.circular(16),
                                border: index == selectedIndex
                                    ? Border.all(
                                        color: AppTheme.primaryTeal, width: 2)
                                    : null,
                              ),
                              child: CareLinkInfoCard(
                                icon: clinics[index].recommendedFor != null
                                    ? Icons.recommend_rounded
                                    : Icons.local_hospital_outlined,
                                title: clinics[index].recommendedFor != null
                                    ? '${clinics[index].name} • Recommended'
                                    : clinics[index].name,
                                subtitle:
                                    '${clinics[index].city}, ${clinics[index].state} • ${clinics[index].specialtyLabel}',
                                meta:
                                    '${clinics[index].availableSlotCount} available slot${clinics[index].availableSlotCount == 1 ? '' : 's'} • Next ${_shortDate(clinics[index].nextAvailableDate)} at ${_timeLabel(clinics[index].nextAvailableTime)}',
                                onTap: () =>
                                    setState(() => _selectedClinic = index),
                              ),
                            ),
                            const SizedBox(height: 12),
                          ],
                          Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 8),
                            child: CareLinkPrimaryButton(
                              label: 'View ${selected.name}',
                              onPressed: () => context.push(
                                _withTriage(
                                    '/book/clinic', widget.triageSessionId),
                                extra: selected,
                              ),
                            ),
                          ),
                        ],
                      );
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

/// Keeps the triage session attached as the patient moves through booking.
String _withTriage(String path, int? triageSessionId) =>
    triageSessionId == null ? path : '$path?triageSessionId=$triageSessionId';

class _RecommendationNote extends StatelessWidget {
  const _RecommendationNote({required this.specialty});

  final String? specialty;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: const Color(0xFFFFFBEB),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Text(
        specialty == null
            ? 'No clinic currently matches your symptom assessment. All available clinics are shown.'
            : 'Clinics offering $specialty, matched to your symptom assessment, are listed first.',
        style: GoogleFonts.inter(
          color: AppTheme.textDark,
          fontSize: 13,
          fontWeight: FontWeight.w500,
          height: 18 / 13,
        ),
      ),
    );
  }
}

class _BookingMessage extends StatelessWidget {
  const _BookingMessage({
    required this.icon,
    required this.title,
    required this.message,
    this.actionLabel,
    this.onAction,
  });

  final IconData icon;
  final String title;
  final String message;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 44),
      child: Column(
        children: [
          Icon(icon, size: 42, color: AppTheme.textMuted),
          const SizedBox(height: 12),
          Text(title,
              textAlign: TextAlign.center,
              style: GoogleFonts.outfit(
                  color: AppTheme.textDark,
                  fontSize: 18,
                  fontWeight: FontWeight.w600)),
          const SizedBox(height: 6),
          Text(message,
              textAlign: TextAlign.center,
              style: GoogleFonts.inter(
                  color: AppTheme.textLight, fontSize: 14, height: 1.4)),
          if (onAction != null) ...[
            const SizedBox(height: 16),
            TextButton(onPressed: onAction, child: Text(actionLabel!)),
          ],
        ],
      ),
    );
  }
}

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

String _shortDate(DateTime date) => '${date.day} ${_months[date.month - 1]}';

String _timeLabel(String value) {
  final parts = value.split(':');
  final hour = int.parse(parts[0]);
  final displayHour = hour % 12 == 0 ? 12 : hour % 12;
  return '$displayHour:${parts[1]} ${hour < 12 ? 'AM' : 'PM'}';
}
