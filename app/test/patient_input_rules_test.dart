import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/auth/domain/patient_input_rules.dart';

void main() {
  test('names allow Malaysian formats but only English letters', () {
    for (final name in [
      'Ahmad bin Ali',
      'Muthu A/L Raju',
      'Siti @ Aminah',
      "Nur 'Aisyah",
      'Mary-Ann J. Tan',
    ]) {
      expect(nameError(name), isNull, reason: name);
    }
    for (final name in ['', 'A', '12345', 'Ali2', '<script>', '陈大文', 'முத்து']) {
      expect(nameError(name), isNotNull, reason: name);
    }
  });

  test('extra spaces in a name are tidied', () {
    expect(tidyName('  Ahmad   bin  Ali '), 'Ahmad bin Ali');
  });

  test('phones allow Malaysian mobiles and landlines only', () {
    for (final phone in [
      '012-345 6789',
      '0123456789',
      '011-1234 5678',
      '+60 12-345 6789',
      '60123456789',
      '03-7788 2211',
      '+60 3-7788 2211',
      '+603-7788 2211',
      '082-123456',
    ]) {
      expect(phoneError(phone), isNull, reason: phone);
    }
    for (final phone in [
      '',
      'abcde',
      '12345',
      '012-345',
      '02-1234 5678',
      '+65 9123 4567',
      '+1 415 555 2671',
      '012-345 6789-',
    ]) {
      expect(phoneError(phone), isNotNull, reason: phone);
    }
  });

  test('ICs need the right format and a real birth date', () {
    for (final ic in ['070521-10-1234', '000229-14-5678', '991231-99-0000']) {
      expect(icError(ic), isNull, reason: ic);
    }
    for (final ic in [
      '',
      '070521101234',
      '999999-99-9999',
      '071321-10-1234',
      '070230-10-1234',
      '010229-10-1234',
    ]) {
      expect(icError(ic), isNotNull, reason: ic);
    }
  });
}
