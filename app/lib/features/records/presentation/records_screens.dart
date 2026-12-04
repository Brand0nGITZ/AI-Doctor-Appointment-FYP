import 'dart:async';

import 'package:flutter/material.dart';
import 'package:file_picker/file_picker.dart';
import 'package:go_router/go_router.dart';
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
      bottomNavigationBar: CareLinkBottomNavigation(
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
      body: SafeArea(
        bottom: false,
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: 'Medical records',
                    onBack: () =>
                        context.canPop() ? context.pop() : context.go('/home'),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _searchController,
                    onChanged: (_) => setState(() {}),
                    style: _body.copyWith(color: AppTheme.textDark),
                    decoration: InputDecoration(
                      hintText: 'Search reports, clinics, or dates',
                      hintStyle: _body.copyWith(color: AppTheme.textMuted),
                      prefixIcon: const Icon(Icons.search_rounded,
                          size: 22, color: AppTheme.textLight),
                      filled: true,
                      fillColor: AppTheme.surfaceColor,
                      contentPadding: const EdgeInsets.symmetric(
                          horizontal: 16, vertical: 14),
                      border: _pill,
                      enabledBorder: _pill,
                      focusedBorder: _pill.copyWith(
                        borderSide: const BorderSide(
                            color: AppTheme.deepTeal, width: 2),
                      ),
                    ),
                  ),
                  const SizedBox(height: 14),
                  CareLinkCard(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Text('Keep your care team informed', style: _heading),
                        const SizedBox(height: 4),
                        Text(
                          'Upload reports before appointments so doctors can review relevant history.',
                          style: _body,
                        ),
                        const SizedBox(height: 14),
                        Row(
                          children: [
                            Expanded(
                              child: _TwoLineButton(
                                label: 'Upload medical report',
                                primary: true,
                                onPressed: () async {
                                  await context.push('/records/upload');
                                  if (mounted) _load();
                                },
                              ),
                            ),
                            if (_activeRecords.length >= 2) ...[
                              const SizedBox(width: 10),
                              Expanded(
                                child: _TwoLineButton(
                                  label: 'Compare medical reports',
                                  onPressed: () => context.push(
                                    '/records/compare',
                                    extra: _activeRecords,
                                  ),
                                ),
                              ),
                            ],
                          ],
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 24),
                  Text('Recent records', style: _heading),
                  const SizedBox(height: 10),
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
                            textAlign: TextAlign.center, style: _body),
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
                        style: _body,
                      ),
                    )
                  else
                    CareLinkCard(
                      padding: EdgeInsets.zero,
                      child: Column(
                        children: [
                          for (var index = 0;
                              index < _visibleRecords.length;
                              index++) ...[
                            if (index > 0)
                              const Divider(
                                  height: 1, color: AppTheme.dividerSoft),
                            _RecordRow(
                              record: _visibleRecords[index],
                              onTap: () => context.push(
                                _visibleRecords[index].status == 'PROCESSING'
                                    ? '/records/uploaded'
                                    : '/records/details',
                                extra: _visibleRecords[index],
                              ),
                            ),
                          ],
                        ],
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

/// A short action that may wrap to two lines inside the half-width slot.
class _TwoLineButton extends StatelessWidget {
  const _TwoLineButton({
    required this.label,
    required this.onPressed,
    this.primary = false,
  });

  final String label;
  final VoidCallback onPressed;
  final bool primary;

  @override
  Widget build(BuildContext context) {
    final style = ButtonStyle(
      minimumSize: const WidgetStatePropertyAll(Size(0, 60)),
      padding: const WidgetStatePropertyAll(
          EdgeInsets.symmetric(horizontal: 10, vertical: 8)),
      textStyle: WidgetStatePropertyAll(AppType.text(
        fontSize: 15,
        fontWeight: FontWeight.w700,
        height: 19 / 15,
      )),
    );
    final text = Text(label, textAlign: TextAlign.center);
    return primary
        ? ElevatedButton(onPressed: onPressed, style: style, child: text)
        : OutlinedButton(onPressed: onPressed, style: style, child: text);
  }
}

class _RecordRow extends StatelessWidget {
  const _RecordRow({required this.record, required this.onTap});

  final MedicalRecord record;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: AppTheme.tealWash,
                borderRadius: BorderRadius.circular(12),
              ),
              child: const Icon(Icons.description_outlined,
                  color: AppTheme.deepTeal),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(record.title, style: _heading),
                  const SizedBox(height: 2),
                  Text(record.provider,
                      style: _small.copyWith(color: AppTheme.textDark)),
                  Text(record.metadata, style: _small),
                  const SizedBox(height: 8),
                  _OcrStamp(record.status),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _OcrStamp extends StatelessWidget {
  const _OcrStamp(this.status);

  final String status;

  @override
  Widget build(BuildContext context) => switch (status) {
        'READY' => const CareLinkStamp(label: 'OCR ready', large: false),
        'FAILED' => const CareLinkStamp(
            label: 'OCR unavailable', tone: StampTone.red, large: false),
        _ => const CareLinkStamp(
            label: 'Uploaded — OCR processing',
            tone: StampTone.amber,
            large: false),
      };
}

/// "Edited by patient", with a drawn tick: the reading font has no ✓ glyph.
class _EditedMark extends StatelessWidget {
  const _EditedMark();

  @override
  Widget build(BuildContext context) => Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(Icons.check_rounded, size: 16, color: AppTheme.deepTeal),
          const SizedBox(width: 4),
          Flexible(
            child: Text('Edited by patient',
                style: _small.copyWith(
                  color: AppTheme.deepTeal,
                  fontWeight: FontWeight.w700,
                )),
          ),
        ],
      );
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
      bottomBar: CareLinkPrimaryButton(
        label: _busy ? 'Uploading securely…' : 'Continue to OCR review',
        onPressed: _busy ? null : _upload,
      ),
      children: [
        Text(
          'Add the whole report at once: one PDF, or a photo of each page. OCR will extract test names and values for your review.',
          style: _body,
        ),
        const SizedBox(height: 8),
        Text('Step 1 of 2', style: _mono(14, AppTheme.textLight)),
        const SizedBox(height: 14),
        Material(
          color: AppTheme.tealWash,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(16),
            side: const BorderSide(color: AppTheme.primaryTeal, width: 1.5),
          ),
          child: InkWell(
            onTap: _busy ? null : _selectFile,
            customBorder:
                RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
            child: Padding(
              padding: EdgeInsets.symmetric(
                  horizontal: 16, vertical: _pages.isEmpty ? 36 : 20),
              child: Column(
                children: [
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                          _pages.isEmpty
                              ? Icons.upload_rounded
                              : Icons.add_rounded,
                          color: AppTheme.deepTeal),
                      const SizedBox(width: 6),
                      Flexible(
                        child: Text(
                          _pages.isEmpty
                              ? 'Choose file or pages'
                              : 'Add more pages',
                          style: _heading.copyWith(color: AppTheme.deepTeal),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 6),
                  Text(
                      'One PDF, or up to $_maxPages JPG/PNG photos • 10 MB each',
                      textAlign: TextAlign.center,
                      style: _small),
                ],
              ),
            ),
          ),
        ),
        const SizedBox(height: 14),
        if (_pages.length > 1)
          Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Text(
                '${_pages.length} pages • uploaded together as one report, in this order',
                style: _strong),
          ),
        for (var index = 0; index < _pages.length; index++)
          Padding(
            padding: const EdgeInsets.only(bottom: 10),
            child: Container(
              key: ValueKey('page-$index-${_pages[index].name}'),
              constraints: const BoxConstraints(minHeight: 60),
              padding: const EdgeInsets.only(left: 14, right: 4),
              decoration: _cardDecoration(radius: 14),
              child: Row(
                children: [
                  if (_pages.length > 1)
                    Container(
                      width: 28,
                      height: 28,
                      margin: const EdgeInsets.only(right: 10),
                      decoration: const BoxDecoration(
                        color: AppTheme.tealWash,
                        shape: BoxShape.circle,
                      ),
                      alignment: Alignment.center,
                      child: Text('${index + 1}',
                          style: _small.copyWith(
                              color: AppTheme.deepTeal,
                              fontWeight: FontWeight.w700)),
                    ),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(_pages[index].name,
                            style: _strong, overflow: TextOverflow.ellipsis),
                        Row(
                          children: [
                            Text(
                              '${(_pages[index].size / 1024 / 1024).toStringAsFixed(1)} MB',
                              style: _small.copyWith(
                                color: AppTheme.deepTeal,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            const SizedBox(width: 4),
                            const Icon(Icons.check_rounded,
                                size: 16, color: AppTheme.deepTeal),
                          ],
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
        const SizedBox(height: 4),
        CareLinkCard(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Icon(Icons.lock_outline_rounded,
                  size: 22, color: AppTheme.deepTeal),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Secure OCR processing', style: _strong),
                    const SizedBox(height: 2),
                    Text(
                      'Your file and extracted values are stored securely in your medical record.',
                      style: _small,
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 8),
        CheckboxListTile(
          value: _consentToProcess,
          onChanged: _busy
              ? null
              : (value) => setState(() => _consentToProcess = value ?? false),
          controlAffinity: ListTileControlAffinity.leading,
          contentPadding: EdgeInsets.zero,
          title: Text('I confirm this report belongs to me.', style: _strong),
          subtitle: Text(
            'I consent to CareLink processing its health information using OCR. I understand OCR may make mistakes.',
            style: _small,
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
    // OCR finishes in a few seconds, so a long gap here is most of the wait.
    _pollTimer = Timer(const Duration(seconds: 1), _refresh);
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
    final processing = record.status == 'PROCESSING';
    return _RecordsPage(
      title: 'Review extracted values',
      gap: 12,
      bottomBar: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (record.isReady) ...[
            CareLinkPrimaryButton(
              label:
                  _saving ? 'Saving corrections…' : 'Confirm and save report',
              onPressed: _saving ? null : _save,
            ),
            const SizedBox(height: 4),
            TextButton(
              onPressed: () => context.go('/records'),
              child: const Text('Back to medical records'),
            ),
          ] else
            CareLinkSecondaryButton(
              label: 'Back to medical records',
              onPressed: () => context.go('/records'),
            ),
        ],
      ),
      children: [
        CareLinkTicket(
          bandTitle: record.title,
          bandColor: record.status == 'FAILED'
              ? AppTheme.mutedBand
              : AppTheme.deepTeal,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  if (processing) ...[
                    const SizedBox.square(
                      dimension: 20,
                      child: CircularProgressIndicator(strokeWidth: 2.5),
                    ),
                    const SizedBox(width: 10),
                  ],
                  Expanded(
                    child: Text(
                      processing
                          ? 'Extracting report values'
                          : record.isReady
                              ? 'OCR complete'
                              : 'OCR needs another image',
                      style: AppType.text(
                        color: AppTheme.textDark,
                        fontSize: 20,
                        fontWeight: FontWeight.w700,
                        height: 26 / 20,
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 4),
              Text(
                processing
                    ? 'Your report is uploaded. CareLink is reading it in the background.'
                    : record.isReady
                        ? 'Check the extracted report information and values before continuing.'
                        : record.errorMessage ??
                            'CareLink could not read this report.',
                style: _body,
              ),
              const SizedBox(height: 8),
              Text('${record.provider} • ${record.metadata}', style: _small),
              const SizedBox(height: 10),
              _OcrStamp(record.status),
            ],
          ),
        ),
        if (record.extractedValues.isNotEmpty) ...[
          const SizedBox(height: 6),
          Row(
            children: [
              Expanded(child: Text('Extracted results', style: _heading)),
              Text('${record.extractedValues.length} indicators',
                  style: _mono(14, AppTheme.textLight)),
            ],
          ),
          ...record.extractedValues.map((value) {
            final editable = value.isEditable;
            final doubtful = value.confidence != null && value.confidence! < 80;
            return Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: doubtful ? AppTheme.amberWash : AppTheme.surfaceColor,
                border: Border.all(
                  color: value.manuallyEdited
                      ? AppTheme.deepTeal
                      : doubtful
                          ? const Color(0xFFE9D3A6)
                          : AppTheme.borderColor,
                  width: value.manuallyEdited ? 1.5 : 1,
                ),
                borderRadius: BorderRadius.circular(14),
              ),
              child: Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(value.name, style: _strong),
                        if (value.referenceRange != null)
                          Text('Reference ${value.referenceRange}',
                              style: _small),
                        if (value.confidence != null)
                          Text('${value.confidence}% confidence',
                              style: _mono(
                                  13,
                                  doubtful
                                      ? AppTheme.amberInk
                                      : AppTheme.textLight)),
                        if (value.manuallyEdited) const _EditedMark(),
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
                            style: _mono(17, AppTheme.textDark),
                            decoration: InputDecoration(
                              isDense: true,
                              filled: true,
                              fillColor: Colors.white,
                              contentPadding: const EdgeInsets.symmetric(
                                  horizontal: 12, vertical: 12),
                              border: _field,
                              enabledBorder: _field,
                              focusedBorder: _field.copyWith(
                                borderSide: const BorderSide(
                                    color: AppTheme.deepTeal, width: 2),
                              ),
                            ),
                          ),
                          if (value.unit != null) ...[
                            const SizedBox(height: 4),
                            Text(value.unit!, style: _small),
                          ],
                        ],
                      ),
                    )
                  else
                    _ResultText(value),
                  if (value.flag != null) ...[
                    const SizedBox(width: 8),
                    _IndicatorBadge(flag: value.flag!),
                  ],
                ],
              ),
            );
          }),
        ],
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
        Text(
          record.title,
          style: AppType.text(
            color: AppTheme.textDark,
            fontSize: 24,
            fontWeight: FontWeight.w700,
            height: 30 / 24,
          ),
        ),
        const SizedBox(height: 2),
        Text('${record.provider} • ${record.metadata}', style: _small),
        const SizedBox(height: 10),
        Align(
          alignment: Alignment.centerLeft,
          child: switch (record.status) {
            'READY' => const CareLinkStamp(label: 'Ready', large: false),
            'FAILED' => const CareLinkStamp(
                label: 'OCR unavailable', tone: StampTone.red, large: false),
            _ => const CareLinkStamp(
                label: 'Processing', tone: StampTone.amber, large: false),
          },
        ),
        const SizedBox(height: 14),
        if (record.status == 'FAILED' && record.errorMessage != null) ...[
          Text(record.errorMessage!, style: _body),
          const SizedBox(height: 12),
        ],
        if (record.extractedValues.isNotEmpty) ...[
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: AppTheme.amberWash,
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: const Color(0xFFE9D3A6)),
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Icon(Icons.warning_amber_rounded,
                    size: 22, color: AppTheme.amberInk),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    'Unverified OCR results — compare every value with the original report.',
                    style: _body.copyWith(color: AppTheme.textDark),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 14),
          CareLinkTicket(
            bandTitle: 'EXTRACTED LABORATORY VALUES',
            bodyPadding: EdgeInsets.zero,
            child: Column(
              children: [
                for (var index = 0;
                    index < record.extractedValues.length;
                    index++) ...[
                  if (index > 0)
                    const Divider(height: 1, color: AppTheme.dividerSoft),
                  _DetailValueRow(record.extractedValues[index]),
                ],
              ],
            ),
          ),
          const SizedBox(height: 16),
        ],
        if (record.isReady &&
            record.extractedValues.any((value) => value.isEditable)) ...[
          CareLinkSecondaryButton(
            label: 'Review or correct values',
            onPressed: () =>
                context.pushReplacement('/records/uploaded', extra: record),
          ),
          const SizedBox(height: 12),
        ],
        CareLinkDestructiveButton(
          label: 'Delete from CareLink',
          onPressed: () => _delete(context),
        ),
        const SizedBox(height: 8),
        TextButton(
          onPressed: () => context.go('/records'),
          child: const Text('Return to medical reports'),
        ),
      ],
    );
  }
}

