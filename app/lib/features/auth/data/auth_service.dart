import 'package:dio/dio.dart';
import 'package:firebase_auth/firebase_auth.dart';
import '../domain/user_model.dart';
import '../../../core/services/api_client.dart';

abstract class FirebaseIdentityProvider {
  bool get hasCurrentUser;
  Future<void> createUser(String email, String password);
  Future<void> signIn(String email, String password);
  Future<void> sendPasswordResetEmail(String email);
  Future<String> idToken({bool forceRefresh = false});

  /// Asks Firebase again whether the patient opened the verification link.
  Future<bool> emailVerified();
  Future<void> sendEmailVerification();
  Future<void> deleteCurrentUser();
  Future<void> signOut();
}

class DefaultFirebaseIdentityProvider implements FirebaseIdentityProvider {
  DefaultFirebaseIdentityProvider([FirebaseAuth? firebaseAuth])
      : _firebaseAuth = firebaseAuth ?? FirebaseAuth.instance;

  final FirebaseAuth _firebaseAuth;

  @override
  bool get hasCurrentUser => _firebaseAuth.currentUser != null;

  @override
  Future<void> createUser(String email, String password) async {
    await _firebaseAuth.createUserWithEmailAndPassword(
        email: email.trim(), password: password);
  }

  @override
  Future<void> signIn(String email, String password) async {
    await _firebaseAuth.signInWithEmailAndPassword(
        email: email.trim(), password: password);
  }

  @override
  Future<void> sendPasswordResetEmail(String email) =>
      _firebaseAuth.sendPasswordResetEmail(email: email.trim());

  @override
  Future<String> idToken({bool forceRefresh = false}) async {
    final token = await _firebaseAuth.currentUser?.getIdToken(forceRefresh);
    if (token == null) throw StateError('No Firebase session is available.');
    return token;
  }

  @override
  Future<bool> emailVerified() async {
    await _firebaseAuth.currentUser?.reload();
    final user = _firebaseAuth.currentUser;
    if (user == null || !user.emailVerified) return false;
    // The backend reads email_verified from the ID token, which Firebase only
    // renews hourly, so fetch a new one as soon as the link has been opened.
    final claims = (await user.getIdTokenResult()).claims;
    if (claims?['email_verified'] != true) await user.getIdToken(true);
    return true;
  }

  @override
  Future<void> sendEmailVerification() async {
    await _firebaseAuth.currentUser?.sendEmailVerification();
  }

  @override
  Future<void> deleteCurrentUser() async {
    await _firebaseAuth.currentUser?.delete();
  }

  @override
  Future<void> signOut() => _firebaseAuth.signOut();
}

class AuthService {
  AuthService({Dio? dio, FirebaseIdentityProvider? identity})
      : _dio = dio ?? createApiClient(),
        _identity = identity ?? DefaultFirebaseIdentityProvider();

  final Dio _dio;
  final FirebaseIdentityProvider _identity;

  Future<UserModel> login(String email, String password) async {
    await _identity.signIn(email, password);
    try {
      return await profile();
    } catch (_) {
      await _identity.signOut();
      rethrow;
    }
  }

  Future<UserModel> register(Map<String, String> details) async {
    await _identity.createUser(details['email']!, details['password']!);
    final String token;
    final Map<String, dynamic> user;
    try {
      token = await _identity.idToken(forceRefresh: true);
      final response =
          await _dio.post<Map<String, dynamic>>('/api/v1/auth/register',
              data: {
                'fullName': details['fullName'],
                'phone': details['phone'],
                'identityNumber': details['identityNumber'],
              },
              options: Options(headers: {'Authorization': 'Bearer $token'}));
      user = response.data!['user'] as Map<String, dynamic>;
    } catch (_) {
      await _identity.deleteCurrentUser();
      rethrow;
    }
    // The account stays even if this send fails; "Resend email" can retry.
    try {
      await _identity.sendEmailVerification();
    } catch (_) {}
    return UserModel.fromJson(user, token, emailVerified: false);
  }

  Future<UserModel?> restore() async {
    if (!_identity.hasCurrentUser) return null;
    try {
      return await profile();
    } on DioException catch (error) {
      if (error.response?.statusCode == 401 ||
          error.response?.statusCode == 404) {
        await _identity.signOut();
        return null;
      }
      rethrow;
    }
  }

  Future<UserModel> profile({Map<String, String>? changes}) async {
    final verified = await _identity.emailVerified();
    final token = await _identity.idToken();
    final response = await _dio.request<Map<String, dynamic>>('/api/v1/auth/me',
        data: changes,
        options: Options(
            method: changes == null ? 'GET' : 'PATCH',
            headers: {'Authorization': 'Bearer $token'}));
    return UserModel.fromJson(response.data!, token, emailVerified: verified);
  }

  Future<bool> emailVerified() => _identity.emailVerified();

  Future<void> resendVerificationEmail() => _identity.sendEmailVerification();

  /// "Wrong email? Start again": the backend removes the unverified sign-up,
  /// its patient profile and its Firebase login, freeing the IC number.
  Future<void> startAgain() async {
    final token = await _identity.idToken();
    await _dio.delete<void>('/api/v1/auth/me',
        options: Options(headers: {'Authorization': 'Bearer $token'}));
    await _identity.signOut();
  }

  Future<void> logout() => _identity.signOut();

  Future<void> resetPassword(String email) =>
      _identity.sendPasswordResetEmail(email);
}
