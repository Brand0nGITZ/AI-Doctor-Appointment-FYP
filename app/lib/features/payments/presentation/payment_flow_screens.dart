import 'dart:async';
import 'dart:typed_data';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:flutter_pdfview/flutter_pdfview.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/payments/data/payment_service.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';
import 'package:url_launcher/url_launcher.dart';

class InvoiceDetailsScreen extends StatefulWidget {
  const InvoiceDetailsScreen({super.key, required this.invoiceId, this.service});

  final String invoiceId;
  final PaymentService? service;

  @override
  State<InvoiceDetailsScreen> createState() => _InvoiceDetailsScreenState();
}

class _InvoiceDetailsScreenState extends State<InvoiceDetailsScreen> {
  late final PaymentService _service = widget.service ?? PaymentService();
  late Future<Invoice> _invoice = _service.invoice(widget.invoiceId);
  bool _starting = false;

  Future<void> _pay(Invoice invoice) async {
    setState(() => _starting = true);
    try {
      final checkoutUrl = await _service.startCheckout(invoice.id);
      // Stripe's hosted page opens in an in-app browser tab; card or FPX
      // details are entered on Stripe, never in this app.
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
            children: [Text(apiError(snapshot.error!), style: _body14)],
          );
        }
        final invoice = snapshot.data!;
        return _PaymentPage(
          title: 'Invoice details',
          gap: 14,
          children: [
            Align(child: _StatusBadge(invoice)),
            CareLinkInfoCard(
              icon: Icons.description_outlined,
              title: 'Invoice ${invoice.invoiceNumber}',
              subtitle: invoice.clinicName,
              meta:
                  'Visit ${formatInvoiceDate(invoice.visitDate)} • ${invoice.doctorName}',
            ),
            _ChargeBreakdown(invoice),
            if (invoice.isPaid) ...[
              Text(
                '${invoice.paymentMethodLabel} on ${formatInvoiceDate(invoice.paidAt!)}.',
                textAlign: TextAlign.center,
                style: _body14,
              ),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 8),
                child: CareLinkSecondaryButton(
                  label: 'View insurance claim',
                  onPressed: () =>
                      context.push('/payments/invoice/claim', extra: invoice),
                ),
              ),
              Text(
                'Sample claim for demonstration. It is not sent to any insurer.',
                textAlign: TextAlign.center,
                style: _label12.copyWith(color: AppTheme.textMuted),
              ),
            ] else ...[
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 8),
                child: CareLinkPrimaryButton(
                  label: 'Pay ${formatRinggit(invoice.totalAmount)}',
                  loading: _starting,
                  onPressed: _starting ? null : () => _pay(invoice),
                ),
              ),
              Text(
                'Pay securely with card or FPX online banking on Stripe. '
                'Test mode: no real money is charged. '
                'You can also pay at the clinic counter.',
                textAlign: TextAlign.center,
                style: _label12.copyWith(color: AppTheme.textMuted),
              ),
            ],
          ],
        );
      },
    );
  }
}

/// Opens the claim PDF inside the app. Saving a copy is the patient's choice.
class InsuranceClaimScreen extends StatefulWidget {
  const InsuranceClaimScreen({super.key, required this.invoice, this.service});

  final Invoice invoice;
  final PaymentService? service;

  @override
  State<InsuranceClaimScreen> createState() => _InsuranceClaimScreenState();
}

class _InsuranceClaimScreenState extends State<InsuranceClaimScreen> {
  late final PaymentService _service = widget.service ?? PaymentService();
  late Future<Uint8List> _claim = _service.insuranceClaim(widget.invoice.id);
  bool _saving = false;

