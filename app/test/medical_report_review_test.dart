import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/features/records/data/medical_records_service.dart';
import 'package:patient_app/features/records/domain/medical_record.dart';
import 'package:patient_app/features/records/presentation/records_screens.dart';

const _record = MedicalRecord(
  id: 'report-id',
  title: 'Full blood count',
  provider: 'Demo clinic',
  date: '05 Nov 2026',
  fileType: 'PNG',
  fileSize: '100 KB',
  category: 'Lab results',
  status: 'READY',
  extractedText: 'Raw OCR text should not be displayed on details.',
  extractedValues: [
    ExtractedMedicalValue(
      name: 'Haematocrit',
      value: '39.1',
      unit: '%',
      referenceRange: '35-45',
      confidence: 72,
      flag: 'NORMAL',
    ),
    ExtractedMedicalValue(
      name: 'Platelets',
      value: '274',
      confidence: 97,
      flag: 'NORMAL',
    ),
  ],
);

/// Answers each call from a queue, so a test decides when and in what order
/// server responses arrive.
class _FakeRecordsService extends MedicalRecordsService {
  _FakeRecordsService() : super(dio: Dio(), tokenProvider: () async => 'token');

  final gets = <Completer<MedicalRecord>>[];
  final lists = <Completer<List<MedicalRecord>>>[];
  Map<String, String>? savedValues;
  MedicalRecord? savedRecord;
  Object? saveError;

  @override
  Future<MedicalRecord> get(String id) {
    gets.add(Completer());
    return gets.last.future;
  }

  @override
  Future<List<MedicalRecord>> list() {
    lists.add(Completer());
    return lists.last.future;
  }

  @override
  Future<MedicalRecord> updateValues(
      String id, Map<String, String> values) async {
    savedValues = values;
    if (saveError != null) throw saveError!;
    return savedRecord!;
  }
}

MedicalRecord _report(
  String id, {
  String status = 'READY',
  List<ExtractedMedicalValue> values = const [],
}) =>
    MedicalRecord(
      id: id,
      title: 'Report $id',
      provider: 'Demo clinic',
      date: '05 Nov 2026',
      fileType: 'PNG',
      fileSize: '100 KB',
      category: 'Lab results',
      status: status,
      extractedValues: values,
    );

DioException _notFound() {
  final request = RequestOptions(path: '/api/v1/records/gone');
  return DioException(
    requestOptions: request,
    response: Response(requestOptions: request, statusCode: 404),
    type: DioExceptionType.badResponse,
  );
}

GoRouter _router(Widget page) => GoRouter(initialLocation: '/page', routes: [
      GoRoute(path: '/page', builder: (context, state) => page),
      GoRoute(
        path: '/records',
        builder: (context, state) =>
            const Scaffold(body: Text('Medical records page')),
      ),
      GoRoute(
        path: '/records/details',
        builder: (context, state) => MedicalReportDetailsScreen(
            record: state.extra! as MedicalRecord,
            service: _FakeRecordsService()),
      ),
      GoRoute(
        path: '/records/uploaded',
        builder: (context, state) =>
            const Scaffold(body: Text('Report under review')),
      ),
    ]);

