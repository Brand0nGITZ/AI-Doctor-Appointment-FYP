import 'dart:async';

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
  const MedicalRecordsScreen({super.key, this.service});

  final MedicalRecordsService? service;

  @override
  State<MedicalRecordsScreen> createState() => _MedicalRecordsScreenState();
}

class _MedicalRecordsScreenState extends State<MedicalRecordsScreen> {
  final _searchController = TextEditingController();
  late final _service = widget.service ?? MedicalRecordsService();
  Timer? _pollTimer;
  int _latestLoad = 0;
  List<MedicalRecord> _records = const [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    MedicalRecordsService.revision.addListener(_load);
    _load();
  }

  /// Only the newest request may update the list, so a slow older response
  /// cannot bring back a report that has since been deleted.
  Future<void> _load({bool background = false}) async {
    final load = ++_latestLoad;
    _pollTimer?.cancel();
    if (!background) {
      setState(() {
        _loading = true;
        _error = null;
      });
    }
    try {
      final records = await _service.list();
      if (!mounted || load != _latestLoad) return;
      setState(() {
        _records = records;
        _error = null;
        _loading = false;
      });
      if (records.any((record) => record.status == 'PROCESSING')) {
        _pollAgain();
      }
    } catch (error) {
      if (!mounted || load != _latestLoad) return;
      setState(() {
        if (!background) _error = apiError(error);
        _loading = false;
      });
      if (background) _pollAgain();
    }
  }

  void _pollAgain() {
    _pollTimer =
        Timer(const Duration(seconds: 3), () => _load(background: true));
  }

  @override
  void dispose() {
    MedicalRecordsService.revision.removeListener(_load);
    _pollTimer?.cancel();
    _searchController.dispose();
    super.dispose();
  }

  List<MedicalRecord> get _activeRecords => _records
      .where((record) => !MedicalRecordsService.isRemoved(record.id))
      .toList();

