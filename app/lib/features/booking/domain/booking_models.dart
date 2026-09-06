class DoctorOption {
  const DoctorOption({
    required this.name,
    required this.specialty,
    required this.yearsExperience,
    required this.matchPercent,
    required this.distanceKm,
    required this.fee,
    this.registrationNumber = 'MMC 58742',
  });

  final String name;
  final String specialty;
  final int yearsExperience;
  final int matchPercent;
  final double distanceKm;
  final int fee;
  final String registrationNumber;

  static const sarah = DoctorOption(
    name: 'Dr. Sarah Tan',
    specialty: 'General practitioner',
    yearsExperience: 10,
    matchPercent: 95,
    distanceKm: 1.2,
    fee: 45,
  );
}

class AppointmentDraft {
  const AppointmentDraft({
    required this.doctor,
    required this.dateLabel,
    required this.timeLabel,
    required this.reason,
    this.reference = 'CL-88421',
  });

  final DoctorOption doctor;
  final String dateLabel;
  final String timeLabel;
  final String reason;
  final String reference;

  static const sample = AppointmentDraft(
    doctor: DoctorOption.sarah,
    dateLabel: 'Thu, 13 Aug',
    timeLabel: '3:30 PM',
    reason: 'Severe headache since this morning, 7/10. No fever reported.',
  );
}
