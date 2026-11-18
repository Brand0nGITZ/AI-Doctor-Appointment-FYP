import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:patient_app/features/auth/data/auth_service.dart';
import 'package:patient_app/features/auth/presentation/auth_provider.dart';

class FakeFirebaseIdentity implements FirebaseIdentityProvider {
  bool signedIn = false;
  bool deleted = false;
  bool verified = true;
  int verificationEmails = 0;
  String? email;
  String? password;

  @override
  bool get hasCurrentUser => signedIn;

  @override
  Future<void> createUser(String email, String password) async {
    signedIn = true;
    this.email = email;
    this.password = password;
  }

  @override
  Future<void> signIn(String email, String password) async {
    signedIn = true;
    this.email = email;
    this.password = password;
  }

  @override
  Future<void> sendPasswordResetEmail(String email) async {
    this.email = email;
  }

  @override
  Future<String> idToken({bool forceRefresh = false}) async => 'firebase-token';

  @override
  Future<bool> emailVerified() async => verified;

  @override
  Future<void> sendEmailVerification() async => verificationEmails++;

  @override
  Future<void> deleteCurrentUser() async {
    deleted = true;
    signedIn = false;
  }

  @override
  Future<void> signOut() async {
    signedIn = false;
  }
}

void main() {
  final user = {
    'userId': 'patient-id',
    'fullName': 'Saved Patient',
    'email': 'patient@example.com',
    'role': 'PATIENT',
    'phone': '0123456789',
    'identityNumber': '070521-10-1234'
  };

  test('login uses Firebase then loads backend profile with ID token',
      () async {
    final dio = Dio();
    final identity = FakeFirebaseIdentity();
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      expect(options.path, '/api/v1/auth/me');
      expect(options.headers['Authorization'], 'Bearer firebase-token');
      handler.resolve(Response(requestOptions: options, data: user));
    }));
    final profile = await AuthService(dio: dio, identity: identity)
        .login('patient@example.com', ' password ');
    expect(profile.fullName, 'Saved Patient');
    expect(identity.password, ' password ');
  });

  test('registration creates Firebase account then syncs patient data',
      () async {
    final dio = Dio();
    final identity = FakeFirebaseIdentity();
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      expect(options.path, '/api/v1/auth/register');
      expect(options.headers['Authorization'], 'Bearer firebase-token');
      expect(options.data['identityNumber'], '070521-10-1234');
      expect(options.data.containsKey('password'), isFalse);
      handler.resolve(Response(
          requestOptions: options,
          data: {'message': 'Patient account created.', 'user': user}));
    }));
    final created = await AuthService(dio: dio, identity: identity).register({
      'email': 'patient@example.com',
      'password': 'password',
      'fullName': 'Saved Patient',
      'phone': '0123456789',
      'identityNumber': '070521-10-1234'
    });
    expect(created.fullName, 'Saved Patient');
    expect(created.emailVerified, isFalse);
    expect(identity.verificationEmails, 1);
  });

  test('an unverified patient stays unverified until the link is opened',
      () async {
    final dio = Dio();
    final identity = FakeFirebaseIdentity()
      ..signedIn = true
      ..verified = false;
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      handler.resolve(Response(requestOptions: options, data: user));
    }));
    final auth =
        AuthProvider(service: AuthService(dio: dio, identity: identity));

    expect(await auth.login('patient@example.com', 'password'), isTrue);
    expect(auth.currentUser!.emailVerified, isFalse);
    await auth.refreshEmailVerified();
    expect(auth.currentUser!.emailVerified, isFalse);
    expect(auth.errorMessage, isNull);

    identity.verified = true; // the patient opened the link
    await auth.refreshEmailVerified();
    expect(auth.currentUser!.emailVerified, isTrue);
  });

  test('start again asks the backend to remove the sign-up, then signs out',
      () async {
    final dio = Dio();
    final identity = FakeFirebaseIdentity()
      ..signedIn = true
      ..verified = false;
    final calls = <String>[];
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      calls.add('${options.method} ${options.path}');
      handler.resolve(Response(
          requestOptions: options,
          data: options.method == 'GET' ? user : null));
    }));
    final auth =
        AuthProvider(service: AuthService(dio: dio, identity: identity));
    await auth.login('patient@example.com', 'password');

    expect(await auth.startAgain(), isTrue);
    expect(calls.last, 'DELETE /api/v1/auth/me');
    expect(auth.currentUser, isNull);
    expect(identity.signedIn, isFalse);
  });

  test('failed database sync removes newly created Firebase account', () async {
    final dio = Dio();
    final identity = FakeFirebaseIdentity();
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      handler.reject(DioException(requestOptions: options));
    }));
    await expectLater(
        AuthService(dio: dio, identity: identity).register({
          'email': 'patient@example.com',
          'password': 'password',
          'fullName': 'Saved Patient',
          'phone': '0123456789',
          'identityNumber': '070521-10-1234'
        }),
        throwsA(isA<DioException>()));
    expect(identity.deleted, isTrue);
  });

  test('restore uses Firebase persisted session', () async {
    final dio = Dio();
    final identity = FakeFirebaseIdentity()..signedIn = true;
    dio.interceptors.add(InterceptorsWrapper(onRequest: (options, handler) {
      handler.resolve(Response(requestOptions: options, data: user));
    }));
    expect((await AuthService(dio: dio, identity: identity).restore())?.id,
        'patient-id');
  });

  test('password recovery delegates to Firebase', () async {
    final identity = FakeFirebaseIdentity();
    await AuthService(dio: Dio(), identity: identity)
        .resetPassword(' patient@example.com ');
    expect(identity.email, ' patient@example.com ');
  });

  test('unregisters push notifications before the Firebase session ends',
      () async {
    final identity = FakeFirebaseIdentity()..signedIn = true;
    var signedInWhenUnregistering = false;
    final auth = AuthProvider(
      service: AuthService(dio: Dio(), identity: identity),
      beforeLogout: () async => signedInWhenUnregistering = identity.signedIn,
    );

    await auth.logout();

    expect(signedInWhenUnregistering, isTrue);
    expect(identity.signedIn, isFalse);
  });
}
