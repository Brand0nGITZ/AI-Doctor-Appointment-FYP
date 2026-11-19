import 'dart:async';
import 'dart:typed_data';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter_pdfview/flutter_pdfview.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/payments/data/payment_service.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';
import 'package:url_launcher/url_launcher.dart';

class InvoiceDetailsScreen extends StatefulWidget {
  const InvoiceDetailsScreen(
      {super.key, required this.invoiceId, this.service});

  final String invoiceId;
  final PaymentService? service;

  @override
  State<InvoiceDetailsScreen> createState() => _InvoiceDetailsScreenState();
}

class _InvoiceDetailsScreenState extends State<InvoiceDetailsScreen> {
  late final PaymentService _service = widget.service ?? PaymentService();
  late Future<Invoice> _invoice = _service.invoice(widget.invoiceId);
  bool _starting = false;
  bool _requestingReport = false;

  /// CLI-142: one request per visit, with no way to cancel it, so confirm.
  Future<void> _requestReport(Invoice invoice) async {
    final doctor = doctorDisplayName(invoice.doctorName);
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Request medical report?'),
        content: Text('Ask $doctor to write your medical report? '
            'They have 7 days.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Send request'),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;
    setState(() => _requestingReport = true);
    try {
      final updated = await _service.requestMedicalReport(invoice.id);
      if (!mounted) return;
      // A block body: an arrow here would hand setState the Future, which it refuses.
      setState(() {
        _invoice = Future.value(updated);
      });
      _showMessage('Request sent to $doctor.');
    } catch (error) {
      if (mounted) _showMessage(apiError(error));
    } finally {
      if (mounted) setState(() => _requestingReport = false);
    }
  }

  Future<void> _pay(Invoice invoice) async {
    setState(() => _starting = true);
    try {
      final checkoutUrl = await _service.startCheckout(invoice.id);
      // Stripe's hosted page opens in an in-app browser tab; card details
      // are entered on Stripe, never in this app.
      final opened =
          await launchUrl(checkoutUrl, mode: LaunchMode.inAppBrowserView);
      if (!mounted) return;
      if (!opened) {
        _showMessage('Could not open the payment page.');
        return;
      }
      await context.push('/payments/confirm?invoice=${invoice.id}');
      if (mounted) {
        setState(() {
          _invoice = _service.invoice(invoice.id);
        });
      }
    } catch (error) {
      if (mounted) _showMessage(apiError(error));
    } finally {
      if (mounted) setState(() => _starting = false);
    }
  }

  /// What a paid bill without a medical report shows (CLI-142).
  List<Widget> _medicalReportRequest(Invoice invoice) {
    final phone = invoice.clinicPhone ?? 'the clinic';
    final due = invoice.medicalReportDueAt;
    if (invoice.medicalReportRequestedAt != null && due != null) {
      return [
        invoice.medicalReportOverdue(DateTime.now())
            ? Text(
                "Your doctor hasn't written the report by "
                '${formatInvoiceDate(due)}. Please contact the clinic at $phone.',
                style: _small.copyWith(color: AppTheme.redInk),
              )
            : Text(
                'Report requested on '
                '${formatInvoiceDate(invoice.medicalReportRequestedAt!)} · '
                'due by ${formatInvoiceDate(due)}. '
                'The insurance claim unlocks once the report is written.',
                style: _small,
              ),
      ];
    }
    if (!invoice.insuranceClaimable) return const [];
    if (!invoice.treatingDoctorActive) {
      return [
        Text('Please contact the clinic for this report ($phone).',
            style: _small),
      ];
    }
    return [
      CareLinkSecondaryButton(
        label:
            _requestingReport ? 'Sending request…' : 'Request medical report',
        onPressed: _requestingReport ? null : () => _requestReport(invoice),
      ),
      Text(
        'The medical report and the insurance claim unlock once your doctor '
        'writes the report.',
        style: _small,
      ),
    ];
  }

