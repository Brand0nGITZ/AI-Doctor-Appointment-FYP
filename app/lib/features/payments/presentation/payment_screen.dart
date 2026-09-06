import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';

class PaymentScreen extends StatelessWidget {
  const PaymentScreen({super.key});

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
                  CareLinkAppBar(
                    title: 'Bills & documents',
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 12),
                  Container(
                    constraints: const BoxConstraints(minHeight: 118),
                    padding: const EdgeInsets.all(16),
                    decoration: BoxDecoration(
                      color: const Color(0xFFFFFBEB),
                      borderRadius: BorderRadius.circular(18),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'OUTSTANDING BALANCE',
                          style: GoogleFonts.inter(
                            color: const Color(0xFFB45309),
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                            height: 16 / 12,
                            letterSpacing: 0.2,
                          ),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          'RM 85.50',
                          style: GoogleFonts.outfit(
                            color: AppTheme.textDark,
                            fontSize: 28,
                            fontWeight: FontWeight.w600,
                            height: 36 / 28,
                            letterSpacing: -0.2,
                          ),
                        ),
                        Text(
                          'Consultation & medication • Due today',
                          style: GoogleFonts.inter(
                            color: AppTheme.textLight,
                            fontSize: 14,
                            height: 20 / 14,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 12),
                  CareLinkInfoCard(
                    icon: Icons.description_outlined,
                    title: 'Invoice INV-88421',
                    subtitle: 'KL Family Clinic',
                    meta: '13 Aug 2026 • RM85.50 • Outstanding',
                    onTap: () => context.push('/payments/invoice'),
                  ),
                  const SizedBox(height: 12),
                  const CareLinkSectionTitle('Gated digital documents'),
                  const SizedBox(height: 4),
                  Text(
                    'These documents unlock automatically after successful payment.',
                    style: GoogleFonts.inter(
                      color: AppTheme.textLight,
                      fontSize: 12,
                      fontWeight: FontWeight.w500,
                      height: 16 / 12,
                      letterSpacing: 0.2,
                    ),
                  ),
                  const SizedBox(height: 8),
                  const _LockedDocument(
                    title: 'Medical certificate (MC-77312)',
                  ),
                  const SizedBox(height: 12),
                  const _LockedDocument(title: 'Digital prescription'),
                  const SizedBox(height: 12),
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    child: CareLinkPrimaryButton(
                      label: 'Pay RM 85.50 securely',
                      onPressed: () => context.push('/payments/checkout'),
                    ),
                  ),
                  const SizedBox(height: 6),
                  TextButton(
                    onPressed: () => context.push('/payments/history'),
                    child: const Text(
                      'Payment history  •  View previous receipts →',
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

class _LockedDocument extends StatelessWidget {
  const _LockedDocument({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) {
    return Container(
      constraints: const BoxConstraints(minHeight: 72),
      padding: const EdgeInsets.symmetric(horizontal: 14),
      decoration: BoxDecoration(
        color: AppTheme.surfaceColor,
        border: Border.all(color: AppTheme.borderColor),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Row(
        children: [
          Expanded(
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  overflow: TextOverflow.ellipsis,
                  style: GoogleFonts.inter(
                    color: AppTheme.textDark,
                    fontSize: 14,
                    fontWeight: FontWeight.w500,
                    height: 20 / 14,
                  ),
                ),
                const SizedBox(height: 3),
                Text(
                  'PDF • Unlocks after payment',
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
          const SizedBox(width: 8),
          const CareLinkStatusBadge(
            label: 'Locked',
            backgroundColor: Color(0xFFFEF2F2),
            foregroundColor: Color(0xFFB91C1C),
          ),
        ],
      ),
    );
  }
}
