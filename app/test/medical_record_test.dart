import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';

void main() {
  test('parses structured laboratory values returned by OCR', () {
    final record = MedicalRecord.fromJson({
      'id': 'report-1',
      'title': 'Blood test',
      'provider': 'Demo Laboratory',
      'reportDate': '2026-09-07',
      'originalFilename': 'blood-test.png',
      'fileSize': 2048,
      'category': 'Lab results',
      'status': 'READY',
      'extractedData':
          '{"schemaVersion":1,"values":[{"name":"Haemoglobin","value":"10.5","unit":"g/dL","referenceRange":"12.0-16.0","flag":"LOW"}]}',
    });

    expect(record.extractedValues, hasLength(1));
    expect(record.extractedValues.single.name, 'Haemoglobin');
    expect(record.extractedValues.single.value, '10.5');
    expect(record.extractedValues.single.flag, 'LOW');
  });

  test('keeps older raw OCR records compatible', () {
    final record = MedicalRecord.fromJson({
      'id': 'old-report',
      'originalFilename': 'old.pdf',
      'extractedData': '{"pages":[]}',
    });

    expect(record.extractedValues, isEmpty);
  });
}
