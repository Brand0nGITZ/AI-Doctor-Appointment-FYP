import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/payments/data/payment_service.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';

class PaymentScreen extends StatefulWidget {
  const PaymentScreen({super.key, this.service});

  final PaymentService? service;

  @override
  State<PaymentScreen> createState() => _PaymentScreenState();
}

class _PaymentScreenState extends State<PaymentScreen> {
  late final PaymentService _service = widget.service ?? PaymentService();
  late Future<List<Invoice>> _invoices = _service.invoices();

  void _reload() {
    setState(() {
      _invoices = _service.invoices();
    });
  }

  /// Stripe returns through a deep link, so nothing may be behind this screen.
  void _leave() =>
      Navigator.of(context).canPop() ? context.pop() : context.go('/home');

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: Navigator.of(context).canPop(),
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _leave();
      },
      child: Scaffold(
        body: SafeArea(
          child: Align(
            alignment: Alignment.topCenter,
            child: RefreshIndicator(
              onRefresh: () async {
                _reload();
                await _invoices.catchError((_) => <Invoice>[]);
              },
              child: SingleChildScrollView(
                physics: const AlwaysScrollableScrollPhysics(),
                padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 390),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      CareLinkAppBar(title: 'Bills', onBack: _leave),
                      const SizedBox(height: 8),
                      FutureBuilder<List<Invoice>>(
                        future: _invoices,
                        builder: (context, snapshot) {
                          if (snapshot.connectionState !=
                              ConnectionState.done) {
                            return const Padding(
                              padding: EdgeInsets.only(top: 48),
                              child: Center(child: CircularProgressIndicator()),
                            );
                          }
                          if (snapshot.hasError) {
                            return _ErrorState(
                              message: apiError(snapshot.error!),
                              onRetry: _reload,
                            );
                          }
                          return _InvoiceList(
                            invoices: snapshot.data!,
                            onChanged: _reload,
                          );
                        },
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _InvoiceList extends StatelessWidget {
  const _InvoiceList({required this.invoices, required this.onChanged});

  final List<Invoice> invoices;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) {
    final unpaid = invoices.where((invoice) => !invoice.isPaid).toList();
    final outstanding =
        unpaid.fold<double>(0, (sum, invoice) => sum + invoice.totalAmount);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        CareLinkTicket(
          bandTitle: 'OUTSTANDING BALANCE',
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                formatRinggit(outstanding),
                style: AppType.mono(
                  color: AppTheme.textDark,
                  fontSize: 40,
                  fontWeight: FontWeight.w600,
                  height: 1.2,
                ),
              ),
              Text(
                unpaid.isEmpty
                    ? 'You have no unpaid bills.'
                    : '${unpaid.length} unpaid ${unpaid.length == 1 ? 'bill' : 'bills'}',
                style: _body,
              ),
            ],
          ),
        ),
        const SizedBox(height: 24),
        if (unpaid.isNotEmpty) ...[
          Text('Unpaid bills', style: _heading),
          const SizedBox(height: 10),
          for (final invoice in unpaid) ...[
            CareLinkCard(
              onTap: () async {
                await context.push('/payments/invoice', extra: invoice.id);
                onChanged();
              },
              child: Row(
                children: [
                  Container(
                    width: 48,
                    height: 48,
                    decoration: BoxDecoration(
                      color: AppTheme.amberWash,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const Icon(Icons.receipt_long_outlined,
                        color: AppTheme.amberInk),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Invoice ${invoice.invoiceNumber}',
                          style: _heading,
                        ),
                        Text(invoice.clinicName,
                            style: _body.copyWith(color: AppTheme.textDark)),
                        Text(
                          '${formatInvoiceDate(invoice.visitDate)} • ${formatRinggit(invoice.totalAmount)} • Unpaid',
                          style: _body,
                        ),
                      ],
                    ),
                  ),
                  const Icon(Icons.chevron_right_rounded,
                      color: AppTheme.deepTeal),
                ],
              ),
            ),
            const SizedBox(height: 12),
          ],
          const SizedBox(height: 4),
        ],
        CareLinkCard(
          onTap: () => context.push('/payments/history'),
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
          child: Row(
            children: [
              const Icon(Icons.history_rounded,
                  size: 22, color: AppTheme.deepTeal),
              const SizedBox(width: 12),
              Expanded(
                child: Text(
                  'Payment history  •  View previous payments',
                  style: AppType.text(
                    color: AppTheme.deepTeal,
                    fontSize: 15,
                    fontWeight: FontWeight.w700,
                    height: 20 / 15,
                  ),
                ),
              ),
              const Icon(Icons.chevron_right_rounded, color: AppTheme.deepTeal),
            ],
          ),
        ),
      ],
    );
  }
}

class _ErrorState extends StatelessWidget {
  const _ErrorState({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 32),
      child: Column(
        children: [
          Text(
            message,
            textAlign: TextAlign.center,
            style: _body,
          ),
          const SizedBox(height: 12),
          CareLinkSecondaryButton(label: 'Try again', onPressed: onRetry),
        ],
      ),
    );
  }
}

TextStyle get _body => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );

TextStyle get _heading => AppType.text(
      color: AppTheme.textDark,
      fontSize: 17,
      fontWeight: FontWeight.w700,
      height: 22 / 17,
    );