  List<MedicalRecord> get _visibleRecords {
    final query = _searchController.text.trim().toLowerCase();
    return _activeRecords.where((record) {
      return query.isEmpty ||
          record.title.toLowerCase().contains(query) ||
          record.provider.toLowerCase().contains(query) ||
          record.date.toLowerCase().contains(query);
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
                context.push('/appointments');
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
                    onBack: () =>
                        context.canPop() ? context.pop() : context.go('/home'),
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
                  const SizedBox(height: 14),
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
                  if (_loading && _activeRecords.isEmpty)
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
                          record.status == 'PROCESSING'
                              ? '/records/uploaded'
                              : '/records/details',
                          extra: record,
                        ),
                      ),
                      const SizedBox(height: 11),
                    ],
                  if (_activeRecords.length >= 2) ...[
                    Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 8),
                      child: CareLinkSecondaryButton(
                        label: 'Compare medical reports',
                        onPressed: () => context.push(
                          '/records/compare',
                          extra: _activeRecords,
                        ),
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
  static const _maxPages = 10;

  /// The report's pages in upload order: one PDF, or one or more photos.
  final List<PlatformFile> _pages = [];
  bool _busy = false;
  bool _consentToProcess = false;

  bool _isPdf(PlatformFile file) => file.name.toLowerCase().endsWith('.pdf');

  void _say(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text(message)));
  }

  /// Adds the chosen files. A PDF already holds every page, so it replaces
  /// anything chosen before; photos are added after the pages already chosen.
  Future<void> _selectFile() async {
    final result = await FilePicker.pickFiles(
      type: FileType.custom,
      allowedExtensions: const ['pdf', 'jpg', 'jpeg', 'png'],
      allowMultiple: true,
      withData: true,
    );
    if (result == null || result.files.isEmpty) return;
    final chosen = result.files;
    if (chosen.any((file) => file.size > 10 * 1024 * 1024)) {
      _say('Each page must be 10 MB or smaller.');
      return;
    }
    final pdfs = chosen.where(_isPdf).toList();
    if (pdfs.isNotEmpty) {
      if (chosen.length > 1) {
        _say('Choose one PDF on its own, or several photos of the pages.');
        return;
      }
      setState(() => _pages
        ..clear()
        ..add(pdfs.single));
      return;
    }
    final kept = _pages.where((page) => !_isPdf(page)).toList();
    if (kept.length + chosen.length > _maxPages) {
      _say('Upload up to $_maxPages pages at a time.');
      return;
    }
    setState(() => _pages
      ..clear()
      ..addAll([...kept, ...chosen]));
  }

  void _removePage(int index) => setState(() => _pages.removeAt(index));

  void _movePage(int index, int offset) {
    final target = index + offset;
    if (target < 0 || target >= _pages.length) return;
    setState(() => _pages.insert(target, _pages.removeAt(index)));
  }

  Future<void> _upload() async {
    if (_pages.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Choose a medical report file first.')),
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
      final record = await _service.upload(pages: List.of(_pages));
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
        Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: Text(
                'Add the whole report at once: one PDF, or a photo of each page. OCR will extract test names and values for your review.',
                style: _body14,
              ),
            ),
            const SizedBox(width: 12),
            Text('Step 1 of 2', style: _label12),
          ],
        ),
        const SizedBox(height: 24),
        InkWell(
          onTap: _busy ? null : _selectFile,
          borderRadius: BorderRadius.circular(18),
          child: Container(
            constraints: const BoxConstraints(minHeight: 210),
            padding: const EdgeInsets.all(20),
            decoration: BoxDecoration(
              color: const Color(0xFFE8F8F6),
              border: Border.all(color: AppTheme.primaryTeal, width: 2),
              borderRadius: BorderRadius.circular(18),
            ),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                Container(
                  width: 64,
                  height: 64,
                  decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(18),
                  ),
                  child: const Icon(
                    Icons.upload_rounded,
                    color: AppTheme.brandText,
                    size: 32,
                  ),
                ),
                const SizedBox(height: 8),
                Text(_pages.isEmpty ? 'Choose file or pages' : 'Add more pages',
                    style: _body14Medium),
                const SizedBox(height: 8),
                Text(
                    'One PDF, or up to $_maxPages JPG/PNG photos • 10 MB each',
                    textAlign: TextAlign.center,
                    style: _label12),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),
        if (_pages.length > 1)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Text(
                '${_pages.length} pages • uploaded together as one report, in this order',
                style: _label12.copyWith(fontWeight: FontWeight.w600)),
          ),
        for (var index = 0; index < _pages.length; index++)
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Container(
              key: ValueKey('page-$index-${_pages[index].name}'),
              constraints: const BoxConstraints(minHeight: 58),
              padding: const EdgeInsets.only(left: 14, right: 4),
              decoration: _cardDecoration(radius: 12),
              child: Row(
                children: [
                  if (_pages.length > 1)
                    Padding(
                      padding: const EdgeInsets.only(right: 10),
                      child: Text('${index + 1}', style: _body14Medium),
                    ),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(_pages[index].name,
                            style: _body14Medium,
                            overflow: TextOverflow.ellipsis),
                        Text(
                          '${(_pages[index].size / 1024 / 1024).toStringAsFixed(1)} MB  ✓',
                          style: _label12.copyWith(
                            color: const Color(0xFF16A34A),
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                    ),
                  ),
                  if (_pages.length > 1) ...[
                    IconButton(
                      tooltip: 'Move page up',
                      onPressed: _busy || index == 0
                          ? null
                          : () => _movePage(index, -1),
                      icon: const Icon(Icons.arrow_upward_rounded, size: 20),
                    ),
                    IconButton(
                      tooltip: 'Move page down',
                      onPressed: _busy || index == _pages.length - 1
                          ? null
                          : () => _movePage(index, 1),
                      icon: const Icon(Icons.arrow_downward_rounded, size: 20),
                    ),
                  ],
                  IconButton(
                    tooltip: 'Remove ${_pages[index].name}',
                    onPressed: _busy ? null : () => _removePage(index),
                    icon: const Icon(Icons.close_rounded, size: 20),
                  ),
                ],
              ),
            ),
          ),
        const SizedBox(height: 12),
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
                'Secure OCR processing',
                style: _body14Medium.copyWith(color: AppTheme.brandText),
              ),
              const SizedBox(height: 5),
              Text(
                'Your file and extracted values are stored securely in your medical record.',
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
            label: _busy ? 'Uploading securely…' : 'Continue to OCR review',
            onPressed: _busy ? null : _upload,
          ),
        ),
      ],
    );
  }
}

class ReportUploadedScreen extends StatefulWidget {
  const ReportUploadedScreen({
    super.key,
    this.record = MedicalRecord.completeBloodCount,
    this.service,
  });

  final MedicalRecord record;
  final MedicalRecordsService? service;

  @override
  State<ReportUploadedScreen> createState() => _ReportUploadedScreenState();
}

