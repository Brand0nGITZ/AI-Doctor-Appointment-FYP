import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';

class MedicalRecordsScreen extends StatefulWidget {
  const MedicalRecordsScreen({super.key});

  @override
  State<MedicalRecordsScreen> createState() => _MedicalRecordsScreenState();
}

class _MedicalRecordsScreenState extends State<MedicalRecordsScreen> {
  final _searchController = TextEditingController();
  String _filter = 'All';

  static const _records = [
    MedicalRecord.completeBloodCount,
    MedicalRecord(
      title: 'Chest X-ray',
      provider: 'KL Diagnostic Centre',
      date: '03 Jul 2026',
      fileType: 'JPG',
      fileSize: '3.2 MB',
      category: 'Imaging',
    ),
    MedicalRecord(
      title: 'Digital prescription',
      provider: 'KL Family Clinic',
      date: '20 Jun 2026',
      fileType: 'PDF',
      fileSize: '420 KB',
      category: 'Prescriptions',
    ),
  ];

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  List<MedicalRecord> get _visibleRecords {
    final query = _searchController.text.trim().toLowerCase();
    return _records.where((record) {
      final matchesFilter = _filter == 'All' || record.category == _filter;
      final matchesQuery = query.isEmpty ||
          record.title.toLowerCase().contains(query) ||
          record.provider.toLowerCase().contains(query) ||
          record.date.toLowerCase().contains(query);
      return matchesFilter && matchesQuery;
    }).toList();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.fromLTRB(24, 0, 24, 20),
        child: CareLinkBottomNavigation(
          activeIndex: 1,
          onSelected: (index) {
            switch (index) {
              case 0:
                context.go('/home');
                break;
              case 1:
                break;
              case 2:
                context.push('/appointments/details');
                break;
              case 3:
                context.push('/profile');
                break;
            }
          },
        ),
      ),
      body: SafeArea(
        bottom: false,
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
                    title: 'Medical records',
                    onBack: () => context.pop(),
                  ),
                  const SizedBox(height: 11),
                  TextField(
                    controller: _searchController,
                    onChanged: (_) => setState(() {}),
                    style: _body14.copyWith(color: AppTheme.textDark),
                    decoration: InputDecoration(
                      hintText: 'Search reports, clinics, or dates',
                      hintStyle: _body14.copyWith(color: AppTheme.textMuted),
                      contentPadding:
                          const EdgeInsets.symmetric(horizontal: 16),
                      constraints: const BoxConstraints.tightFor(height: 52),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(14),
                        borderSide:
                            const BorderSide(color: AppTheme.borderColor),
                      ),
                    ),
                  ),
                  const SizedBox(height: 6),
                  SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: Row(
                      children: [
                        'All',
                        'Lab results',
                        'Imaging',
                        'Prescriptions'
                      ]
                          .map((filter) => Padding(
                                padding: const EdgeInsets.only(right: 18),
                                child: InkWell(
                                  onTap: () => setState(() => _filter = filter),
                                  child: Text(
                                    filter,
                                    style: GoogleFonts.inter(
                                      color: AppTheme.brandText,
                                      fontSize: 12,
                                      fontWeight: _filter == filter
                                          ? FontWeight.w700
                                          : FontWeight.w600,
                                    ),
                                  ),
                                ),
                              ))
                          .toList(),
                    ),
                  ),
                  const SizedBox(height: 11),
                  Container(
                    constraints: const BoxConstraints(minHeight: 88),
                    padding: const EdgeInsets.all(14),
                    decoration: BoxDecoration(
                      color: const Color(0xFFE8F8F6),
                      borderRadius: BorderRadius.circular(16),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text('Keep your care team informed',
                            style: _body14Medium),
                        const SizedBox(height: 5),
                        Text(
                          'Upload reports before appointments so doctors can review relevant history.',
                          style: _label12,
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 11),
                  const CareLinkSectionTitle('Recent records'),
                  const SizedBox(height: 6),
                  if (_visibleRecords.isEmpty)
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 32),
                      child: Text(
                        'No matching records found.',
                        textAlign: TextAlign.center,
                        style: _body14,
                      ),
                    )
                  else
                    for (final record in _visibleRecords) ...[
                      CareLinkInfoCard(
                        height: 104,
                        icon: Icons.description_outlined,
                        title: record.title,
                        subtitle: record.provider,
                        meta: record.metadata,
                        onTap: () => context.push(
                          '/records/details',
                          extra: record,
                        ),
                      ),
                      const SizedBox(height: 11),
                    ],
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    child: CareLinkPrimaryButton(
                      label: 'Upload medical report',
                      onPressed: () => context.push('/records/upload'),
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

class UploadMedicalReportScreen extends StatefulWidget {
  const UploadMedicalReportScreen({super.key});

  @override
  State<UploadMedicalReportScreen> createState() =>
      _UploadMedicalReportScreenState();
}

class _UploadMedicalReportScreenState extends State<UploadMedicalReportScreen> {
  final _dateController = TextEditingController(text: '12 August 2026');
  final _providerController =
      TextEditingController(text: 'Sunrise Medical Lab');
  String _reportType = 'Lab result';
  bool _fileSelected = true;

  @override
  void dispose() {
    _dateController.dispose();
    _providerController.dispose();
    super.dispose();
  }

  void _upload() {
    if (!_fileSelected ||
        _dateController.text.trim().isEmpty ||
        _providerController.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
            content: Text('Select a file and complete its details.')),
      );
      return;
    }
    final record = MedicalRecord(
      title: 'Complete blood count',
      provider: _providerController.text.trim(),
      date: '12 Aug 2026',
      fileType: 'PDF',
      fileSize: '1.8 MB',
      category: _reportType == 'Lab result' ? 'Lab results' : _reportType,
    );
    context.push('/records/uploaded', extra: record);
  }

  @override
  Widget build(BuildContext context) {
    return _RecordsPage(
      title: 'Upload medical report',
      children: [
        Text(
          '1  Select file     2  Add details     3  Review',
          textAlign: TextAlign.center,
          style: _label12.copyWith(
            color: AppTheme.brandText,
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 12),
        InkWell(
          onTap: () => setState(() => _fileSelected = true),
          borderRadius: BorderRadius.circular(18),
          child: Container(
            constraints: const BoxConstraints(minHeight: 150),
            padding: const EdgeInsets.all(18),
            decoration: BoxDecoration(
              color: const Color(0xFFE8F8F6),
              border: Border.all(color: AppTheme.primaryTeal, width: 2),
              borderRadius: BorderRadius.circular(18),
            ),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const Icon(
                  Icons.upload_file_outlined,
                  color: AppTheme.brandText,
                  size: 36,
                ),
                const SizedBox(height: 8),
                Text('Choose a file or scan a document', style: _body14Medium),
                const SizedBox(height: 8),
                Text('PDF, JPG, or PNG • Max 10 MB', style: _label12),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        if (_fileSelected)
          Container(
            height: 58,
            padding: const EdgeInsets.symmetric(horizontal: 14),
            decoration: _cardDecoration(radius: 12),
            child: Row(
              children: [
                Expanded(
                  child: Text('blood_test_aug_2026.pdf', style: _body14Medium),
                ),
                Text(
                  '1.8 MB  ✓',
                  style: _label12.copyWith(
                    color: const Color(0xFF16A34A),
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        const SizedBox(height: 12),
        Wrap(
          alignment: WrapAlignment.center,
          spacing: 6,
          children: ['Lab result', 'Imaging', 'Prescription']
              .map((type) => ChoiceChip(
                    label: Text(type),
                    selected: _reportType == type,
                    onSelected: (_) => setState(() => _reportType = type),
                  ))
              .toList(),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkTextField(
            controller: _dateController,
            label: 'Report date',
            hintText: '12 August 2026',
            supportingText: 'Use the date shown on the document.',
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkTextField(
            controller: _providerController,
            label: 'Healthcare provider',
            hintText: 'Sunrise Medical Lab',
            supportingText: 'Clinic, hospital, laboratory, or pharmacy.',
          ),
        ),
        Container(
          constraints: const BoxConstraints(minHeight: 86),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
          decoration: BoxDecoration(
            color: const Color(0xFFFFFBEB),
            borderRadius: BorderRadius.circular(14),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Privacy check',
                style: _body14Medium.copyWith(color: const Color(0xFFB45309)),
              ),
              const SizedBox(height: 5),
              Text(
                'Only upload records belonging to you. Remove unrelated third-party information.',
                style: _label12.copyWith(color: AppTheme.textDark),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'Upload securely',
            onPressed: _upload,
          ),
        ),
      ],
    );
  }
}

class ReportUploadedScreen extends StatelessWidget {
  const ReportUploadedScreen({
    super.key,
    this.record = MedicalRecord.completeBloodCount,
  });

  final MedicalRecord record;

  @override
  Widget build(BuildContext context) {
    return _RecordsPage(
      title: 'Upload complete',
      gap: 18,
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
          'Report uploaded securely',
          textAlign: TextAlign.center,
          style: GoogleFonts.outfit(
            color: AppTheme.textDark,
            fontSize: 24,
            fontWeight: FontWeight.w600,
          ),
        ),
        Text(
          'It is now part of your private medical-record timeline.',
          textAlign: TextAlign.center,
          style: _body14,
        ),
        const Align(
          child: CareLinkStatusBadge(
            label: 'Processing',
            backgroundColor: Color(0xFFFFFBEB),
            foregroundColor: Color(0xFFB45309),
          ),
        ),
        CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: record.title,
          subtitle: record.provider,
          meta: record.metadata,
        ),
        Container(
          constraints: const BoxConstraints(minHeight: 174),
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('What happens next', style: _body14Medium),
              const SizedBox(height: 8),
              Text(
                '• Virus and file-safety scan\n'
                '• Secure text indexing for search\n'
                '• You decide which clinic can view it\n\n'
                'CareLink does not diagnose from uploaded reports.',
                style: _body14,
              ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'View report details',
            onPressed: () => context.push('/records/details', extra: record),
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkSecondaryButton(
            label: 'Upload another report',
            onPressed: () => context.go('/records/upload'),
          ),
        ),
      ],
    );
  }
}

class MedicalReportDetailsScreen extends StatelessWidget {
  const MedicalReportDetailsScreen({
    super.key,
    this.record = MedicalRecord.completeBloodCount,
  });

  final MedicalRecord record;

  Future<void> _delete(BuildContext context) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Delete this report?'),
        content: const Text('This removes the report from CareLink.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Keep report'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Delete'),
          ),
        ],
      ),
    );
    if (confirmed == true && context.mounted) context.go('/records');
  }

  @override
  Widget build(BuildContext context) {
    return _RecordsPage(
      title: 'Report details',
      children: [
        const Align(child: CareLinkStatusBadge(label: 'Ready')),
        const SizedBox(height: 12),
        CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: record.title,
          subtitle: record.provider,
          meta: record.metadata,
        ),
        const SizedBox(height: 12),
        Container(
          constraints: const BoxConstraints(minHeight: 270),
          padding: const EdgeInsets.all(18),
          decoration: _cardDecoration(),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('COMPLETE BLOOD COUNT', style: _body14Medium),
              const SizedBox(height: 10),
              Text('Patient: John Doe     Lab ID: SML-260812', style: _label12),
              const SizedBox(height: 10),
              const Divider(height: 1),
              const SizedBox(height: 12),
              const _LabRow('Haemoglobin', '14.2 g/dL', 'Within range'),
              const _LabRow('White cell count', '7.1 ×10⁹/L', 'Within range'),
              const _LabRow('Platelets', '268 ×10⁹/L', 'Within range'),
              const SizedBox(height: 8),
              Text(
                'Results should be interpreted by a qualified clinician alongside your symptoms and history.',
                style: _label12.copyWith(color: AppTheme.textMuted),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        Container(
          constraints: const BoxConstraints(minHeight: 92),
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(14),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Clinic access', style: _body14Medium),
              const SizedBox(height: 5),
              Text(
                'KL Family Clinic can view this report until 20 Aug 2026.  Manage access →',
                style: _label12,
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'Download report',
            onPressed: () => ScaffoldMessenger.of(context).showSnackBar(
              const SnackBar(content: Text('Report download started.')),
            ),
          ),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkDestructiveButton(
            label: 'Delete from CareLink',
            onPressed: () => _delete(context),
          ),
        ),
      ],
    );
  }
}

class _LabRow extends StatelessWidget {
  const _LabRow(this.name, this.value, this.status);

  final String name;
  final String value;
  final String status;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Row(
        children: [
          Expanded(flex: 4, child: Text(name, style: _label12)),
          Expanded(flex: 3, child: Text(value, style: _label12)),
          Expanded(flex: 4, child: Text(status, style: _label12)),
        ],
      ),
    );
  }
}

class _RecordsPage extends StatelessWidget {
  const _RecordsPage({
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
            padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 342),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(title: title, onBack: () => context.pop()),
                  const SizedBox(height: 12),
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

TextStyle get _label12 => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 12,
      fontWeight: FontWeight.w500,
      height: 16 / 12,
      letterSpacing: 0.2,
    );
