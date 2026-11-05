import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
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
                padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 342),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      CareLinkAppBar(title: 'Bills', onBack: _leave),
                      const SizedBox(height: 12),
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
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: unpaid.isEmpty
                ? const Color(0xFFE8F8F6)
                : const Color(0xFFFFFBEB),
            borderRadius: BorderRadius.circular(18),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'OUTSTANDING BALANCE',
                style: GoogleFonts.inter(
                  color: unpaid.isEmpty
                      ? AppTheme.brandText
                      : const Color(0xFFB45309),
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                  letterSpacing: 0.2,
                ),
              ),
              const SizedBox(height: 4),
              Text(
                formatRinggit(outstanding),
                style: GoogleFonts.outfit(
                  color: AppTheme.textDark,
                  fontSize: 28,
                  fontWeight: FontWeight.w600,
                ),
              ),
              Text(
                unpaid.isEmpty
                    ? 'You have no unpaid bills.'
                    : '${unpaid.length} unpaid ${unpaid.length == 1 ? 'bill' : 'bills'}',
                style: GoogleFonts.inter(
                  color: AppTheme.textLight,
                  fontSize: 14,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        if (unpaid.isNotEmpty) ...[
          const CareLinkSectionTitle('Unpaid bills'),
          const SizedBox(height: 8),
          for (final invoice in unpaid) ...[
            CareLinkInfoCard(
              icon: Icons.description_outlined,
              title: 'Invoice ${invoice.invoiceNumber}',
              subtitle: invoice.clinicName,
              meta:
                  '${formatInvoiceDate(invoice.visitDate)} • ${formatRinggit(invoice.totalAmount)} • Unpaid',
              onTap: () async {
                await context.push('/payments/invoice', extra: invoice.id);
                onChanged();
              },
            ),
            const SizedBox(height: 12),
          ],
        ],
        TextButton(
          onPressed: () => context.push('/payments/history'),
          child: const Text('Payment history  •  View previous payments →'),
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
            style: GoogleFonts.inter(color: AppTheme.textLight, fontSize: 14),
          ),
          const SizedBox(height: 12),
          CareLinkSecondaryButton(label: 'Try again', onPressed: onRetry),
        ],
      ),
    );
  }
}