class _ReportUploadedScreenState extends State<ReportUploadedScreen> {
  late final _service = widget.service ?? MedicalRecordsService();
  Timer? _pollTimer;
  final Map<String, TextEditingController> _valueControllers = {};
  late MedicalRecord _record;
  bool _saving = false;

  MedicalRecord get record => _record;

  @override
  void initState() {
    super.initState();
    _record = widget.record;
    _syncEditors(_record);
    if (_record.status == 'PROCESSING' && _record.id.isNotEmpty) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _refresh());
    }
  }

  /// Polls one request at a time. Overlapping requests could finish out of
  /// order and put a finished report back into its processing state.
  Future<void> _refresh() async {
    try {
      final latest = await _service.get(_record.id);
      if (!mounted) return;
      _syncEditors(latest);
      setState(() => _record = latest);
      if (latest.status == 'PROCESSING') _pollAgain();
    } catch (error) {
      if (!mounted) return;
      if (MedicalRecordsService.isNotFound(error)) {
        _leaveRemovedReport();
      } else {
        // Keep polling through brief network interruptions.
        _pollAgain();
      }
    }
  }

  void _pollAgain() {
    _pollTimer = Timer(const Duration(seconds: 2), _refresh);
  }

  void _leaveRemovedReport() {
    MedicalRecordsService.markRemoved(_record.id);
    context.go('/records');
  }

  @override
  void dispose() {
    _pollTimer?.cancel();
    for (final controller in _valueControllers.values) {
      controller.dispose();
    }
    super.dispose();
  }

  void _syncEditors(MedicalRecord record) {
    for (final value in record.extractedValues) {
      if (value.isEditable) {
        _valueControllers.putIfAbsent(
          value.comparisonKey,
          () => TextEditingController(text: value.value),
        );
      }
    }
  }

  Future<void> _save() async {
    final changes = <String, String>{};
    for (final value in record.extractedValues) {
      final controller = _valueControllers[value.comparisonKey];
      final corrected = controller?.text.trim();
      if (corrected != null && corrected != value.value) {
        if (!value.acceptsCorrection(corrected)) {
          ScaffoldMessenger.of(context).showSnackBar(SnackBar(
            content: Text(value.isNumericResult
                ? 'Enter a number for ${value.name}.'
                : 'Enter the result for ${value.name} as printed.'),
          ));
          return;
        }
        changes[value.name] = corrected;
      }
    }
    if (changes.isEmpty) {
      if (mounted) context.pushReplacement('/records/details', extra: record);
      return;
    }
    setState(() => _saving = true);
    try {
      final updated = await _service.updateValues(record.id, changes);
      if (!mounted) return;
      setState(() => _record = updated);
      context.pushReplacement('/records/details', extra: updated);
    } catch (error) {
      if (!mounted) return;
      if (MedicalRecordsService.isNotFound(error)) {
        _leaveRemovedReport();
      } else {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(apiError(error))));
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return _RecordsPage(
      title: 'Review extracted values',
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
            child: record.status == 'PROCESSING'
                ? const CircularProgressIndicator(color: AppTheme.primaryTeal)
                : Icon(
                    record.isReady ? Icons.check_rounded : Icons.error_outline,
                    color: record.isReady
                        ? const Color(0xFF16A34A)
                        : const Color(0xFFB91C1C),
                    size: 40,
                  ),
          ),
        ),
        Text(
          record.status == 'PROCESSING'
              ? 'Extracting report values'
              : record.isReady
                  ? 'OCR complete'
                  : 'OCR needs another image',
          textAlign: TextAlign.center,
          style: GoogleFonts.outfit(
            color: AppTheme.textDark,
            fontSize: 24,
            fontWeight: FontWeight.w600,
          ),
        ),
        Text(
          record.status == 'PROCESSING'
              ? 'Your report is uploaded. CareLink is reading it in the background.'
              : record.isReady
                  ? 'Check the extracted report information and values before continuing.'
                  : record.errorMessage ??
                      'CareLink could not read this report.',
          textAlign: TextAlign.center,
          style: _body14,
        ),
        Align(
          child: CareLinkStatusBadge(
            label: record.isReady
                ? 'OCR ready'
                : record.status == 'FAILED'
                    ? 'OCR unavailable'
                    : 'Uploaded — OCR processing',
            backgroundColor: record.isReady
                ? const Color(0xFFECFDF5)
                : record.status == 'FAILED'
                    ? const Color(0xFFFEF2F2)
                    : const Color(0xFFFFFBEB),
            foregroundColor: record.isReady
                ? const Color(0xFF16A34A)
                : record.status == 'FAILED'
                    ? const Color(0xFFB91C1C)
                    : const Color(0xFFB45309),
          ),
        ),
        CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: record.title,
          subtitle: record.provider,
          meta: record.metadata,
        ),
        if (record.extractedValues.isNotEmpty) ...[
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Expanded(child: Text('Extracted results', style: _body14Medium)),
              Flexible(
                child: Text('${record.extractedValues.length} indicators',
                    textAlign: TextAlign.right, style: _label12),
              ),
            ],
          ),
          ...record.extractedValues.map((value) {
            final editable = value.isEditable;
            return Container(
              padding: const EdgeInsets.all(16),
              decoration: editable
                  ? BoxDecoration(
                      color: const Color(0xFFFFFBEB),
                      border: Border.all(color: const Color(0xFFF59E0B)),
                      borderRadius: BorderRadius.circular(14),
                    )
                  : _cardDecoration(),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(value.name, style: _body14Medium),
                        if (value.confidence != null) ...[
                          const SizedBox(height: 4),
                          Text('${value.confidence}% confidence',
                              style: _label12.copyWith(
                                color: value.confidence! < 80
                                    ? const Color(0xFFC2410C)
                                    : AppTheme.textMuted,
                              )),
                        ],
                        if (value.manuallyEdited)
                          Text('✓ Edited by patient',
                              style: _label12.copyWith(
                                color: AppTheme.brandText,
                                fontWeight: FontWeight.w700,
                              )),
                        if (value.referenceRange != null) ...[
                          const SizedBox(height: 4),
                          Text('Reference ${value.referenceRange}',
                              style: _label12),
                        ],
                      ],
                    ),
                  ),
                  if (editable)
                    SizedBox(
                      width: 112,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.end,
                        children: [
                          TextField(
                            controller: _valueControllers[value.comparisonKey],
                            keyboardType: value.isNumericResult
                                ? const TextInputType.numberWithOptions(
                                    decimal: true)
                                : TextInputType.text,
                            textAlign: TextAlign.right,
                            decoration: const InputDecoration(
                              isDense: true,
                              border: OutlineInputBorder(),
                            ),
                          ),
                          if (value.unit != null) ...[
                            const SizedBox(height: 4),
                            Text(value.unit!, style: _label12),
                          ],
                        ],
                      ),
                    )
                  else
                    _ResultText(value.displayValue),
                  if (value.flag != null) ...[
                    const SizedBox(width: 8),
                    _IndicatorBadge(flag: value.flag!),
                  ],
                ],
              ),
            );
          }),
        ],
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: record.isReady
              ? CareLinkPrimaryButton(
                  label: _saving
                      ? 'Saving corrections…'
                      : 'Confirm and save report',
                  onPressed: _saving ? null : _save,
                )
              : CareLinkSecondaryButton(
                  label: 'Back to medical records',
                  onPressed: () => context.go('/records'),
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
    this.service,
  });

  final MedicalRecord record;
  final MedicalRecordsService? service;
  MedicalRecordsService get _service => service ?? MedicalRecordsService();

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
        if (record.status == 'FAILED' && record.errorMessage != null) ...[
          Text(record.errorMessage!, style: _body14),
          const SizedBox(height: 12),
        ],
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
                            if (value.confidence != null)
                              Text('${value.confidence}% OCR confidence',
                                  style: _label12.copyWith(
                                    color: value.confidence! < 80
                                        ? const Color(0xFFC2410C)
                                        : AppTheme.textMuted,
                                  )),
                            if (value.manuallyEdited)
                              Text('✓ Edited by patient',
                                  style: _label12.copyWith(
                                    color: AppTheme.brandText,
                                    fontWeight: FontWeight.w700,
                                  )),
                            if (value.referenceRange != null)
                              Text('Reference: ${value.referenceRange}',
                                  style: _label12),
                          ],
                        )),
                        _ResultText(value.displayValue),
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
        if (record.isReady &&
            record.extractedValues.any((value) => value.isEditable)) ...[
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 8),
            child: CareLinkSecondaryButton(
              label: 'Review or correct values',
              onPressed: () =>
                  context.pushReplacement('/records/uploaded', extra: record),
            ),
          ),
          const SizedBox(height: 12),
        ],
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkDestructiveButton(
            label: 'Delete from CareLink',
            onPressed: () => _delete(context),
          ),
        ),
        const SizedBox(height: 12),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkSecondaryButton(
            label: 'Return to medical reports',
            onPressed: () => context.go('/records'),
          ),
        ),
      ],
    );
  }
}

