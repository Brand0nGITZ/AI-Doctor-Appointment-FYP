import 'package:flutter/material.dart';
import 'package:file_picker/file_picker.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';
import 'package:patient_app/features/records/data/medical_records_service.dart';

class MedicalRecordsScreen extends StatefulWidget {
  const MedicalRecordsScreen({super.key});

  @override
  State<MedicalRecordsScreen> createState() => _MedicalRecordsScreenState();
}

class _MedicalRecordsScreenState extends State<MedicalRecordsScreen> {
  final _searchController = TextEditingController();
  final _service = MedicalRecordsService();
  String _filter = 'All';
  List<MedicalRecord> _records = const [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final records = await _service.list();
      if (mounted) setState(() => _records = records);
    } catch (error) {
      if (mounted) setState(() => _error = apiError(error));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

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
                  if (_loading)
                    const Padding(
                      padding: EdgeInsets.symmetric(vertical: 32),
                      child: Center(child: CircularProgressIndicator()),
                    )
                  else if (_error != null)
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 20),
                      child: Column(children: [
                        Text(_error!,
                            textAlign: TextAlign.center, style: _body14),
                        TextButton(
                            onPressed: _load, child: const Text('Try again')),
                      ]),
                    )
                  else if (_visibleRecords.isEmpty)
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
                      onPressed: () async {
                        await context.push('/records/upload');
                        if (mounted) _load();
                      },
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
  final _service = MedicalRecordsService();
  final _titleController = TextEditingController();
  final _dateController = TextEditingController();
  final _providerController = TextEditingController();
  String _reportType = 'Lab results';
  PlatformFile? _file;
  DateTime? _reportDate;
  bool _busy = false;
  bool _consentToProcess = false;

  @override
  void dispose() {
    _titleController.dispose();
    _dateController.dispose();
    _providerController.dispose();
    super.dispose();
  }

  Future<void> _selectFile() async {
    final result = await FilePicker.pickFiles(
      type: FileType.custom,
      allowedExtensions: const ['pdf', 'jpg', 'jpeg', 'png'],
      withData: true,
    );
    if (result == null) return;
    final selected = result.files.single;
    if (selected.size > 10 * 1024 * 1024) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(
              content: Text('Medical report must not exceed 10 MB.')),
        );
      }
      return;
    }
    setState(() {
      _file = selected;
      if (_titleController.text.isEmpty) {
        _titleController.text =
            selected.name.replaceFirst(RegExp(r'\.[^.]+$'), '');
      }
    });
  }

  Future<void> _selectDate() async {
    final selected = await showDatePicker(
      context: context,
      initialDate: _reportDate ?? DateTime.now(),
      firstDate: DateTime(1900),
      lastDate: DateTime.now(),
    );
    if (selected == null) return;
    setState(() {
      _reportDate = selected;
      _dateController.text =
          '${selected.day.toString().padLeft(2, '0')}/${selected.month.toString().padLeft(2, '0')}/${selected.year}';
    });
  }

  Future<void> _upload() async {
    if (_file == null ||
        _titleController.text.trim().isEmpty ||
        _reportDate == null ||
        _dateController.text.trim().isEmpty ||
        _providerController.text.trim().isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
            content: Text('Select a file and complete its details.')),
      );
      return;
    }
    if (!_consentToProcess) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
            content:
                Text('Confirm consent before uploading this medical report.')),
      );
      return;
    }
    setState(() => _busy = true);
    try {
      final record = await _service.upload(
        file: _file!,
        title: _titleController.text.trim(),
        provider: _providerController.text.trim(),
        reportDate: _reportDate!,
        category: _reportType,
      );
      if (mounted) {
        context.pushReplacement('/records/uploaded', extra: record);
      }
    } catch (error) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(apiError(error))),
        );
      }
    } finally {
      if (mounted) {
        setState(() => _busy = false);
      }
    }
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
          onTap: _busy ? null : _selectFile,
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
        if (_file != null)
          Container(
            height: 58,
            padding: const EdgeInsets.symmetric(horizontal: 14),
            decoration: _cardDecoration(radius: 12),
            child: Row(
              children: [
                Expanded(
                  child: Text(_file!.name,
                      style: _body14Medium, overflow: TextOverflow.ellipsis),
                ),
                Text(
                  '${(_file!.size / 1024 / 1024).toStringAsFixed(1)} MB  ✓',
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
          children: [
            'Lab results',
            'Imaging',
            'Prescriptions',
            'Medical certificate',
            'Other'
          ]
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
            controller: _titleController,
            label: 'Report title',
            hintText: 'Complete blood count',
            supportingText: 'Use a short name you will recognise.',
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: InkWell(
            onTap: _busy ? null : _selectDate,
            child: IgnorePointer(
              child: CareLinkTextField(
                controller: _dateController,
                label: 'Report date',
                hintText: 'Select report date',
                supportingText: 'Use the date shown on the document.',
              ),
            ),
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
        CheckboxListTile(
          value: _consentToProcess,
          onChanged: _busy
              ? null
              : (value) => setState(() => _consentToProcess = value ?? false),
          controlAffinity: ListTileControlAffinity.leading,
          contentPadding: const EdgeInsets.symmetric(horizontal: 8),
          title: Text('I confirm this report belongs to me.',
              style: _body14Medium),
          subtitle: Text(
            'I consent to CareLink processing its health information using OCR. I understand OCR may make mistakes.',
            style: _label12,
          ),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: _busy ? 'Uploading and reading…' : 'Upload securely',
            onPressed: _busy ? null : _upload,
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
        Align(
          child: CareLinkStatusBadge(
            label: record.isReady ? 'OCR ready' : 'Uploaded — OCR pending',
            backgroundColor: record.isReady
                ? const Color(0xFFECFDF5)
                : const Color(0xFFFFFBEB),
            foregroundColor: record.isReady
                ? const Color(0xFF16A34A)
                : const Color(0xFFB45309),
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
                '• OCR extracts readable text from the document\n'
                '• Laboratory values are shown as unverified results\n'
                '• The original file remains in private storage\n\n'
                'CareLink does not diagnose from uploaded reports. Always compare OCR results with the original.',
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
  MedicalRecordsService get _service => MedicalRecordsService();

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
    if (confirmed == true && context.mounted) {
      try {
        await _service.delete(record.id);
        if (context.mounted) context.go('/records');
      } catch (error) {
        if (context.mounted) {
          ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text(apiError(error))),
          );
        }
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return _RecordsPage(
      title: 'Report details',
      children: [
        Align(
          child: CareLinkStatusBadge(
            label: record.status == 'READY'
                ? 'Ready'
                : record.status == 'FAILED'
                    ? 'OCR unavailable'
                    : 'Processing',
            backgroundColor: record.status == 'FAILED'
                ? const Color(0xFFFEF2F2)
                : record.status == 'READY'
                    ? const Color(0xFFECFDF5)
                    : const Color(0xFFFFFBEB),
            foregroundColor: record.status == 'FAILED'
                ? const Color(0xFFB91C1C)
                : record.status == 'READY'
                    ? const Color(0xFF16A34A)
                    : const Color(0xFFB45309),
          ),
        ),
        const SizedBox(height: 12),
        CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: record.title,
          subtitle: record.provider,
          meta: record.metadata,
        ),
        const SizedBox(height: 12),
        if (record.extractedValues.isNotEmpty) ...[
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(18),
            decoration: _cardDecoration(),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('EXTRACTED LABORATORY VALUES', style: _body14Medium),
                const SizedBox(height: 6),
                Text(
                    'Unverified OCR results — compare every value with the original report.',
                    style: _label12.copyWith(color: AppTheme.textMuted)),
                const SizedBox(height: 12),
                ...record.extractedValues.map((value) => Container(
                      padding: const EdgeInsets.symmetric(vertical: 10),
                      decoration: const BoxDecoration(
                        border: Border(
                            bottom: BorderSide(color: Color(0xFFE5E7EB))),
                      ),
                      child: Row(children: [
                        Expanded(
                            child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(value.name, style: _body14Medium),
                            if (value.referenceRange != null)
                              Text('Reference: ${value.referenceRange}',
                                  style: _label12),
                          ],
                        )),
                        Text(
                            '${value.value}${value.unit == null ? '' : ' ${value.unit}'}',
                            style: _body14Medium),
                        if (value.flag != null) ...[
                          const SizedBox(width: 8),
                          CareLinkStatusBadge(
                            label: value.flag!,
                            backgroundColor: value.flag == 'NORMAL'
                                ? const Color(0xFFECFDF5)
                                : const Color(0xFFFFF7ED),
                            foregroundColor: value.flag == 'NORMAL'
                                ? const Color(0xFF15803D)
                                : const Color(0xFFC2410C),
                          ),
                        ],
                      ]),
                    )),
              ],
            ),
          ),
          const SizedBox(height: 12),
        ],
        Container(
          constraints: const BoxConstraints(minHeight: 270),
          padding: const EdgeInsets.all(18),
          decoration: _cardDecoration(),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('EXTRACTED REPORT TEXT', style: _body14Medium),
              const SizedBox(height: 10),
              Text(
                record.extractedText?.trim().isNotEmpty == true
                    ? record.extractedText!
                    : record.errorMessage ??
                        'OCR processing has not completed yet.',
                style: _label12,
              ),
              const SizedBox(height: 8),
              Text(
                'OCR text may contain mistakes. Verify it against the original report and consult a qualified clinician.',
                style: _label12.copyWith(color: AppTheme.textMuted),
              ),
            ],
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
