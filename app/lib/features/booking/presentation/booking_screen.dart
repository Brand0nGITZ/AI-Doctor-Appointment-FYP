import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/booking/domain/booking_models.dart';

class BookingScreen extends StatefulWidget {
  const BookingScreen({super.key});

  @override
  State<BookingScreen> createState() => _BookingScreenState();
}

class _BookingScreenState extends State<BookingScreen> {
  int _selectedDoctor = 0;

  static const _doctors = [
    DoctorOption.sarah,
    DoctorOption(
      name: 'Dr. Amir Rahman',
      specialty: 'Family medicine',
      yearsExperience: 8,
      matchPercent: 91,
      distanceKm: 2.4,
      fee: 40,
      registrationNumber: 'MMC 63108',
    ),
    DoctorOption(
      name: 'Dr. Mei Ling',
      specialty: 'Internal medicine',
      yearsExperience: 12,
      matchPercent: 87,
      distanceKm: 3.1,
      fee: 65,
      registrationNumber: 'MMC 49216',
    ),
  ];

  @override
  Widget build(BuildContext context) {
    final selected = _doctors[_selectedDoctor];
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
                    title: 'Recommended doctors',
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 12),
                  Container(
                    constraints: const BoxConstraints(minHeight: 94),
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: const Color(0xFFE8F8F6),
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Based on your headache triage',
                          style: GoogleFonts.inter(
                            color: AppTheme.brandText,
                            fontSize: 14,
                            fontWeight: FontWeight.w500,
                            height: 20 / 14,
                          ),
                        ),
                        const SizedBox(height: 5),
                        Text(
                          '3 doctors match your needs. This is decision support—not a diagnosis.',
                          style: GoogleFonts.inter(
                            color: AppTheme.textLight,
                            fontSize: 12,
                            fontWeight: FontWeight.w500,
                            height: 16 / 12,
                            letterSpacing: 0.2,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    'Today     Within 5 km     General medicine',
                    textAlign: TextAlign.center,
                    style: GoogleFonts.inter(
                      color: AppTheme.brandText,
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      height: 16 / 12,
                      letterSpacing: 0.2,
                    ),
                  ),
                  const SizedBox(height: 12),
                  for (var index = 0; index < _doctors.length; index++) ...[
                    DecoratedBox(
                      decoration: BoxDecoration(
                        borderRadius: BorderRadius.circular(16),
                        border: index == _selectedDoctor
                            ? Border.all(color: AppTheme.primaryTeal, width: 2)
                            : null,
                      ),
                      child: CareLinkInfoCard(
                        icon: Icons.description_outlined,
                        title: _doctors[index].name,
                        subtitle:
                            '${_doctors[index].specialty} • ${_doctors[index].yearsExperience} years',
                        meta:
                            '${_doctors[index].matchPercent}% match • ${_doctors[index].distanceKm} km • From RM${_doctors[index].fee}',
                        onTap: () => setState(() => _selectedDoctor = index),
                      ),
                    ),
                    const SizedBox(height: 12),
                  ],
                  Text(
                    _selectedDoctor == 0
                        ? 'Why Sarah matches: strong primary-care experience with acute headaches, same-day availability, and close proximity.'
                        : '${selected.name} matches your selected specialty, distance, and availability filters.',
                    style: GoogleFonts.inter(
                      color: AppTheme.textLight,
                      fontSize: 14,
                      height: 20 / 14,
                    ),
                  ),
                  const SizedBox(height: 18),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    child: CareLinkPrimaryButton(
                      label: 'View ${selected.name}’s profile',
                      onPressed: () =>
                          context.push('/book/doctor', extra: selected),
                    ),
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
