import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/features/home/presentation/home_screen.dart';
import 'package:patient_app/features/home/presentation/reminder_screens.dart';
import 'package:patient_app/features/medication/data/medication_service.dart';

MedicationDose _dose(
  String id,
  String name,
  String status, {
  String instruction = '1 capsule',
}) =>
    MedicationDose(
      id: id,
      medicationName: name,
      instruction: instruction,
      doctorName: 'Dr. Lee',
      timeLabel: '8:00 AM',
      status: status,
      doseNumber: 3,
      totalDoses: 15,
    );

MedicationSchedule _schedule(
  List<MedicationDose> doses, {
  List<AsNeededMedicine> asNeeded = const [],
  bool enabled = true,
}) =>
    MedicationSchedule(
      doses: doses,
      asNeeded: asNeeded,
      nextDoseLabel: 'Today at 2:00 PM',
      remindersEnabled: enabled,
    );

class _FakeService extends MedicationService {
  _FakeService(this.schedule) : super(dio: Dio());

  MedicationSchedule schedule;
  final taken = <String>[];
  var snoozed = 0;
  Object? failWith;
  bool? savedReminders;

  @override
  Future<MedicationSchedule> today() async => schedule;

  @override
  Future<MedicationSchedule> markTaken(String doseId) async {
    if (failWith != null) throw failWith!;
    taken.add(doseId);
    return schedule = _schedule([_dose(doseId, 'Amoxicillin 500 mg', 'TAKEN')]);
  }

  @override
  Future<MedicationSchedule> snooze() async {
    snoozed++;
    return schedule;
  }

  @override
  Future<bool> setReminders(bool enabled) async => savedReminders = enabled;
}

Future<void> _pumpScreen(WidgetTester tester, MedicationService service) async {
  tester.view.physicalSize = const Size(1000, 2400);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(MaterialApp(
    theme: AppTheme.lightTheme,
    home: MedicineReminderScreen(service: service),
  ));
  await tester.pump();
}

