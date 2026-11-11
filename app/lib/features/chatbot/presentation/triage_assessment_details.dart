import 'package:flutter/material.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/features/chatbot/data/chatbot_service.dart';

/// Button that opens the reasoning behind a triage result and the symptom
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

    return Align(
      alignment: Alignment.centerLeft,
      child: TextButton(
        onPressed: () => showModalBottomSheet<void>(
          context: context,
          isScrollControlled: true,
          showDragHandle: true,
          backgroundColor: AppTheme.surfaceColor,
          builder: (context) =>
              _DetailsSheet(reason: reason, symptoms: symptoms),
        ),
        style: TextButton.styleFrom(
          padding: const EdgeInsets.symmetric(vertical: 12),
          minimumSize: const Size(0, 48),
        ),
        child: const Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text('Why this result'),
            SizedBox(width: 4),
            Icon(Icons.chevron_right_rounded, size: 20),
          ],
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
        maxHeight: MediaQuery.sizeOf(context).height * 0.8,
      ),
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(24, 0, 24, 32),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              'Why this result',
              style: AppType.text(
                color: AppTheme.textDark,
                fontSize: 22,
                fontWeight: FontWeight.w700,
              ),
            ),
            if (reason.isNotEmpty) ...[
              const SizedBox(height: 16),
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: AppTheme.tealWash,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: Text(reason, style: _bodyStyle),
              ),
            ],
            _SymptomGroup(
              title: 'Symptoms you reported',
              icon: Icons.check_circle_rounded,
              color: AppTheme.deepTeal,
              symptoms: reported,
            ),
            _SymptomGroup(
              title: 'Ruled out',
              icon: Icons.cancel_rounded,
              color: AppTheme.textMuted,
              symptoms: ruledOut,
            ),
            _SymptomGroup(
              title: 'Not sure',
              icon: Icons.help_rounded,
              color: AppTheme.amberInk,
              symptoms: unsure,
            ),
            const SizedBox(height: 24),
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Icon(Icons.info_outline_rounded,
                    size: 20, color: AppTheme.textMuted),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    'This is a suggestion, not a medical diagnosis.',
                    style: _bodyStyle.copyWith(color: AppTheme.textMuted),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _SymptomGroup extends StatelessWidget {
  const _SymptomGroup({
    required this.title,
    required this.icon,
    required this.color,
    required this.symptoms,
  });

  final String title;
  final IconData icon;
  final Color color;
  final List<TriageSymptom> symptoms;

  @override
  Widget build(BuildContext context) {
    if (symptoms.isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: 24),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: AppType.text(
              color: AppTheme.textDark,
              fontSize: 18,
              fontWeight: FontWeight.w700,
            ),
          ),
          for (final symptom in symptoms)
            Padding(
              padding: const EdgeInsets.only(top: 12),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Padding(
                    padding: const EdgeInsets.only(top: 1),
                    child: Icon(icon, size: 22, color: color),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          _capitalized(symptom.name),
                          style: _bodyStyle.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        if (symptom.primary)
                          Text(
                            'Main concern',
                            style: _bodyStyle.copyWith(
                              color: AppTheme.deepTeal,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        if (symptom.detail.isNotEmpty)
                          Text(
                            symptom.detail,
                            style: _bodyStyle.copyWith(
                              color: AppTheme.textLight,
                            ),
                          ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }
}

String _capitalized(String text) =>
    text.isEmpty ? text : '${text[0].toUpperCase()}${text.substring(1)}';

TextStyle get _bodyStyle => AppType.text(
      color: AppTheme.textDark,
      fontSize: 15,
      height: 22 / 15,
    );