void main() {
  testWidgets('polling sends one request at a time and stops when ready',
      (tester) async {
    final service = _FakeRecordsService();
    await tester.pumpWidget(MaterialApp.router(
      routerConfig: _router(ReportUploadedScreen(
          record: _report('polled', status: 'PROCESSING'), service: service)),
    ));
    await tester.pump();
    expect(service.gets, hasLength(1));

    // A slow request must not be overlapped by the next poll.
    await tester.pump(const Duration(seconds: 10));
    expect(service.gets, hasLength(1));

    service.gets.last.complete(_report('polled', status: 'PROCESSING'));
    await tester.pump();
    await tester.pump(const Duration(seconds: 2));
    expect(service.gets, hasLength(2));

    service.gets.last.complete(_report('polled'));
    await tester.pump();
    expect(find.text('OCR complete'), findsOneWidget);
    await tester.pump(const Duration(seconds: 10));
    expect(service.gets, hasLength(2));
  });

  testWidgets('a report deleted while polling leaves without an error',
      (tester) async {
    final service = _FakeRecordsService();
    await tester.pumpWidget(MaterialApp.router(
      routerConfig: _router(ReportUploadedScreen(
          record: _report('gone-poll', status: 'PROCESSING'),
          service: service)),
    ));
    await tester.pump();

    service.gets.last.completeError(_notFound());
    await tester.pumpAndSettle();

    expect(find.text('Medical records page'), findsOneWidget);
    expect(find.byType(SnackBar), findsNothing);
    expect(MedicalRecordsService.isRemoved('gone-poll'), isTrue);
  });

  testWidgets('a correction is saved and shown as edited by the patient',
      (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    const lowConfidence = ExtractedMedicalValue(
      name: 'Total cholesterol',
      value: '5.82',
      unit: 'mmol/L',
      referenceRange: '<5.20',
      confidence: 61,
      flag: 'HIGH',
    );
    const corrected = ExtractedMedicalValue(
      name: 'Total cholesterol',
      value: '4.82',
      unit: 'mmol/L',
      referenceRange: '<5.20',
      confidence: 61,
      flag: 'NORMAL',
      manuallyEdited: true,
    );
    final service = _FakeRecordsService()
      ..savedRecord = _report('edited', values: const [corrected]);
    await tester.pumpWidget(MaterialApp.router(
      routerConfig: _router(ReportUploadedScreen(
          record: _report('edited', values: const [lowConfidence]),
          service: service)),
    ));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), 'abc');
    await tester.tap(find.text('Confirm and save report'));
    await tester.pump();
    expect(find.text('Enter a number for Total cholesterol.'), findsOneWidget);
    expect(service.savedValues, isNull);

    await tester.enterText(find.byType(TextField), '4.82');
    await tester.tap(find.text('Confirm and save report'));
    await tester.pumpAndSettle();

    expect(service.savedValues, {'Total cholesterol': '4.82'});
    expect(find.text('Report details'), findsOneWidget);
    expect(find.text('✓ Edited by patient'), findsOneWidget);
    expect(find.text('NORMAL'), findsOneWidget);
    expect(find.text('Review or correct values'), findsOneWidget);
  });

  testWidgets('edited values stay editable; other confident values do not',
      (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(MaterialApp(
      home: ReportUploadedScreen(
        record: _report('mixed', values: const [
          ExtractedMedicalValue(
              name: 'Edited high confidence',
              value: '1.0',
              confidence: 95,
              manuallyEdited: true),
          ExtractedMedicalValue(
              name: 'Exactly eighty', value: '2.0', confidence: 80),
          ExtractedMedicalValue(name: 'No score', value: '3.0'),
          ExtractedMedicalValue(
              name: 'Hep. Bs Ag', value: 'Non-Reactive', confidence: 40),
        ]),
      ),
    ));
    await tester.pumpAndSettle();

    expect(find.byType(TextField), findsNWidgets(2));
    final keyboard = tester
        .widgetList<TextField>(find.byType(TextField))
        .map((field) => field.keyboardType);
    expect(keyboard.last, TextInputType.text);
  });

  testWidgets('long units and values fit on a phone screen', (tester) async {
    tester.view.physicalSize = const Size(360, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    const values = [
      ExtractedMedicalValue(
        name: 'estimated GFR-cr (MDRD) long laboratory name',
        value: '94',
        unit: 'ml/min/1.73m2',
        referenceRange: '>60',
        confidence: 70,
        flag: 'NORMAL',
      ),
      ExtractedMedicalValue(
        name: 'Hep. Bs Ab (Anti-HBs)',
        value: '>1000.00',
        unit: 'mlU/mL',
        confidence: 98,
        flag: 'NORMAL',
      ),
    ];
    await tester.pumpWidget(MaterialApp(
      home: ReportUploadedScreen(record: _report('wide', values: values)),
    ));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    await tester.pumpWidget(MaterialApp(
      home: MedicalReportDetailsScreen(record: _report('wide', values: values)),
    ));
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });

  testWidgets('results line up at the end of their row', (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(MaterialApp(
      home: ReportUploadedScreen(
        record: _report('aligned', values: const [
          ExtractedMedicalValue(name: 'A', value: '1', confidence: 99),
          ExtractedMedicalValue(name: 'B', value: '1000.25', confidence: 99),
        ]),
      ),
    ));
    await tester.pumpAndSettle();

    expect(tester.getTopRight(find.text('1')).dx,
        tester.getTopRight(find.text('1000.25')).dx);
    expect(tester.getTopLeft(find.text('1')).dx, greaterThan(250));
  });

  testWidgets('the list has search but no category filters', (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final service = _FakeRecordsService();
    await tester
        .pumpWidget(MaterialApp(home: MedicalRecordsScreen(service: service)));
    await tester.pump();
    service.lists.last.complete([_report('a')]);
    await tester.pump();

    expect(find.byType(TextField), findsOneWidget);
    expect(find.text('Report a'), findsOneWidget);
    for (final filter in ['All', 'Lab results', 'Imaging', 'Prescriptions']) {
      expect(find.text(filter), findsNothing);
    }
  });

  testWidgets('a slow older list response cannot restore a deleted card',
      (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final service = _FakeRecordsService();
    await tester
        .pumpWidget(MaterialApp(home: MedicalRecordsScreen(service: service)));
    await tester.pump();

    service.lists.last.complete([_report('stale'), _report('kept')]);
    await tester.pump();
    expect(find.text('Report stale'), findsOneWidget);

    // A refresh is still running when the report is deleted elsewhere.
    MedicalRecordsService.revision.value++;
    await tester.pump();
    final older = service.lists.last;
    MedicalRecordsService.markRemoved('stale');
    await tester.pump();
    expect(find.text('Report stale'), findsNothing,
        reason: 'the card goes immediately, before any response arrives');

    final newer = service.lists.last;
    expect(newer, isNot(same(older)));
    newer.complete([_report('kept')]);
    await tester.pump();
    older.complete([_report('stale'), _report('kept')]);
    await tester.pump();

    expect(find.text('Report stale'), findsNothing);
    expect(find.text('Report kept'), findsOneWidget);
    expect(find.textContaining('not found'), findsNothing);
  });

  testWidgets('the list keeps refreshing while a report is processing',
      (tester) async {
    final service = _FakeRecordsService();
    await tester
        .pumpWidget(MaterialApp(home: MedicalRecordsScreen(service: service)));
    await tester.pump();
    service.lists.last.complete([_report('busy', status: 'PROCESSING')]);
    await tester.pump();

    await tester.pump(const Duration(seconds: 3));
    expect(service.lists, hasLength(2));

    service.lists.last.complete([_report('busy')]);
    await tester.pump();
    await tester.pump(const Duration(seconds: 10));
    expect(service.lists, hasLength(2));
  });

  testWidgets('compatible reports stay selectable for comparison',
      (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    const glucose = ExtractedMedicalValue(name: 'Glucose', value: '5.6');
    const urea = ExtractedMedicalValue(name: 'Urea', value: '4.2');
    await tester.pumpWidget(MaterialApp(
      home: ReportComparisonSelectionScreen(records: [
        _report('a', values: const [glucose]),
        _report('b', values: const [glucose]),
        _report('c', values: const [glucose, urea]),
        _report('d', values: const [urea]),
      ]),
    ));
    await tester.pumpAndSettle();
    double opacity(String id) => tester
        .widget<Opacity>(find
            .ancestor(
                of: find.text('Report $id'), matching: find.byType(Opacity))
            .first)
        .opacity;

    await tester.tap(find.text('Report a'));
    await tester.pump();

    expect(opacity('b'), 1);
    expect(opacity('c'), 1);
    expect(opacity('d'), lessThan(1));
    expect(find.text('1 of 2 selected'), findsOneWidget);
  });

  testWidgets('only low-confidence OCR values are editable', (tester) async {
    tester.view.physicalSize = const Size(390, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    await tester.pumpWidget(
        const MaterialApp(home: ReportUploadedScreen(record: _record)));
    await tester.pumpAndSettle();

    expect(find.byType(TextField), findsOneWidget);
    expect(find.text('72% confidence'), findsOneWidget);
    expect(find.text('What happens next'), findsNothing);
  });

  testWidgets('details hide raw OCR and return to medical records',
      (tester) async {
    final router = GoRouter(initialLocation: '/details', routes: [
      GoRoute(
        path: '/details',
        builder: (context, state) =>
            const MedicalReportDetailsScreen(record: _record),
      ),
      GoRoute(
        path: '/records',
        builder: (context, state) =>
            const Scaffold(body: Text('Medical records page')),
      ),
    ]);
    addTearDown(router.dispose);

    await tester.pumpWidget(MaterialApp.router(routerConfig: router));
    await tester.pumpAndSettle();

    expect(find.text('EXTRACTED REPORT TEXT'), findsNothing);
    expect(find.text('Raw OCR text should not be displayed on details.'),
        findsNothing);
    expect(find.text('Return to medical reports'), findsOneWidget);

    await tester.ensureVisible(find.text('Return to medical reports'));
    await tester.tap(find.text('Return to medical reports'));
    await tester.pumpAndSettle();
    expect(find.text('Medical records page'), findsOneWidget);
  });
}