  void _showMessage(String message) => ScaffoldMessenger.of(context)
      .showSnackBar(SnackBar(content: Text(message)));

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<Invoice>(
      future: _invoice,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const _PaymentPage(
            title: 'Invoice details',
            children: [
              Padding(
                padding: EdgeInsets.only(top: 48),
                child: Center(child: CircularProgressIndicator()),
              ),
            ],
          );
        }
        if (snapshot.hasError) {
          return _PaymentPage(
            title: 'Invoice details',
            children: [Text(apiError(snapshot.error!), style: _body)],
          );
        }
        final invoice = snapshot.data!;
        return _PaymentPage(
          title: 'Invoice details',
          gap: 14,
          children: [
            CareLinkTicket(
              bandTitle: 'Invoice ${invoice.invoiceNumber}',
              stub: invoice.isPaid
                  ? Text(
                      '${invoice.paymentMethodLabel} on ${formatInvoiceDate(invoice.paidAt!)}.',
                    )
                  : Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        const SizedBox(height: 4),
                        CareLinkPrimaryButton(
                          label: 'Pay ${formatRinggit(invoice.totalAmount)}',
                          icon: Icons.credit_card_rounded,
                          loading: _starting,
                          onPressed: _starting ? null : () => _pay(invoice),
                        ),
                        const SizedBox(height: 10),
                        Text(
                          'Pay securely by card on Stripe. '
                          'Test mode: no real money is charged. '
                          'You can also pay at the clinic counter.',
                          style: _small,
                        ),
                      ],
                    ),
              child: _ChargeBreakdown(invoice),
            ),
            if (invoice.isPaid && !invoice.medicalReportReady)
              ..._medicalReportRequest(invoice),
            if (invoice.isPaid && invoice.medicalReportReady) ...[
              CareLinkSecondaryButton(
                label: 'View medical report',
                onPressed: () =>
                    context.push('/payments/invoice/report', extra: invoice),
              ),
              if (invoice.insuranceClaimable) ...[
                CareLinkSecondaryButton(
                  label: 'View insurance claim',
                  onPressed: () =>
                      context.push('/payments/invoice/claim', extra: invoice),
                ),
                Text(InvoiceDocument.insuranceClaim.note!, style: _small),
              ],
            ],
            // Shown greyed out so the patient knows why there is no claim.
            if (invoice.isPaid && !invoice.insuranceClaimable) ...[
              const CareLinkSecondaryButton(
                  label: 'View insurance claim', onPressed: null),
              Text('Insurance claims are for bills of RM 100 or more.',
                  style: _small),
            ],
          ],
        );
      },
    );
  }
}

/// The two PDFs a paid invoice unlocks once the doctor has written the
/// medical report. Not every patient claims insurance, so the report is
/// also available on its own.
enum InvoiceDocument {
  medicalReport('Medical report', 'medical-report', null),
  insuranceClaim('Insurance claim', 'insurance-claim',
      'Sample claim for demonstration. It is not sent to any insurer.');

  const InvoiceDocument(this.title, this.filePrefix, this.note);

  final String title;
  final String filePrefix;
  final String? note;

  Future<Uint8List> fetch(PaymentService service, String invoiceId) =>
      this == medicalReport
          ? service.medicalReport(invoiceId)
          : service.insuranceClaim(invoiceId);
}

/// Opens an invoice's PDF inside the app. Saving a copy is the patient's
/// choice.
class InvoiceDocumentScreen extends StatefulWidget {
  const InvoiceDocumentScreen({
    super.key,
    required this.invoice,
    required this.document,
    this.service,
  });

  final Invoice invoice;
  final InvoiceDocument document;
  final PaymentService? service;

  @override
  State<InvoiceDocumentScreen> createState() => _InvoiceDocumentScreenState();
}

class _InvoiceDocumentScreenState extends State<InvoiceDocumentScreen> {
  late final PaymentService _service = widget.service ?? PaymentService();
  late Future<Uint8List> _pdf = _load();
  bool _saving = false;

  Future<Uint8List> _load() =>
      widget.document.fetch(_service, widget.invoice.id);