class ReportComparisonSelectionScreen extends StatefulWidget {
  const ReportComparisonSelectionScreen({super.key, required this.records});

  final List<MedicalRecord> records;

  @override
  State<ReportComparisonSelectionScreen> createState() =>
      _ReportComparisonSelectionScreenState();
}

class _ReportComparisonSelectionScreenState
    extends State<ReportComparisonSelectionScreen> {
  final Set<String> _selectedIds = {};

  List<MedicalRecord> get _selected => widget.records
      .where((record) => _selectedIds.contains(record.id))
      .toList();

  bool _sharesIndicators(MedicalRecord first, MedicalRecord second) {
    final firstKeys = first.extractedValues
        .map((value) => value.comparisonKey)
        .where((key) => key.isNotEmpty)
        .toSet();
    return second.extractedValues
        .any((value) => firstKeys.contains(value.comparisonKey));
  }

  bool _canSelect(MedicalRecord record) {
    if (_selectedIds.contains(record.id)) return true;
    if (record.extractedValues.isEmpty || _selectedIds.length >= 2) {
      return false;
    }
    final selected = _selected;
    return selected.isEmpty || _sharesIndicators(selected.first, record);
  }

  void _toggle(MedicalRecord record) {
    if (!_canSelect(record)) return;
    setState(() {
      if (!_selectedIds.remove(record.id)) _selectedIds.add(record.id);
    });
  }

  @override
  Widget build(BuildContext context) {
    return _RecordsPage(
      title: 'Compare reports',
      gap: 14,
      children: [
        Text('Select two reports that share at least one extracted indicator.',
            style: _body14),
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text('${_selectedIds.length} of 2 selected',
                  style: _body14Medium.copyWith(color: AppTheme.brandText)),
              TextButton(
                onPressed: _selectedIds.isEmpty
                    ? null
                    : () => setState(_selectedIds.clear),
                child: const Text('Clear'),
              ),
            ],
          ),
        ),
        for (final record in widget.records)
          _ComparisonRecordCard(
            record: record,
            selected: _selectedIds.contains(record.id),
            enabled: _canSelect(record),
            onTap: () => _toggle(record),
          ),
        if (widget.records.length < 2)
          const _ComparisonMessage(
            color: Color(0xFFFFFBEB),
            title: 'Insufficient reports',
            message: 'Upload at least two reports before comparing values.',
          )
        else
          const _ComparisonMessage(
            color: Color(0xFFFFFBEB),
            title: 'Compatible reports only',
            message:
                'Reports without matching OCR indicators cannot be selected together.',
          ),
        CareLinkPrimaryButton(
          label: 'Compare selected reports',
          onPressed: _selectedIds.length == 2
              ? () => context.push('/records/compare/results', extra: _selected)
              : null,
        ),
      ],
    );
  }
}

