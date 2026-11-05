import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/services/api_client.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:patient_app/features/payments/data/payment_service.dart';
import 'package:patient_app/features/payments/domain/invoice.dart';

class PaymentHistoryScreen extends StatefulWidget {
  const PaymentHistoryScreen({super.key, this.service});

  final PaymentService? service;

  @override
  State<PaymentHistoryScreen> createState() => _PaymentHistoryScreenState();
}

class _PaymentHistoryScreenState extends State<PaymentHistoryScreen> {
  late final PaymentService _service = widget.service ?? PaymentService();
  late Future<List<Invoice>> _invoices = _service.invoices();

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<List<Invoice>>(
      future: _invoices,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const _SupportPage(
            title: 'Payment history',
            children: [Center(child: CircularProgressIndicator())],
          );
        }
        if (snapshot.hasError) {
          return _SupportPage(
            title: 'Payment history',
            children: [
              Text(apiError(snapshot.error!), style: _small()),
              CareLinkSecondaryButton(
                label: 'Try again',
                onPressed: () => setState(() {
                  _invoices = _service.invoices();
                }),
              ),
            ],
          );
        }
        final paid = snapshot.data!.where((invoice) => invoice.isPaid).toList()
          ..sort((a, b) => b.paidAt!.compareTo(a.paidAt!));
        final total =
            paid.fold<double>(0, (sum, invoice) => sum + invoice.totalAmount);
        return _SupportPage(
          title: 'Payment history',
          children: [
            _SummaryCard(
              total: total,
              count: paid.length,
              lastPaidAt: paid.isEmpty ? null : paid.first.paidAt,
            ),
            if (paid.isEmpty)
              const _EmptyHistory()
            else
              for (final month in _byMonth(paid)) _MonthGroup(month),
          ],
        );
      },
    );
  }
}

/// Splits payments, newest first, into one list per calendar month.
List<List<Invoice>> _byMonth(List<Invoice> newestFirst) {
  final months = <List<Invoice>>[];
  for (final invoice in newestFirst) {
    final previous = months.isEmpty ? null : months.last.first.paidAt!;
    if (previous?.year == invoice.paidAt!.year &&
        previous?.month == invoice.paidAt!.month) {
      months.last.add(invoice);
    } else {
      months.add([invoice]);
    }
  }
  return months;
}

class _SupportPage extends StatelessWidget {
  const _SupportPage({required this.title, required this.children});
  final String title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Scaffold(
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
                    CareLinkAppBar(title: title, onBack: () => context.pop()),
                    for (final child in children) ...[
                      const SizedBox(height: 12),
                      child,
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
        bottomNavigationBar: SafeArea(
          minimum: const EdgeInsets.fromLTRB(24, 4, 24, 12),
          child: CareLinkBottomNavigation(
            activeIndex: 3,
            onSelected: (index) {
              switch (index) {
                case 0:
                  context.go('/home');
                case 1:
                  context.go('/records');
                case 2:
                  context.go('/appointments');
                case 3:
                  context.go('/profile');
              }
            },
          ),
        ),
      );
}

class _SummaryCard extends StatelessWidget {
  const _SummaryCard({
    required this.total,
    required this.count,
    required this.lastPaidAt,
  });
  final double total;
  final int count;
  final DateTime? lastPaidAt;

  @override
  Widget build(BuildContext context) {
    final lastPaid = lastPaidAt;
    return Container(
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: AppTheme.primaryTeal,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            'Total paid',
            style: GoogleFonts.inter(color: Colors.white, fontSize: 13),
          ),
          const SizedBox(height: 4),
          Text(
            formatRinggit(total),
            style: GoogleFonts.outfit(
              color: Colors.white,
              fontSize: 32,
              fontWeight: FontWeight.w600,
            ),
          ),
          const SizedBox(height: 12),
          Text(
            '$count completed clinic ${count == 1 ? 'payment' : 'payments'}',
            style: GoogleFonts.inter(
              color: Colors.white,
              fontSize: 13,
              fontWeight: FontWeight.w600,
            ),
          ),
          if (lastPaid != null)
            Text(
              'Last payment ${formatInvoiceDate(lastPaid)}',
              style: GoogleFonts.inter(color: Colors.white, fontSize: 13),
            ),
        ],
      ),
    );
  }
}