  Future<void> _saveCopy(Uint8List bytes) async {
    final document = widget.document;
    setState(() => _saving = true);
    try {
      final saved = await FilePicker.saveFile(
        dialogTitle: 'Save ${document.title.toLowerCase()}',
        fileName: '${document.filePrefix}-${widget.invoice.invoiceNumber}.pdf',
        type: FileType.custom,
        allowedExtensions: const ['pdf'],
        bytes: bytes,
      );
      if (mounted && saved != null) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('${document.title} saved.')),
        );
      }
    } catch (error) {
      if (mounted) {
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(apiError(error))));
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              CareLinkAppBar(
                title: widget.document.title,
                onBack: () => context.pop(),
              ),
              const SizedBox(height: 8),
              Expanded(
                child: FutureBuilder<Uint8List>(
                  future: _pdf,
                  builder: (context, snapshot) {
                    if (snapshot.connectionState != ConnectionState.done) {
                      return const Center(child: CircularProgressIndicator());
                    }
                    if (snapshot.hasError) {
                      return Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Text(
                            apiError(snapshot.error!),
                            textAlign: TextAlign.center,
                            style: _body,
                          ),
                          const SizedBox(height: 14),
                          CareLinkSecondaryButton(
                            label: 'Try again',
                            onPressed: () => setState(() => _pdf = _load()),
                          ),
                        ],
                      );
                    }
                    final bytes = snapshot.data!;
                    return Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Expanded(
                          child: CareLinkCard(
                            padding: EdgeInsets.zero,
                            child: PDFView(
                              pdfData: bytes,
                              fitPolicy: FitPolicy.WIDTH,
                            ),
                          ),
                        ),
                        const SizedBox(height: 12),
                        CareLinkSecondaryButton(
                          label: _saving ? 'Saving...' : 'Save a copy',
                          onPressed: _saving ? null : () => _saveCopy(bytes),
                        ),
                        if (widget.document.note != null) ...[
                          const SizedBox(height: 10),
                          Text(
                            widget.document.note!,
                            textAlign: TextAlign.center,
                            style: _small,
                          ),
                        ],
                      ],
                    );
                  },
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Shown while waiting for Stripe to confirm the payment to the backend.
/// The app never marks an invoice paid itself; it only reads the status.
class PaymentConfirmScreen extends StatefulWidget {
  const PaymentConfirmScreen({
    super.key,
    required this.invoiceId,
    this.cancelled = false,
    this.service,
  });

  final String invoiceId;
  final bool cancelled;
  final PaymentService? service;

  @override
  State<PaymentConfirmScreen> createState() => _PaymentConfirmScreenState();
}

