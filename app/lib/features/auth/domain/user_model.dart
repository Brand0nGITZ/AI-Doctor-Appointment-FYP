class UserModel {
  final String id;
  final String email;
  final String fullName;
  final String role;
  final String token;
  final String phone;
  final String identityNumber;

  UserModel({
    required this.id,
    required this.email,
    required this.fullName,
    required this.role,
    required this.token,
    this.phone = '',
    this.identityNumber = '',
  });

  factory UserModel.fromJson(Map<String, dynamic> json, String token) {
    return UserModel(
      id: json['userId'],
      email: json['email'] ?? '',
      fullName: json['fullName'] ?? '',
      role: json['role'] ?? 'PATIENT',
      token: token,
      phone: json['phone'] ?? '',
      identityNumber: json['identityNumber'] ?? '',
    );
  }
}