void main() {
  testWidgets('a due dose is shown with its food wording and can be marked',
      (tester) async {
    final service = _FakeService(_schedule([
      _dose('d1', 'Omeprazole 20 mg', 'DUE', instruction: '1 capsule before food'),
    ]));
    await _pumpScreen(tester, service);

    expect(find.text('Time to take your medicine'), findsOneWidget);
    expect(find.text('1 capsule before food'), findsOneWidget);
    expect(find.text('8:00 AM • Dose 3 of 15'), findsOneWidget);

    await tester.tap(find.text('Mark as taken'));
    await tester.pump();

    expect(service.taken, ['d1']);
    expect(find.text('TAKEN'), findsOneWidget);
    expect(find.text('Mark as taken'), findsNothing);
  });

  testWidgets('only due doses can be marked, and missed doses say so',
      (tester) async {
    await _pumpScreen(
      tester,
      _FakeService(_schedule([
        _dose('d1', 'Amoxicillin 500 mg', 'MISSED'),
        _dose('d2', 'Metformin 500 mg', 'UPCOMING'),
      ])),
    );

    expect(find.text('MISSED'), findsOneWidget);
    expect(find.text('UPCOMING'), findsOneWidget);
    expect(find.text('Mark as taken'), findsNothing);
    expect(find.text('Snooze for 10 minutes'), findsNothing);
  });

  testWidgets('snooze confirms at the top, not with a bottom snackbar',
      (tester) async {
    final service = _FakeService(_schedule([_dose('d1', 'Amoxicillin', 'DUE')]));
    await _pumpScreen(tester, service);

    await tester.tap(find.text('Snooze for 10 minutes'));
    await tester.pump();

    expect(service.snoozed, 1);
    expect(find.text('We’ll remind you again in 10 minutes.'), findsOneWidget);
    expect(find.byType(SnackBar), findsNothing);
  });

  testWidgets('a refused change shows the server message', (tester) async {
    final service = _FakeService(_schedule([_dose('d1', 'Amoxicillin', 'DUE')]));
    service.failWith = DioException(
      requestOptions: RequestOptions(),
      response: Response(
        requestOptions: RequestOptions(),
        statusCode: 409,
        data: {'message': 'This dose has been marked as missed.'},
      ),
    );
    await _pumpScreen(tester, service);

    await tester.tap(find.text('Mark as taken'));
    await tester.pump();
    await tester.pump();

    expect(find.text('This dose has been marked as missed.'), findsOneWidget);
  });

  testWidgets('when-needed medicine is listed without a time', (tester) async {
    await _pumpScreen(
      tester,
      _FakeService(_schedule([], asNeeded: const [
        AsNeededMedicine(
          medicationName: 'Paracetamol 500 mg',
          dosage: '1 tablet when required',
          doctorName: 'Dr. Lee',
        ),
      ])),
    );

    expect(find.text('Take when needed'), findsOneWidget);
    expect(find.text('1 tablet when required'), findsOneWidget);
    expect(find.text('Mark as taken'), findsNothing);
  });

  testWidgets('reminders can be switched off', (tester) async {
    final service = _FakeService(_schedule([_dose('d1', 'Amoxicillin', 'DUE')]));
    await _pumpScreen(tester, service);

    await tester.tap(find.byType(Switch));
    await tester.pump();

    expect(service.savedReminders, isFalse);
    expect(find.text('Push notifications turned off'), findsOneWidget);
  });

  testWidgets('a patient with no course is told when reminders start',
      (tester) async {
    await _pumpScreen(
      tester,
      _FakeService(const MedicationSchedule(
        doses: [],
        asNeeded: [],
        nextDoseLabel: null,
        remindersEnabled: true,
      )),
    );

    expect(find.text('No medicine to take'), findsOneWidget);
  });

  group('Home card', () {
    Future<void> pumpCard(WidgetTester tester, MedicationService service) async {
      await tester.pumpWidget(MaterialApp.router(
        theme: AppTheme.lightTheme,
        routerConfig: GoRouter(routes: [
          GoRoute(
            path: '/',
            builder: (_, __) => Scaffold(
              body: SingleChildScrollView(
                child: TodaysMedicineCard(service: service),
              ),
            ),
          ),
          GoRoute(
            path: '/reminders/medicine',
            builder: (_, __) => MedicineReminderScreen(service: service),
          ),
        ]),
      ));
      await tester.pump();
    }

    testWidgets('stays hidden without an active course', (tester) async {
      await pumpCard(
        tester,
        _FakeService(const MedicationSchedule(
          doses: [],
          asNeeded: [],
          nextDoseLabel: null,
          remindersEnabled: true,
        )),
      );

      expect(find.text('Today’s medicine'), findsNothing);
    });

    testWidgets('shows what is due and opens the medicine screen',
        (tester) async {
      await pumpCard(
        tester,
        _FakeService(_schedule([
          _dose('d1', 'Amoxicillin 500 mg', 'DUE'),
          _dose('d2', 'Omeprazole 20 mg', 'DUE'),
        ])),
      );

      expect(find.text('2 medicines due now'), findsOneWidget);
      expect(find.text('Amoxicillin 500 mg, Omeprazole 20 mg'), findsOneWidget);

      await tester.tap(find.text('2 medicines due now'));
      await tester.pumpAndSettle();

      expect(find.text('Medicine reminder'), findsOneWidget);
    });

    testWidgets('names only the medicines in the next dose', (tester) async {
      await pumpCard(
        tester,
        _FakeService(const MedicationSchedule(
          doses: [],
          asNeeded: [
            AsNeededMedicine(
              medicationName: 'Cetirizine 10 mg',
              dosage: '1 tablet when required',
              doctorName: 'Dr. Lee',
            ),
          ],
          nextDoseLabel: 'Today at 9:00 PM',
          nextDoseMedicines: ['Cough syrup'],
          remindersEnabled: true,
        )),
      );

      expect(find.text('Next dose: Today at 9:00 PM'), findsOneWidget);
      expect(find.text('Cough syrup'), findsOneWidget);
      expect(find.textContaining('Cetirizine'), findsNothing);
    });
  });
}
