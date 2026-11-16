import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/services/location_service.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/data/booking_service.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';
import 'package:url_launcher/url_launcher.dart';

const _generalPractice = 'General Practice';

class BookingScreen extends StatefulWidget {
  const BookingScreen(
      {super.key, this.service, this.triageSessionId, this.locate});

  final BookingService? service;

  /// Finds the patient's position; defaults to the phone's location.
  final Future<PatientLocation?> Function()? locate;

  /// Completed symptom assessment the patient is booking from, if any.
  final int? triageSessionId;

  @override
  State<BookingScreen> createState() => _BookingScreenState();
}

class _BookingScreenState extends State<BookingScreen> {
  late final BookingService _service;
  late Future<List<DoctorListing>> _doctors;
  String? _specialty;
  bool _specialtyChosen = false;
  bool _located = true;

  @override
  void initState() {
    super.initState();
    _service = widget.service ?? BookingService();
    _load();
  }

  void _load() {
    _doctors = _fetch();
  }

  /// Without a location the list still loads, just without distances.
  Future<List<DoctorListing>> _fetch() async {
    final location = await (widget.locate ?? currentPatientLocation)();
    _located = location != null;
    return _service.doctors(
      triageSessionId: widget.triageSessionId,
      location: location,
    );
  }

  void _open(DoctorListing doctor) {
    final triageSessionId = widget.triageSessionId;
    context.push(
      triageSessionId == null
          ? '/book/time'
          : '/book/time?triageSessionId=$triageSessionId',
      extra: doctor,
    );
  }

  /// Patients who skipped triage start on general practitioners, as nothing
  /// is known about their condition. Triage results start on every doctor,
  /// with the top matches first.
  String? _activeSpecialty(List<String> specialties) {
    if (_specialtyChosen) return _specialty;
    return widget.triageSessionId == null &&
            specialties.contains(_generalPractice)
        ? _generalPractice
        : null;
  }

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
                  CareLinkAppBar(
                    title: 'Choose a doctor',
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
                  FutureBuilder<List<DoctorListing>>(
                    future: _doctors,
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
                          title: 'Could not load doctors',
                          message: apiError(snapshot.error!),
                          actionLabel: 'Try again',
                          onAction: () => setState(_load),
                        );
                      }
                      final doctors = snapshot.data ?? const [];
                      if (doctors.isEmpty) {
                        return const _BookingMessage(
                          icon: Icons.calendar_month_outlined,
                          title: 'No doctors yet',
                          message:
                              'Doctors at verified clinics will appear here.',
                        );
                      }
                      return _doctorList(doctors);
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

  Widget _doctorList(List<DoctorListing> doctors) {
    final specialties =
        doctors.map((doctor) => doctor.speciality).toSet().toList()..sort();
    final active = _activeSpecialty(specialties);
    final shown = active == null
        ? doctors
        : doctors.where((doctor) => doctor.speciality == active).toList();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (widget.triageSessionId != null) ...[
          _RecommendationNote(specialty: doctors.first.recommendedFor),
          const SizedBox(height: 12),
        ],
        Row(
          children: [
            SizedBox(
              width: 196,
              child: DropdownButtonFormField<String?>(
                initialValue: active,
                isExpanded: true,
                icon: const Icon(Icons.keyboard_arrow_down_rounded,
                    color: AppTheme.textDark),
                style: AppType.text(
                    color: AppTheme.textDark,
                    fontSize: 15,
                    fontWeight: FontWeight.w700),
                decoration: InputDecoration(
                  isDense: true,
                  fillColor: AppTheme.surfaceColor,
                  contentPadding: const EdgeInsets.fromLTRB(16, 12, 10, 12),
                  border: _pill,
                  enabledBorder: _pill,
                  focusedBorder: _pill.copyWith(
                      borderSide:
                          const BorderSide(color: AppTheme.deepTeal, width: 2)),
                ),
                items: [
                  const DropdownMenuItem(child: Text('All specialties')),
                  for (final specialty in specialties)
                    DropdownMenuItem(value: specialty, child: Text(specialty)),
                ],
                onChanged: (value) => setState(() {
                  _specialty = value;
                  _specialtyChosen = true;
                }),
              ),
            ),
            const Spacer(),
            Text(
              '${shown.length} doctor${shown.length == 1 ? '' : 's'}',
              style: AppType.text(color: AppTheme.textLight, fontSize: 15),
            ),
          ],
        ),
        if (!_located) ...[
          const SizedBox(height: 10),
          Text(
            'Turn on location to see how far each clinic is.',
            style: AppType.text(color: AppTheme.textLight, fontSize: 15),
          ),
        ],
        const SizedBox(height: 14),
        for (final doctor in shown) ...[
          _DoctorRow(doctor: doctor, onTap: () => _open(doctor)),
          const SizedBox(height: 14),
        ],
      ],
    );
  }
}

final _pill = OutlineInputBorder(
  borderRadius: BorderRadius.circular(999),
  borderSide: const BorderSide(color: AppTheme.borderColor),
);

class _DoctorRow extends StatelessWidget {
  const _DoctorRow({required this.doctor, required this.onTap});