class _EmptyHistory extends StatelessWidget {
  const _EmptyHistory();

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 36),
        child: Column(
          children: [
            const Icon(
              Icons.receipt_long_outlined,
              size: 40,
              color: AppTheme.textMuted,
            ),
            const SizedBox(height: 12),
            Text('No payments yet', style: _medium(15)),
            const SizedBox(height: 4),
            Text(
              'Bills you have paid will appear here.',
              style: _small(),
            ),
          ],
        ),
      );
}

class _MonthGroup extends StatelessWidget {
  const _MonthGroup(this.invoices);
  final List<Invoice> invoices;

  @override
  Widget build(BuildContext context) {
    final total =
        invoices.fold<double>(0, (sum, invoice) => sum + invoice.totalAmount);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Padding(
          padding: const EdgeInsets.only(top: 8, bottom: 8),
          child: Row(
            children: [
              Expanded(
                child: Text(
                  formatInvoiceMonth(invoices.first.paidAt!),
                  style: GoogleFonts.outfit(
                    color: AppTheme.textDark,
                    fontSize: 17,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
              Text(formatRinggit(total), style: _small()),
            ],
          ),
        ),
        Material(
          color: Colors.white,
          clipBehavior: Clip.antiAlias,
          shape: RoundedRectangleBorder(
            side: const BorderSide(color: AppTheme.borderColor),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Column(
            children: [
              for (var index = 0; index < invoices.length; index++) ...[
                if (index > 0)
                  const Divider(
                    height: 1,
                    indent: 70,
                    color: AppTheme.borderColor,
                  ),
                _PaymentRow(invoices[index]),
              ],
            ],
          ),
        ),
      ],
    );
  }
}

class _PaymentRow extends StatelessWidget {
  const _PaymentRow(this.invoice);
  final Invoice invoice;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: () => context.push('/payments/invoice', extra: invoice.id),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(14, 14, 8, 14),
        child: Row(
          children: [
            Container(
              width: 42,
              height: 42,
              decoration: BoxDecoration(
                color: const Color(0xFFE8F8F6),
                borderRadius: BorderRadius.circular(12),
              ),
              child: Icon(
                invoice.paymentMethod == 'COUNTER'
                    ? Icons.storefront_outlined
                    : Icons.credit_card_outlined,
                size: 21,
                color: AppTheme.brandText,
              ),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(invoice.clinicName, style: _medium(14)),
                  const SizedBox(height: 2),
                  Text(
                    '${formatInvoiceDate(invoice.paidAt!)} • ${invoice.paymentMethodLabel}',
                    style: _small(),
                  ),
                  const SizedBox(height: 2),
                  Text(invoice.invoiceNumber,
                      style: _small(AppTheme.textMuted)),
                ],
              ),
            ),
            const SizedBox(width: 8),
            Text(formatRinggit(invoice.totalAmount), style: _medium(14)),
            const Icon(
              Icons.chevron_right_rounded,
              size: 20,
              color: AppTheme.textMuted,
            ),
          ],
        ),
      ),
    );
  }
}

TextStyle _small([Color color = AppTheme.textLight, bool strong = false]) =>
    GoogleFonts.inter(
      color: color,
      fontSize: 12,
      fontWeight: strong ? FontWeight.w600 : FontWeight.w400,
      height: 1.4,
    );

TextStyle _medium(double size) => GoogleFonts.inter(
      color: AppTheme.textDark,
      fontSize: size,
      fontWeight: FontWeight.w600,
      height: 1.35,
    );
