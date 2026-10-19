import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';

/// Link that opens the reasoning behind a triage result and the symptom
/// profile compiled during the interview. A bottom sheet keeps the result
/// card compact and scrolls on short screens.
class TriageAssessmentDetails extends StatelessWidget {
  const TriageAssessmentDetails({
    super.key,
    required this.rationale,
    required this.symptoms,
  });

  final String? rationale;
  final List<TriageSymptom> symptoms;

  @override
  Widget build(BuildContext context) {
    final reason = rationale?.trim() ?? '';
    if (reason.isEmpty && symptoms.isEmpty) return const SizedBox.shrink();

    // Plain text link so the fixed-height result card does not grow.
    return Semantics(
      button: true,
      child: InkWell(
        borderRadius: BorderRadius.circular(6),
        onTap: () => showModalBottomSheet<void>(
          context: context,
          isScrollControlled: true,
          showDragHandle: true,
          backgroundColor: AppTheme.surfaceColor,
          builder: (context) =>
              _DetailsSheet(reason: reason, symptoms: symptoms),
        ),
        child: Text(
          'Why this result',
          style: GoogleFonts.inter(
            color: AppTheme.brandText,
            fontSize: 10,
            fontWeight: FontWeight.w600,
            height: 14 / 10,
            decoration: TextDecoration.underline,
          ),
        ),
      ),
    );
  }
}

class _DetailsSheet extends StatelessWidget {
  const _DetailsSheet({required this.reason, required this.symptoms});

  final String reason;
  final List<TriageSymptom> symptoms;

  @override
  Widget build(BuildContext context) {
    final reported =
        symptoms.where((s) => s.status == TriageSymptom.present).toList();
    final ruledOut =
        symptoms.where((s) => s.status == TriageSymptom.denied).toList();
    final unsure = symptoms
        .where((s) =>
            s.status != TriageSymptom.present &&
            s.status != TriageSymptom.denied)
        .toList();

    return ConstrainedBox(
      constraints: BoxConstraints(
        maxHeight: MediaQuery.sizeOf(context).height * 0.7,
      ),
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(24, 0, 24, 24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Why this result',
              style: GoogleFonts.outfit(
                color: AppTheme.textDark,
                fontSize: 18,
                fontWeight: FontWeight.w600,
              ),
            ),
            if (reason.isNotEmpty) ...[
              const SizedBox(height: 8),
              Text(reason, style: _bodyStyle),
            ],
            _SymptomGroup(title: 'Reported', symptoms: reported),
            _SymptomGroup(title: 'Ruled out', symptoms: ruledOut),
            _SymptomGroup(title: 'Unsure', symptoms: unsure),
            const SizedBox(height: 12),
            Text(
              'Suggestion only, not a medical diagnosis.',
              style: GoogleFonts.inter(
                color: AppTheme.textMuted,
                fontSize: 11,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _SymptomGroup extends StatelessWidget {
  const _SymptomGroup({required this.title, required this.symptoms});

  final String title;
  final List<TriageSymptom> symptoms;

  @override
  Widget build(BuildContext context) {
    if (symptoms.isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title.toUpperCase(),
            style: GoogleFonts.inter(
              color: AppTheme.textMuted,
              fontSize: 10,
              fontWeight: FontWeight.w600,
              letterSpacing: 0.6,
            ),
          ),
          for (final symptom in symptoms)
            Padding(
              padding: const EdgeInsets.only(top: 4),
              child: Text(
                symptom.detail.isEmpty
                    ? symptom.name
                    : '${symptom.name} (${symptom.detail})',
                style: _bodyStyle.copyWith(
                  fontWeight:
                      symptom.primary ? FontWeight.w600 : FontWeight.w400,
                ),
              ),
            ),
        ],
      ),
    );
  }
}

TextStyle get _bodyStyle => GoogleFonts.inter(
      color: AppTheme.textDark,
      fontSize: 14,
      height: 20 / 14,
    );