class _DetailValueRow extends StatelessWidget {
  const _DetailValueRow(this.value);

  final ExtractedMedicalValue value;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.all(16),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(value.name, style: _strong),
                if (value.referenceRange != null)
                  Text('Reference: ${value.referenceRange}', style: _small),
                if (value.confidence != null)
                  Text('${value.confidence}% OCR confidence',
                      style: _small.copyWith(
                        color: value.confidence! < 80
                            ? AppTheme.amberInk
                            : AppTheme.textLight,
                      )),
                if (value.manuallyEdited) const _EditedMark(),
              ],
            ),
          ),
          _ResultText(value),
          if (value.flag != null) ...[
            const SizedBox(width: 8),
            CareLinkStamp(
              label: value.flag!,
              tone: value.flag == 'NORMAL' ? StampTone.teal : StampTone.amber,
              large: false,
            ),
          ],
        ],
      ),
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
      gap: 12,
      bottomBar: CareLinkPrimaryButton(
        label: 'Compare selected reports',
        onPressed: _selectedIds.length == 2
            ? () => context.push('/records/compare/results', extra: _selected)
            : null,
      ),
      children: [
        Text('Select two reports that share at least one extracted indicator.',
            style: _body),
        Row(
          children: [
            Expanded(
              child: Text('${_selectedIds.length} of 2 selected',
                  style: _mono(15, AppTheme.textDark)),
            ),
            TextButton(
              onPressed: _selectedIds.isEmpty
                  ? null
                  : () => setState(_selectedIds.clear),
              child: const Text('Clear'),
            ),
          ],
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
            title: 'Insufficient reports',
            message: 'Upload at least two reports before comparing values.',
          )
        else
          const _ComparisonMessage(
            title: 'Compatible reports only',
            message:
                'Reports without matching OCR indicators cannot be selected together.',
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
        // Report A is the earlier one, so "Change" reads B minus A.
        if (records.length == 2)
          Row(
            children: [
              Expanded(
                  child:
                      _ReportDateCard(label: 'Report A', record: records[1])),
              const SizedBox(width: 10),
              Expanded(
                  child: _ReportDateCard(
                      label: 'Report B', record: records[0], newer: true)),
            ],
          ),
        if (rows.isEmpty)
          const _ComparisonMessage(
            title: 'No matching tests',
            message:
                'The selected reports do not share comparable OCR test names.',
          )
        else
          CareLinkTicket(
            bandTitle: records[0].title,
            bandTrailing: Text('${rows.length} matching indicators'),
            bodyPadding: EdgeInsets.zero,
            child: Column(
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(16, 12, 16, 10),
                  child: Row(
                    children: [
                      Expanded(flex: 4, child: Text('Test', style: _tableHead)),
                      Expanded(flex: 2, child: Text('A', style: _tableHead)),
                      Expanded(flex: 2, child: Text('B', style: _tableHead)),
                      Expanded(
                        flex: 3,
                        child: Text('Change',
                            textAlign: TextAlign.right, style: _tableHead),
                      ),
                    ],
                  ),
                ),
                for (final row in rows) ...[
                  const Divider(height: 1, color: AppTheme.dividerSoft),
                  _ComparisonValueRow(row: row),
                ],
              ],
            ),
          ),
        Text(
          'OCR values can contain mistakes. Compare them with the original reports and consult a qualified clinician.',
          style: _small,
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
        child: Material(
          color: AppTheme.surfaceColor,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
            side: BorderSide(
              color: selected ? AppTheme.deepTeal : AppTheme.borderColor,
              width: selected ? 1.5 : 1,
            ),
          ),
          child: InkWell(
            onTap: enabled ? onTap : null,
            customBorder:
                RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Row(
                children: [
                  Icon(
                    selected
                        ? Icons.check_box_rounded
                        : Icons.check_box_outline_blank_rounded,
                    color: selected ? AppTheme.deepTeal : AppTheme.textMuted,
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(record.title, style: _strong),
                        Text(record.provider, style: _small),
                        Text(
                          '${record.date} · ${record.extractedValues.length} values',
                          style: _mono(13, AppTheme.textLight),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
}

class _ReportDateCard extends StatelessWidget {
  const _ReportDateCard({
    required this.label,
    required this.record,
    this.newer = false,
  });
  final String label;
  final MedicalRecord record;
  final bool newer;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: AppTheme.surfaceColor,
          border: Border.all(
            color: newer ? AppTheme.deepTeal : AppTheme.borderColor,
            width: newer ? 1.5 : 1,
          ),
          borderRadius: BorderRadius.circular(14),
        ),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(label, style: _small),
          const SizedBox(height: 4),
          Text(record.date, style: _mono(15, AppTheme.textDark)),
        ]),
      );
}

class _ComparisonValueRow extends StatelessWidget {
  const _ComparisonValueRow({required this.row});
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
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Row(children: [
        Expanded(flex: 4, child: Text(row.name, style: _strong)),
        Expanded(
            flex: 2,
            child: _ResultText(row.previous,
                size: 14, color: AppTheme.textLight, alignEnd: false)),
        Expanded(
            flex: 2,
            child: _ResultText(row.current, size: 15, alignEnd: false)),
        // A neutral colour: whether a change is good depends on the test and
        // the patient, which is for a clinician to judge.
        Expanded(
          flex: 3,
          child: Text(changeText,
              textAlign: TextAlign.right, style: _mono(15, AppTheme.textDark)),
        ),
      ]),
    );
  }
}