class ComparisonResultsScreen extends StatelessWidget {
  const ComparisonResultsScreen({super.key, required this.records});

  final List<MedicalRecord> records;

  List<_ComparisonRow> get _rows {
    if (records.length != 2) return const [];
    final olderValues = {
      for (final value in records[1].extractedValues)
        value.comparisonKey: value,
    };
    return records[0]
        .extractedValues
        .where((value) => olderValues.containsKey(value.comparisonKey))
        .map((value) => _ComparisonRow(
            value.name, value, olderValues[value.comparisonKey]!))
        .toList();
  }

  @override
  Widget build(BuildContext context) {
    final rows = _rows;
    return _RecordsPage(
      title: 'Comparison results',
      gap: 14,
      children: [
        if (records.length == 2)
          Row(
            children: [
              Expanded(
                  child:
                      _ReportDateCard(label: 'Report A', record: records[0])),
              const SizedBox(width: 10),
              Expanded(
                  child:
                      _ReportDateCard(label: 'Report B', record: records[1])),
            ],
          ),
        if (rows.isEmpty)
          const _ComparisonMessage(
            color: Color(0xFFFEF2F2),
            title: 'No matching tests',
            message:
                'The selected reports do not share comparable OCR test names.',
          )
        else ...[
          Text('${rows.length} matching indicators', style: _body14Medium),
          for (final row in rows) _ComparisonValueCard(row: row),
        ],
        Text(
          'OCR values can contain mistakes. Compare them with the original reports and consult a qualified clinician.',
          style: _label12,
        ),
      ],
    );
  }
}