class _PaymentConfirmScreenState extends State<PaymentConfirmScreen>
    with WidgetsBindingObserver {
  static const _pollEvery = Duration(seconds: 2);
  static const _giveUpAfter = Duration(seconds: 60);

  late final PaymentService _service = widget.service ?? PaymentService();
  Timer? _timer;
  DateTime _startedAt = DateTime.now();
  Invoice? _invoice;
  bool _timedOut = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _startPolling();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _timer?.cancel();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // Returning from the browser tab: check straight away.
    if (state == AppLifecycleState.resumed && !(_invoice?.isPaid ?? false)) {
      _startPolling();
    }
  }

  void _startPolling() {
    _timer?.cancel();
    _startedAt = DateTime.now();
    if (_timedOut) setState(() => _timedOut = false);
    _check();
    _timer = Timer.periodic(_pollEvery, (_) => _check());
  }

  Future<void> _check() async {
    try {
      final invoice = await _service.invoice(widget.invoiceId);
      if (!mounted) return;
      setState(() => _invoice = invoice);
      if (invoice.isPaid) {
        _timer?.cancel();
        return;
      }
    } catch (_) {
      // Keep trying until the time limit; one failed check is not fatal.
    }
    if (DateTime.now().difference(_startedAt) > _giveUpAfter) {
      _timer?.cancel();
      if (mounted) setState(() => _timedOut = true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final invoice = _invoice;
    if (invoice != null && invoice.isPaid) {
      return PaymentCompleteScreen(invoice: invoice);
    }
    final waiting = !_timedOut && !widget.cancelled;
    return _PaymentPage(
      title: 'Payment',
      gap: 16,
      bottomBar: waiting
          ? null
          : Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                CareLinkPrimaryButton(
                  label: 'Check again',
                  onPressed: _startPolling,
                ),
                const SizedBox(height: 4),
                TextButton(
                  onPressed: () => context.go('/payments'),
                  child: const Text('Back to bills'),
                ),
              ],
            ),
      children: [
        const SizedBox(height: 8),
        Center(
          child: Container(
            width: 72,
            height: 72,
            decoration: BoxDecoration(
              color: waiting ? AppTheme.tealWash : AppTheme.amberWash,
              shape: BoxShape.circle,
            ),
            alignment: Alignment.center,
            child: waiting
                ? const SizedBox.square(
                    dimension: 30,
                    child: CircularProgressIndicator(strokeWidth: 3),
                  )
                : const Icon(Icons.schedule_rounded,
                    size: 34, color: AppTheme.amberInk),
          ),
        ),
        Text(
          waiting
              ? 'Confirming payment…'
              : widget.cancelled
                  ? 'Payment not completed'
                  : 'Still waiting for confirmation',
          textAlign: TextAlign.center,
          style: _title,
        ),
        Text(
          waiting
              ? 'This usually takes a few seconds.'
              : widget.cancelled
                  ? 'You left the payment page before paying. Your bill is still unpaid.'
                  : 'We have not received confirmation from Stripe yet. '
                      'If you completed the payment, check again in a moment.',
          textAlign: TextAlign.center,
          style: _body,
        ),
        if (invoice != null)
          CareLinkTicket(
            bandTitle: invoice.clinicName,
            bandTrailing: Text(
              invoice.invoiceNumber,
              style: AppType.mono(color: Colors.white, fontSize: 14),
            ),
            child: Row(
              children: [
                Expanded(
                  child: Text(
                    '${invoice.doctorName} • ${formatInvoiceDate(invoice.visitDate)}',
                    style: _body,
                  ),
                ),
                const SizedBox(width: 12),
                Text(formatRinggit(invoice.totalAmount), style: _amount(22)),
              ],
            ),
          ),
      ],
    );
  }
}

class PaymentCompleteScreen extends StatelessWidget {
  const PaymentCompleteScreen({super.key, required this.invoice});

  final Invoice invoice;

  @override
  Widget build(BuildContext context) {
    return _PaymentPage(
      title: 'Payment complete',
      gap: 14,
      children: [
        Align(
          alignment: Alignment.centerLeft,
          child: Container(
            width: 64,
            height: 64,
            decoration: const BoxDecoration(
              color: AppTheme.tealWash,
              shape: BoxShape.circle,
            ),
            alignment: Alignment.center,
            child: const Icon(
              Icons.check_rounded,
              color: AppTheme.deepTeal,
              size: 32,
            ),
          ),
        ),
        Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Payment successful', style: _title),
            const SizedBox(height: 4),
            Text(
              '${formatRinggit(invoice.totalAmount)} was paid to ${invoice.clinicName}.',
              style: _body,
            ),
          ],
        ),
        CareLinkTicket(
          bandTitle: 'Invoice ${invoice.invoiceNumber}',
          stub: Text(
            '${formatInvoiceDate(invoice.paidAt ?? invoice.createdAt)} • ${formatRinggit(invoice.totalAmount)}',
            style: AppType.mono(
              color: AppTheme.textLight,
              fontSize: 14,
              fontWeight: FontWeight.w500,
            ),
          ),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(formatRinggit(invoice.totalAmount),
                        style: _amount(34)),
                    Text(
                      '${invoice.clinicName} • ${invoice.paymentMethodLabel}',
                      style: _body,
                    ),
                  ],
                ),
              ),
              const SizedBox(width: 12),
              _StatusStamp(invoice),
            ],
          ),
        ),
        const SizedBox(height: 4),
        CareLinkPrimaryButton(
          label: 'Back to bills',
          onPressed: () => context.go('/payments'),
        ),
        CareLinkSecondaryButton(
          label: 'Return to home',
          onPressed: () => context.go('/home'),
        ),
      ],
    );
  }
}

