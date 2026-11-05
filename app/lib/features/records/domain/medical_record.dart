import 'dart:convert';

class ExtractedMedicalValue {
  const ExtractedMedicalValue({
    required this.name,
    required this.value,
    this.unit,
    this.referenceRange,
    this.flag,
    this.confidence,
    this.manuallyEdited = false,
  });

  final String name;
  final String value;
  final String? unit;
  final String? referenceRange;
  final String? flag;
  final int? confidence;
  final bool manuallyEdited;

  static final _numericResult = RegExp(r'^[<>]?\d+(?:\.\d+)?$');
  static final _textResult = RegExp(r'^[A-Za-z][A-Za-z .-]{0,39}$');

  String get displayValue => '$value${unit == null ? '' : ' $unit'}';

  /// Only low-confidence OCR results can be corrected, and a patient can
  /// revisit a correction they already made.
  bool get isEditable => (confidence ?? 100) < 80 || manuallyEdited;
  bool get isNumericResult => _numericResult.hasMatch(value);
  bool acceptsCorrection(String corrected) =>
      (isNumericResult ? _numericResult : _textResult).hasMatch(corrected);
  String get comparisonKey =>
      name.toLowerCase().replaceAll(RegExp(r'[^a-z0-9]'), '');
  double? get numericValue =>
      double.tryParse(value.replaceAll(RegExp(r'[^0-9.\-]'), ''));

  factory ExtractedMedicalValue.fromJson(Map<String, dynamic> json) =>
      ExtractedMedicalValue(
        name: json['name'] as String? ?? 'Result',
        value: json['value'] as String? ?? '',
        unit: json['unit'] as String?,
        referenceRange: json['referenceRange'] as String?,
        flag: json['flag'] as String?,
        confidence: (json['confidence'] as num?)?.round(),
        manuallyEdited: json['manuallyEdited'] as bool? ?? false,
      );
}

class MedicalRecord {
  const MedicalRecord({
    required this.id,
    required this.title,
    required this.provider,
    required this.date,
    required this.fileType,
    required this.fileSize,
    required this.category,
    required this.status,
    this.extractedText,
    this.errorMessage,
    this.extractedValues = const [],
  });

  final String id;
  final String title;
  final String provider;
  final String date;
  final String fileType;
  final String fileSize;
  final String category;
  final String status;
  final String? extractedText;
  final String? errorMessage;
  final List<ExtractedMedicalValue> extractedValues;

  bool get isReady => status == 'READY';
  String get metadata => '$date • $fileType • $fileSize';

  factory MedicalRecord.fromJson(Map<String, dynamic> json) {
    final filename = json['originalFilename'] as String? ?? 'report';
    final bytes = (json['fileSize'] as num?)?.toInt() ?? 0;
    final extractedValues = <ExtractedMedicalValue>[];
    final extractedData = json['extractedData'] as String?;
    if (extractedData != null && extractedData.isNotEmpty) {
      try {
        final structured = jsonDecode(extractedData) as Map<String, dynamic>;
        extractedValues.addAll(
            (structured['values'] as List<dynamic>? ?? const [])
                .whereType<Map<String, dynamic>>()
                .map(ExtractedMedicalValue.fromJson));
      } catch (_) {
        // Older records can contain raw OCR JSON without structured values.
      }
    }
    return MedicalRecord(
      id: json['id'] as String? ?? '',
      title: json['title'] as String? ?? filename,
      provider: json['provider'] as String? ?? 'Unknown provider',
      date: _displayDate(json['reportDate'] as String? ?? ''),
      fileType: filename.split('.').last.toUpperCase(),
      fileSize: _displaySize(bytes),
      category: json['category'] as String? ?? 'Other',
      status: json['status'] as String? ?? 'PROCESSING',
      extractedText: json['extractedText'] as String?,
      errorMessage: json['errorMessage'] as String?,
      extractedValues: extractedValues,
    );
  }

  static String _displayDate(String value) {
    final parsed = DateTime.tryParse(value);
    if (parsed == null) return value;
    const months = [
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
    return '${parsed.day.toString().padLeft(2, '0')} ${months[parsed.month - 1]} ${parsed.year}';
  }

  static String _displaySize(int bytes) => bytes >= 1024 * 1024
      ? '${(bytes / 1024 / 1024).toStringAsFixed(1)} MB'
      : '${(bytes / 1024).ceil()} KB';

  static const completeBloodCount = MedicalRecord(
    id: '',
    title: 'Complete blood count',
    provider: 'Sunrise Medical Lab',
    date: '12 Aug 2026',
    fileType: 'PDF',
    fileSize: '1.8 MB',
    category: 'Lab results',
    status: 'READY',
    extractedText: 'No live OCR result is available for this preview.',
  );
}
