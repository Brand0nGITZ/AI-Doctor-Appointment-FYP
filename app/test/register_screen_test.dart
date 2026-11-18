import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/auth/data/auth_service.dart';
import 'package:patient_app/features/auth/presentation/auth_provider.dart';
import 'package:patient_app/features/auth/presentation/register_screen.dart';
import 'package:provider/provider.dart';

class _NoIdentity implements FirebaseIdentityProvider {
  @override
  bool get hasCurrentUser => false;

  @override
  Future<void> createUser(String email, String password) async {}

  @override
  Future<bool> emailVerified() async => true;

  @override
  Future<void> sendEmailVerification() async {}

  @override
  Future<void> deleteCurrentUser() async {}

  @override
  Future<String> idToken({bool forceRefresh = false}) async => 'test-token';

  @override
  Future<void> sendPasswordResetEmail(String email) async {}

  @override
  Future<void> signIn(String email, String password) async {}

  @override
  Future<void> signOut() async {}
}

/// Matches what is drawn on screen, not the screen-reader label.
Finder _visibleText(String text) => find.byWidgetPredicate((widget) =>
    widget is RichText &&
    widget.text.toPlainText(includeSemanticsLabels: false) == text);

void main() {
  testWidgets('compulsory registration fields are marked with an asterisk',
      (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(ChangeNotifierProvider(
      create: (_) => AuthProvider(
        service: AuthService(dio: Dio(), identity: _NoIdentity()),
      ),
      child: const MaterialApp(home: RegisterScreen()),
    ));

    for (final label in [
      'Full name *',
      'IC number *',
      'Phone number *',
      'Email address *',
      'Password *',
    ]) {
      expect(_visibleText(label), findsOneWidget, reason: label);
    }
    expect(_visibleText('* Required field'), findsOneWidget);
  });
}
