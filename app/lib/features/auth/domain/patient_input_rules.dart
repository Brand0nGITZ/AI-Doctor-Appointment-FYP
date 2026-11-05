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

String? icError(String? value) {
  final ic = (value ?? '').trim();
  if (!_ic.hasMatch(ic)) return 'Use IC format YYMMDD-SS-NNNN';
  return _hasRealBirthDate(ic) ? null : 'Check the birth date in your IC number';
}

/// 2000 is a leap year, so 29 Feb 00 counts as a real date.
bool _hasRealBirthDate(String ic) {
  final year = 2000 + int.parse(ic.substring(0, 2));
  final month = int.parse(ic.substring(2, 4));
  final day = int.parse(ic.substring(4, 6));
  final date = DateTime(year, month, day);
  return date.month == month && date.day == day;
}