class _ComparisonRecordCard extends StatelessWidget {
  const _ComparisonRecordCard({
    required this.record,
    required this.selected,
    required this.enabled,
    required this.onTap,
  });

  final MedicalRecord record;
  final bool selected;
  final bool enabled;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => Opacity(
        opacity: enabled ? 1 : .45,
        child: InkWell(
          onTap: enabled ? onTap : null,
          borderRadius: BorderRadius.circular(16),
          child: Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: selected ? const Color(0xFFE8F8F6) : Colors.white,
              border: Border.all(
                  color:
                      selected ? AppTheme.primaryTeal : AppTheme.borderColor),
              borderRadius: BorderRadius.circular(16),
            ),
            child: Row(
              children: [
                Icon(
                  selected
                      ? Icons.check_box_rounded
                      : Icons.check_box_outline_blank_rounded,
                  color: selected ? AppTheme.primaryTeal : AppTheme.textMuted,
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(record.date, style: _label12),
                      const SizedBox(height: 4),
                      Text(record.title, style: _body14Medium),
                      const SizedBox(height: 4),
                      Text(record.provider, style: _label12),
                    ],
                  ),
                ),
                Text('${record.extractedValues.length} values',
                    style: _label12),
              ],
            ),
          ),
        ),
      );
}

class _ReportDateCard extends StatelessWidget {
  const _ReportDateCard({required this.label, required this.record});
  final String label;
  final MedicalRecord record;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: label == 'Report A'
              ? const Color(0xFFE8F8F6)
              : const Color(0xFFF5F7FA),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(label, style: _label12),
          const SizedBox(height: 8),
          Text(record.date, style: _body14Medium),
        ]),
      );
}

class _ComparisonValueCard extends StatelessWidget {
  const _ComparisonValueCard({required this.row});
  final _ComparisonRow row;

  @override
  Widget build(BuildContext context) {
    final current = row.current.numericValue;
    final previous = row.previous.numericValue;
    // Values in different units cannot be subtracted meaningfully.
    final change = current == null ||
            previous == null ||
            row.current.unit != row.previous.unit
        ? null
        : current - previous;
    final changeText = change == null
        ? '—'
        : '${change >= 0 ? '+' : ''}${change.toStringAsFixed(2)}';
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: _cardDecoration(),
      child: Row(children: [
        Expanded(child: Text(row.name, style: _body14Medium)),
        Expanded(child: Text(row.previous.displayValue, style: _label12)),
        Expanded(child: Text(row.current.displayValue, style: _body14Medium)),
        // A neutral colour: whether a change is good depends on the test and
        // the patient, which is for a clinician to judge.
        Text(changeText, style: _body14Medium),
      ]),
    );
  }
}

class _ComparisonMessage extends StatelessWidget {
  const _ComparisonMessage(
      {required this.color, required this.title, required this.message});
  final Color color;
  final String title;
  final String message;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
            color: color, borderRadius: BorderRadius.circular(16)),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(title, style: _body14Medium),
          const SizedBox(height: 6),
          Text(message, style: _label12),
        ]),
      );
}

/// A result at the row's end. Long values wrap instead of squeezing the name.
class _ResultText extends StatelessWidget {
  const _ResultText(this.text);
  final String text;

  @override
  Widget build(BuildContext context) => ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 120),
        child: Text(text, textAlign: TextAlign.right, style: _body14Medium),
      );
}

class _IndicatorBadge extends StatelessWidget {
  const _IndicatorBadge({required this.flag});
  final String flag;

  @override
  Widget build(BuildContext context) {
    final normal = flag == 'NORMAL';
    return Text(
      flag,
      style: _label12.copyWith(
        color: normal ? const Color(0xFF16A34A) : const Color(0xFFDC2626),
        fontWeight: FontWeight.w700,
      ),
    );
  }
}

class _ComparisonRow {
  const _ComparisonRow(this.name, this.current, this.previous);
  final String name;
  final ExtractedMedicalValue current;
  final ExtractedMedicalValue previous;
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
                  CareLinkAppBar(
                    title: title,
                    onBack: () => context.canPop()
                        ? context.pop()
                        : context.go('/records'),
                  ),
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
