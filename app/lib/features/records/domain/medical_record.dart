class MedicalRecord {
  const MedicalRecord({
    required this.title,
    required this.provider,
    required this.date,
    required this.fileType,
    required this.fileSize,
    required this.category,
  });

  final String title;
  final String provider;
  final String date;
  final String fileType;
  final String fileSize;
  final String category;

  String get metadata => '$date • $fileType • $fileSize';

  static const completeBloodCount = MedicalRecord(
    title: 'Complete blood count',
    provider: 'Sunrise Medical Lab',
    date: '12 Aug 2026',
    fileType: 'PDF',
    fileSize: '1.8 MB',
    category: 'Lab results',
  );
}