  final DoctorListing doctor;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final recommendedFor = doctor.recommendedFor;
    final nextDate = doctor.nextAvailableDate;
    final nextTime = doctor.nextAvailableTime;
    final count = doctor.availableSlotCount;
    final distance = doctor.distanceKm;
    final verified = doctor.mmcVerified;
    final body = Padding(
      padding: const EdgeInsets.fromLTRB(16, 16, 16, 4),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 52,
            height: 52,
            decoration: BoxDecoration(
              color: verified ? AppTheme.tealWash : const Color(0xFFE6ECEA),
              shape: BoxShape.circle,
            ),
            alignment: Alignment.center,
            child: Text(
              careLinkInitials(doctor.name),
              style: AppType.text(
                color: verified ? AppTheme.deepTeal : AppTheme.textLight,
                fontSize: 17,
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(doctor.name,
                    style: AppType.text(
                      color: AppTheme.textDark,
                      fontSize: 17,
                      fontWeight: FontWeight.w700,
                      height: 22 / 17,
                    )),
                Text(doctor.speciality, style: _body),
                if (doctor.qualification != null)
                  Text(doctor.qualification!, style: _body),
                Text(doctor.clinic.name,
                    style: _body.copyWith(color: AppTheme.textDark)),
                _CopyableAddress(address: doctor.clinic.fullAddress),
                const SizedBox(height: 2),
                Row(
                  children: [
                    Icon(
                      verified
                          ? Icons.check_rounded
                          : Icons.error_outline_rounded,
                      size: 16,
                      color: verified ? AppTheme.deepTeal : AppTheme.amberInk,
                    ),
                    const SizedBox(width: 6),
                    Flexible(
                      child: Text(
                        verified
                            ? 'MMC verified'
                            : 'Qualification not verified',
                        style: AppType.text(
                          color:
                              verified ? AppTheme.deepTeal : AppTheme.amberInk,
                          fontSize: 14,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ],
      ),
    );
    final distanceRow = Padding(
      padding: const EdgeInsets.fromLTRB(16, 0, 4, 0),
      child: Row(
        children: [
          if (distance != null)
            Expanded(
              child: Text(
                'About ${distance.toStringAsFixed(1)} km away',
                style: AppType.text(
                  color: AppTheme.textDark,
                  fontSize: 15,
                  fontWeight: FontWeight.w700,
                ),
              ),
            )
          else
            const Spacer(),
          TextButton.icon(
            onPressed: () => launchUrl(doctor.clinic.directionsUrl,
                mode: LaunchMode.externalApplication),
            icon: const Icon(Icons.directions_outlined, size: 20),
            label: const Text('Directions'),
          ),
        ],
      ),
    );
    final next = Padding(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 14),
      child: Text(
        doctor.bookable && nextDate != null && nextTime != null
            ? 'Next ${appointmentDateLabel(nextDate)}, ${appointmentTimeLabel(nextTime)} • $count time${count == 1 ? '' : 's'}'
            : 'No times available',
        style: AppType.mono(
          color: doctor.bookable ? AppTheme.textDark : AppTheme.textLight,
          fontSize: 14,
          fontWeight: FontWeight.w500,
        ),
      ),
    );
    final content = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (recommendedFor != null)
          Container(
            color: AppTheme.deepTeal,
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
            child: Text('TOP MATCH • $recommendedFor',
                style: AppType.text(
                  color: Colors.white,
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                  letterSpacing: 0.4,
                )),
          ),
        body,
        distanceRow,
        const CareLinkPerforation(),
        next,
      ],
    );
    return DecoratedBox(
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(16),
        boxShadow: const [
          BoxShadow(
              color: Color(0x0F123A3A), offset: Offset(0, 2), blurRadius: 6),
        ],
      ),
      child: Material(
        color: AppTheme.surfaceColor,
        clipBehavior: Clip.antiAlias,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(16),
          side: BorderSide(
            color: recommendedFor != null
                ? AppTheme.deepTeal
                : AppTheme.borderColor,
            width: recommendedFor != null ? 1.5 : 1,
          ),
        ),
        child: InkWell(
          onTap: doctor.bookable ? onTap : null,
          child: content,
        ),
      ),
    );
  }
}

/// Tapping the address copies it, so patients can paste it into Waze, Grab
/// or a message.
class _CopyableAddress extends StatelessWidget {
  const _CopyableAddress({required this.address});

  final String address;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      button: true,
      hint: 'Copy address',
      child: InkWell(
        borderRadius: BorderRadius.circular(6),
        onTap: () async {
          await Clipboard.setData(ClipboardData(text: address));
          if (!context.mounted) return;
          ScaffoldMessenger.of(context)
            ..hideCurrentSnackBar()
            ..showSnackBar(const SnackBar(content: Text('Address copied')));
        },
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 4),
          child: Text(
            address,
            style: _body.copyWith(
              color: AppTheme.textDark,
              decoration: TextDecoration.underline,
              decorationStyle: TextDecorationStyle.dotted,
              decorationColor: AppTheme.textLight,
            ),
          ),
        ),
      ),
    );
  }
}

TextStyle get _body => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );

class _RecommendationNote extends StatelessWidget {
  const _RecommendationNote({required this.specialty});

  final String? specialty;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppTheme.tealWash,
        borderRadius: BorderRadius.circular(12),
      ),
      child: Text(
        specialty == null
            ? 'No doctor with open times matches your symptom assessment. All doctors are shown.'
            : 'Top matches for $specialty, from your symptom assessment, are listed first.',
        style: AppType.text(
          color: AppTheme.textDark,
          fontSize: 15,
          height: 20 / 15,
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
              style: AppType.text(
                  color: AppTheme.textDark,
                  fontSize: 18,
                  fontWeight: FontWeight.w700)),
          const SizedBox(height: 6),
          Text(message,
              textAlign: TextAlign.center,
              style: AppType.text(
                  color: AppTheme.textLight, fontSize: 15, height: 1.4)),
          if (onAction != null) ...[
            const SizedBox(height: 16),
            TextButton(onPressed: onAction, child: Text(actionLabel!)),
          ],
        ],
      ),
    );
  }
}
