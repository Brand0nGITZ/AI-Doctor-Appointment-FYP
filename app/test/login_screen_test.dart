import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/auth/data/auth_service.dart';
import 'package:patient_app/features/auth/presentation/auth_provider.dart';
import 'package:patient_app/features/auth/presentation/login_screen.dart';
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

bool _passwordObscured(WidgetTester tester) => tester
    .widget<EditableText>(find.descendant(
      of: find.widgetWithText(TextFormField, '••••••••'),
      matching: find.byType(EditableText),
    ))
    .obscureText;

void main() {
  testWidgets('password visibility can be toggled', (tester) async {
    await tester.pumpWidget(ChangeNotifierProvider(
      create: (_) => AuthProvider(
        service: AuthService(dio: Dio(), identity: _NoIdentity()),
      ),
      child: const MaterialApp(home: LoginScreen()),
    ));

    expect(_passwordObscured(tester), isTrue);

    await tester.tap(find.byTooltip('Show password'));
    await tester.pump();
    expect(_passwordObscured(tester), isFalse);

    await tester.tap(find.byTooltip('Hide password'));
    await tester.pump();
    expect(_passwordObscured(tester), isTrue);
  });
}
