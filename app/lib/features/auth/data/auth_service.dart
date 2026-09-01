import '../domain/user_model.dart';
import '../../../core/services/secure_storage_service.dart';

class AuthService {
  final SecureStorageService _storageService = SecureStorageService();

  Future<UserModel> login(String email, String password) async {
    // Simulate network delay to the backend
    await Future.delayed(const Duration(seconds: 2));

    // Hardcoded check for FYP presentation
    if (email == 'test@carelink.com' && password == 'password123') {
      final mockResponse = {
        'userId': 'p-983274',
        'email': email,
        'fullName': 'Brandon Yap',
        'role': 'PATIENT'
      };

      const token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.mockToken12345";

      // Save the token securely on the device
      await _storageService.saveToken(token);

      return UserModel.fromJson(mockResponse, token);
    } else {
      throw Exception('Invalid email or password.');
    }
  }

  Future<void> logout() async {
    await _storageService.deleteToken();
  }
}
