import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:patient_app/features/auth/data/auth_service.dart';
import 'package:patient_app/features/auth/presentation/auth_provider.dart';
import 'package:patient_app/features/auth/presentation/register_screen.dart';

class WidgetTestIdentity implements FirebaseIdentityProvider {
  @override
  bool get hasCurrentUser => false;
  @override
  Future<void> createUser(String email, String password) async {}
  @override
  Future<void> deleteCurrentUser() async {}
  @override
  Future<String> idToken({bool forceRefresh = false}) async => 'test-token';
  @override
  Future<void> signIn(String email, String password) async {}
  @override
  Future<void> sendPasswordResetEmail(String email) async {}
  @override
  Future<void> signOut() async {}
}

void main() {
  testWidgets('Registration validates empty fields before submitting',
      (tester) async {
    await tester.pumpWidget(ChangeNotifierProvider(
      create: (_) => AuthProvider(
          service: AuthService(dio: Dio(), identity: WidgetTestIdentity())),
      child: const MaterialApp(home: RegisterScreen()),
    ));
    await tester.ensureVisible(find.text('Create account'));
    await tester.tap(find.text('Create account'));
    await tester.pump();
    expect(find.text('This field is required'), findsNWidgets(5));
    expect(
        find.text('Consent is required to create an account.'), findsOneWidget);
    expect(find.text('Check your email'), findsNothing);
  });
}