class _StatusStamp extends StatelessWidget {
  const _StatusStamp(this.invoice);

  final Invoice invoice;

  @override
  Widget build(BuildContext context) => invoice.isPaid
      ? const CareLinkStamp(label: 'Paid')
      : const CareLinkStamp(label: 'Unpaid', tone: StampTone.amber);
}

class _ChargeBreakdown extends StatelessWidget {
  const _ChargeBreakdown(this.invoice);

  final Invoice invoice;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    invoice.clinicName,
                    style: _body.copyWith(
                      color: AppTheme.textDark,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    'Visit ${formatInvoiceDate(invoice.visitDate)} • ${invoice.doctorName}',
                    style: _body,
                  ),
                ],
              ),
            ),
            const SizedBox(width: 12),
            _StatusStamp(invoice),
          ],
        ),
        const SizedBox(height: 14),
        Text(
          'Charge breakdown',
          style: _body.copyWith(
            color: AppTheme.textDark,
            fontWeight: FontWeight.w700,
          ),
        ),
        for (var index = 0; index < invoice.lineItems.length; index++) ...[
          if (index > 0) const Divider(height: 1, color: AppTheme.dividerSoft),
          _ChargeRow(
            invoice.lineItems[index].quantity > 1
                ? '${invoice.lineItems[index].description} × ${invoice.lineItems[index].quantity}'
                : invoice.lineItems[index].description,
            formatRinggit(invoice.lineItems[index].lineTotal),
          ),
        ],
        const Divider(height: 1, color: AppTheme.borderColor),
        const SizedBox(height: 10),
        Row(
          children: [
            Expanded(
              child: Text(
                'Total',
                style: _body.copyWith(
                  color: AppTheme.textDark,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
            Text(formatRinggit(invoice.totalAmount), style: _amount(20)),
          ],
        ),
      ],
    );
  }
}

class _ChargeRow extends StatelessWidget {
  const _ChargeRow(this.label, this.amount);

  final String label;
  final String amount;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 10),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Text(label, style: _body.copyWith(color: AppTheme.textDark)),
          ),
          const SizedBox(width: 12),
          Text(amount, style: _amount(15)),
        ],
      ),
    );
  }
}

class _PaymentPage extends StatelessWidget {
  const _PaymentPage({
    required this.title,
    required this.children,
    this.gap = 0,
    this.bottomBar,
  });

  final String title;
  final List<Widget> children;
  final double gap;
  final Widget? bottomBar;

  @override
  Widget build(BuildContext context) {
    final content = gap == 0
        ? children
        : [
            for (var index = 0; index < children.length; index++) ...[
              if (index > 0) SizedBox(height: gap),
              children[index],
            ],
          ];
    return Scaffold(
      bottomNavigationBar:
          bottomBar == null ? null : CareLinkActionBar(child: bottomBar!),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: title,
                    onBack: () => context.canPop()
                        ? context.pop()
                        : context.go('/payments'),
                  ),
                  const SizedBox(height: 8),
                  ...content,
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

/// "SIAH MENG HOH" -> "Dr Siah Meng Hoh"; names already titled stay as they are.
String doctorDisplayName(String name) {
  final trimmed = name.trim();
  if (RegExp(r'^dr\.?\s', caseSensitive: false).hasMatch(trimmed)) {
    return trimmed;
  }
  final words = trimmed == trimmed.toUpperCase()
      ? trimmed.split(RegExp(r'\s+')).map((word) =>
          word.isEmpty ? word : word[0] + word.substring(1).toLowerCase())
      : [trimmed];
  return 'Dr ${words.join(' ')}';
}

TextStyle get _title => AppType.text(
      color: AppTheme.textDark,
      fontSize: 24,
      fontWeight: FontWeight.w700,
      height: 30 / 24,
    );

TextStyle get _body => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );

TextStyle get _small => AppType.text(
      color: AppTheme.textLight,
      fontSize: 14,
      height: 19 / 14,
    );

TextStyle _amount(double size) => AppType.mono(
      color: AppTheme.textDark,
      fontSize: size,
      fontWeight: FontWeight.w600,
    );