class _ComparisonMessage extends StatelessWidget {
  const _ComparisonMessage({required this.title, required this.message});
  final String title;
  final String message;

  @override
  Widget build(BuildContext context) => CareLinkCard(
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Icon(Icons.info_outline_rounded,
                size: 20, color: AppTheme.deepTeal),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(title, style: _strong),
                  const SizedBox(height: 2),
                  Text(message, style: _small),
                ],
              ),
            ),
          ],
        ),
      );
}

/// A result in mono with its unit small underneath, so long units such as
/// x10^9/L never split the number. Long values wrap instead of squeezing the
/// test name.
class _ResultText extends StatelessWidget {
  const _ResultText(
    this.value, {
    this.size = 18,
    this.color = AppTheme.textDark,
    this.alignEnd = true,
  });
  final ExtractedMedicalValue value;
  final double size;
  final Color color;
  final bool alignEnd;

  @override
  Widget build(BuildContext context) => ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 120),
        child: Column(
          crossAxisAlignment:
              alignEnd ? CrossAxisAlignment.end : CrossAxisAlignment.start,
          children: [
            Text(value.value,
                textAlign: alignEnd ? TextAlign.right : TextAlign.left,
                style: _mono(size, color)),
            if (value.unit != null)
              Text(value.unit!,
                  textAlign: alignEnd ? TextAlign.right : TextAlign.left,
                  style: _small.copyWith(fontSize: 13)),
          ],
        ),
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
      style: _small.copyWith(
        color: normal ? AppTheme.deepTeal : AppTheme.redInk,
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
    this.bottomBar,
  });

  final String title;
  final List<Widget> children;
  final double gap;
  final Widget? bottomBar;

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
      bottomNavigationBar:
          bottomBar == null ? null : CareLinkActionBar(child: bottomBar!),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: title,
                    onBack: () => context.canPop()
                        ? context.pop()
                        : context.go('/records'),
                  ),
                  const SizedBox(height: 8),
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

final _pill = OutlineInputBorder(
  borderRadius: BorderRadius.circular(999),
  borderSide: const BorderSide(color: AppTheme.borderColor),
);

final _field = OutlineInputBorder(
  borderRadius: BorderRadius.circular(10),
  borderSide: const BorderSide(color: AppTheme.borderColor),
);

TextStyle get _body => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );

TextStyle get _strong => AppType.text(
      color: AppTheme.textDark,
      fontSize: 15,
      fontWeight: FontWeight.w700,
      height: 20 / 15,
    );

TextStyle get _small => AppType.text(
      color: AppTheme.textLight,
      fontSize: 14,
      height: 19 / 14,
    );

TextStyle get _heading => AppType.text(
      color: AppTheme.textDark,
      fontSize: 17,
      fontWeight: FontWeight.w700,
      height: 22 / 17,
    );

TextStyle get _tableHead => _small.copyWith(fontWeight: FontWeight.w700);

TextStyle _mono(double size, Color color) =>
    AppType.mono(color: color, fontSize: size, fontWeight: FontWeight.w500);
