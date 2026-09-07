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

  bool get isReady => status == 'READY';
  String get metadata => '$date • $fileType • $fileSize';

  factory MedicalRecord.fromJson(Map<String, dynamic> json) {
    final filename = json['originalFilename'] as String? ?? 'report';
    final bytes = (json['fileSize'] as num?)?.toInt() ?? 0;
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