  Future<void> _saveCopy(Uint8List bytes) async {
    setState(() => _saving = true);
    try {
      final saved = await FilePicker.saveFile(
        dialogTitle: 'Save insurance claim',
        fileName: 'insurance-claim-${widget.invoice.invoiceNumber}.pdf',
        type: FileType.custom,
        allowedExtensions: const ['pdf'],
        bytes: bytes,
      );
      if (mounted && saved != null) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Insurance claim saved.')),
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
          padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              CareLinkAppBar(
                title: 'Insurance claim',
                onBack: () => context.pop(),
              ),
              const SizedBox(height: 12),
              Expanded(
                child: FutureBuilder<Uint8List>(
                  future: _claim,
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
                            style: _body14,
                          ),
                          const SizedBox(height: 14),
                          CareLinkSecondaryButton(
                            label: 'Try again',
                            onPressed: () => setState(() {
                              _claim =
                                  _service.insuranceClaim(widget.invoice.id);
                            }),
                          ),
                        ],
                      );
                    }
                    final bytes = snapshot.data!;
                    return Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Expanded(
                          child: PDFView(
                            pdfData: bytes,
                            fitPolicy: FitPolicy.WIDTH,
                          ),
                        ),
                        const SizedBox(height: 12),
                        CareLinkSecondaryButton(
                          label: _saving ? 'Saving...' : 'Save a copy',
                          onPressed: _saving ? null : () => _saveCopy(bytes),
                        ),
                        const SizedBox(height: 10),
                        Text(
                          'Sample claim for demonstration. It is not sent to any insurer.',
                          textAlign: TextAlign.center,
                          style: _label12.copyWith(color: AppTheme.textMuted),
                        ),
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
      children: [
        const SizedBox(height: 24),
        if (waiting)
          const Center(child: CircularProgressIndicator())
        else
          const Icon(Icons.hourglass_empty_rounded,
              size: 48, color: Color(0xFFB45309)),
        Text(
          waiting
              ? 'Confirming payment…'
              : widget.cancelled
                  ? 'Payment not completed'
                  : 'Still waiting for confirmation',
          textAlign: TextAlign.center,
          style: GoogleFonts.outfit(
            color: AppTheme.textDark,
            fontSize: 22,
            fontWeight: FontWeight.w600,
          ),
        ),
        Text(
          waiting
              ? 'This usually takes a few seconds.'
              : widget.cancelled
                  ? 'You left the payment page before paying. Your bill is still unpaid.'
                  : 'We have not received confirmation from Stripe yet. '
                      'If you completed the payment, check again in a moment.',
          textAlign: TextAlign.center,
          style: _body14,
        ),
        if (!waiting) ...[
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 8),
            child: CareLinkPrimaryButton(
              label: 'Check again',
              onPressed: _startPolling,
            ),
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 8),
            child: CareLinkSecondaryButton(
              label: 'Back to bills',
              onPressed: () => context.go('/payments'),
            ),
          ),
        ],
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
      gap: 13,
      children: [
        Align(
          child: Container(
            width: 82,
            height: 82,
            decoration: BoxDecoration(
              color: const Color(0xFFECFDF5),
              borderRadius: BorderRadius.circular(26),
            ),
            alignment: Alignment.center,
            child: const Icon(
              Icons.check_rounded,
              color: Color(0xFF16A34A),
              size: 40,
            ),
          ),
        ),
        Text(
          'Payment successful',
          textAlign: TextAlign.center,
          style: GoogleFonts.outfit(
            color: AppTheme.textDark,
            fontSize: 24,
            fontWeight: FontWeight.w600,
          ),
        ),
        Text(
          '${formatRinggit(invoice.totalAmount)} was paid to ${invoice.clinicName}.',
          textAlign: TextAlign.center,
          style: _body14,
        ),
        Align(child: _StatusBadge(invoice)),
        CareLinkInfoCard(
          icon: Icons.receipt_long_outlined,
          title: 'Invoice ${invoice.invoiceNumber}',
          subtitle: '${invoice.clinicName} • ${invoice.paymentMethodLabel}',
          meta:
              '${formatInvoiceDate(invoice.paidAt ?? invoice.createdAt)} • ${formatRinggit(invoice.totalAmount)}',
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'Back to bills',
            onPressed: () => context.go('/payments'),
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkSecondaryButton(
            label: 'Return to home',
            onPressed: () => context.go('/home'),
          ),
        ),
      ],
    );
  }
}

class _StatusBadge extends StatelessWidget {
  const _StatusBadge(this.invoice);

  final Invoice invoice;

  @override
  Widget build(BuildContext context) => invoice.isPaid
      ? const CareLinkStatusBadge(
          label: 'Paid',
          backgroundColor: Color(0xFFE8F8F6),
          foregroundColor: AppTheme.brandText,
        )
      : const CareLinkStatusBadge(
          label: 'Unpaid',
          backgroundColor: Color(0xFFFFFBEB),
          foregroundColor: Color(0xFFB45309),
        );
}

class _ChargeBreakdown extends StatelessWidget {
  const _ChargeBreakdown(this.invoice);

  final Invoice invoice;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 18),
      decoration: _cardDecoration(),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const CareLinkSectionTitle('Charge breakdown'),
          const SizedBox(height: 10),
          for (final item in invoice.lineItems)
            _ChargeRow(
              item.quantity > 1
                  ? '${item.description} × ${item.quantity}'
                  : item.description,
              formatRinggit(item.lineTotal),
            ),
          const Divider(height: 1),
          const SizedBox(height: 12),
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Text('Total', style: _body14Medium),
              Text(
                formatRinggit(invoice.totalAmount),
                style: GoogleFonts.outfit(
                  color: AppTheme.textDark,
                  fontSize: 20,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ],
      ),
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
      padding: const EdgeInsets.symmetric(vertical: 9),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(child: Text(label, style: _body14)),
          const SizedBox(width: 12),
          Text(amount, style: _body14Medium),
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
  });

  final String title;
  final List<Widget> children;
  final double gap;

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
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 342),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                    title: title,
                    onBack: () => context.canPop()
                        ? context.pop()
                        : context.go('/payments'),
                  ),
                  const SizedBox(height: 13),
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

BoxDecoration _cardDecoration() => BoxDecoration(
      color: AppTheme.surfaceColor,
      border: Border.all(color: AppTheme.borderColor),
      borderRadius: BorderRadius.circular(16),
    );

TextStyle get _body14 => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 14,
      height: 20 / 14,
    );

TextStyle get _body14Medium => GoogleFonts.inter(
      color: AppTheme.textDark,
      fontSize: 14,
      fontWeight: FontWeight.w500,
      height: 20 / 14,
    );

TextStyle get _label12 => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 12,
      fontWeight: FontWeight.w500,
      height: 16 / 12,
      letterSpacing: 0.2,
    );
