import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import '../../../core/services/api_client.dart';
import '../data/auth_service.dart';
import '../domain/user_model.dart';

class AuthProvider extends ChangeNotifier {
  AuthProvider({AuthService? service, Future<void> Function()? beforeLogout})
      : _service = service ?? AuthService(),
        _beforeLogout = beforeLogout;
  final AuthService _service;

  /// Runs while the Firebase session still exists, e.g. to unregister this
  /// phone from push notifications.
  final Future<void> Function()? _beforeLogout;
  UserModel? _currentUser;
  bool _isLoading = false;
  bool _restoring = true;
  String? _errorMessage;
  UserModel? get currentUser => _currentUser;
  bool get isLoading => _isLoading;
  bool get restoring => _restoring;
  String? get errorMessage => _errorMessage;

  Future<void> restore() async {
    try {
      _currentUser = await _service.restore();
    } catch (error) {
      _errorMessage = apiError(error);
    } finally {
      _restoring = false;
      notifyListeners();
    }
  }

  Future<bool> login(String email, String password) => _run(() async {
        _currentUser = await _service.login(email, password);
      });

  /// Signs the new patient in unverified; the router shows "Check your email".
  Future<bool> register(Map<String, String> details) => _run(() async {
        _currentUser = await _service.register(details);
      });

  /// Called every few seconds by "Check your email". Quiet: a failed check
  /// shows nothing and the next one tries again.
  Future<void> refreshEmailVerified() async {
    if (_isLoading || _currentUser == null || _currentUser!.emailVerified) {
      return;
    }
    try {
      if (!await _service.emailVerified()) return;
      _currentUser = await _service.profile();
      notifyListeners();
    } catch (_) {}
  }

  Future<bool> resendVerificationEmail() =>
      _run(_service.resendVerificationEmail);

  Future<bool> startAgain() => _run(() async {
        await _service.startAgain();
        _currentUser = null;
      });

  Future<bool> reloadProfile() => _run(() async {
        _currentUser = await _service.profile();
      });

  Future<bool> updateProfile(String name, String phone) => _run(() async {
        _currentUser =
            await _service.profile(changes: {'fullName': name, 'phone': phone});
      });

  Future<bool> resetPassword(String email) =>
      _run(() => _service.resetPassword(email));

  Future<bool> _run(Future<void> Function() action) async {
    if (_isLoading) return false;
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      await action();
      return true;
    } catch (error) {
      _errorMessage = apiError(error);
      if (error is DioException && error.response?.statusCode == 401) {
        _currentUser = null;
      }
      return false;
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<void> logout() async {
    try {
      await _beforeLogout?.call();
      await _service.logout();
    } catch (_) {
      _errorMessage =
          'Signed out on this device. Server sign-out could not be confirmed.';
    } finally {
      _currentUser = null;
      notifyListeners();
    }
  }
}
