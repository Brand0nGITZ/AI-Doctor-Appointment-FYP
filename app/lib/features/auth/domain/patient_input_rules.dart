import 'package:flutter/services.dart';

/// Patient name, phone and IC rules. The backend applies the same ones in
/// PatientInputRules.java and has the final say.
final _name = RegExp(r"^(?=(?:.*[A-Za-z]){2})[A-Za-z '\-./@]+$");
final _phone =
    RegExp(r'^(?:\+?60|0)[ -]?(?:1(?:[ -]?\d){8,9}|[3-9](?:[ -]?\d){7,8})$');
final _ic = RegExp(r'^\d{6}-\d{2}-\d{4}$');

String tidyName(String value) => value.trim().replaceAll(RegExp(' +'), ' ');

String? nameError(String? value) => _name.hasMatch(tidyName(value ?? ''))
    ? null
    : "Use at least 2 English letters. Spaces and ' - . / @ are also allowed.";

String? phoneError(String? value) => _phone.hasMatch((value ?? '').trim())
    ? null
    : 'Enter a valid Malaysian mobile or landline number.';

const minimumAge = 13;

String? icError(String? value, {DateTime? today}) {
  final ic = (value ?? '').trim();
  if (!_ic.hasMatch(ic)) return 'Use IC format YYMMDD-SS-NNNN';
  final now = today ?? DateTime.now();
  final born = birthDateFromIc(ic, now);
  if (born == null) return 'Check the birth date in your IC number';
  return _age(born, now) >= minimumAge
      ? null
      : 'You must be $minimumAge or older to sign up for CareLink';
}

/// The birth date in the IC, or null if it is not a real date. The IC gives
/// only two digits of the year, so a year after this year's two digits is the
/// 1900s (27 is 1927) and the rest the 2000s (07 is 2007).
DateTime? birthDateFromIc(String ic, DateTime today) {
  final yy = int.parse(ic.substring(0, 2));
  final year = (yy > today.year % 100 ? 1900 : 2000) + yy;
  final month = int.parse(ic.substring(2, 4));
  final day = int.parse(ic.substring(4, 6));
  final date = DateTime(year, month, day);
  return date.month == month && date.day == day ? date : null;
}

int _age(DateTime born, DateTime today) {
  final hadBirthday = today.month > born.month ||
      (today.month == born.month && today.day >= born.day);
  return today.year - born.year - (hadBirthday ? 0 : 1);
}

/// Adds the dashes of an IC number as the patient types or pastes it, so
/// 901212145678 becomes 901212-14-5678. Anything but digits is dropped.
class IcNumberFormatter extends TextInputFormatter {
  @override
  TextEditingValue formatEditUpdate(
      TextEditingValue oldValue, TextEditingValue newValue) {
    final digits = newValue.text.replaceAll(RegExp(r'\D'), '');
    final kept = digits.length > 12 ? digits.substring(0, 12) : digits;
    // Keep the cursor after the same digit it was after.
    final cursor = newValue.selection.isValid
        ? newValue.selection.extentOffset.clamp(0, newValue.text.length)
        : newValue.text.length;
    final before = newValue.text
        .substring(0, cursor)
        .replaceAll(RegExp(r'\D'), '')
        .length
        .clamp(0, kept.length);
    return TextEditingValue(
      text: formatIc(kept),
      selection: TextSelection.collapsed(
          offset: before + (before > 6 ? 1 : 0) + (before > 8 ? 1 : 0)),
    );
  }
}

/// Up to 12 digits as YYMMDD-SS-NNNN, with a dash only once a digit follows.
String formatIc(String digits) {
  final buffer = StringBuffer();
  for (var index = 0; index < digits.length; index++) {
    if (index == 6 || index == 8) buffer.write('-');
    buffer.write(digits[index]);
  }
  return buffer.toString();
}
