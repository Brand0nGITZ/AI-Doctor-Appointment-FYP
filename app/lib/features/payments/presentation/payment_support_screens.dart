import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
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
              padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 390),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    CareLinkAppBar(title: title, onBack: () => context.pop()),
                    for (var index = 0; index < children.length; index++) ...[
                      SizedBox(height: index == 0 ? 8 : 16),
                      children[index],
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
        bottomNavigationBar: CareLinkBottomNavigation(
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
    return CareLinkTicket(
      bandTitle: 'Total paid',
      stub: lastPaid == null
          ? null
          : Text('Last payment ${formatInvoiceDate(lastPaid)}'),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            formatRinggit(total),
            style: AppType.mono(
              color: AppTheme.textDark,
              fontSize: 40,
              fontWeight: FontWeight.w600,
              height: 1.2,
            ),
          ),
          Text(
            '$count completed clinic ${count == 1 ? 'payment' : 'payments'}',
            style: _small(),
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
                  style: AppType.text(
                    color: AppTheme.textDark,
                    fontSize: 17,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              Text(formatRinggit(total),
                  style: _amount(15, AppTheme.textLight)),
            ],
          ),
        ),
        Material(
          color: AppTheme.surfaceColor,
          clipBehavior: Clip.antiAlias,
          shape: RoundedRectangleBorder(
            side: const BorderSide(color: AppTheme.borderColor),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Column(
            children: [
              for (var index = 0; index < invoices.length; index++) ...[
                if (index > 0)
                  const Divider(height: 1, color: AppTheme.dividerSoft),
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
        padding: const EdgeInsets.fromLTRB(16, 14, 8, 14),
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Invoice ${invoice.invoiceNumber}', style: _medium(16)),
                  const SizedBox(height: 2),
                  Text(
                    '${formatInvoiceDate(invoice.paidAt!)} • ${invoice.paymentMethodLabel}',
                    style: _small(),
                  ),
                  Text(invoice.clinicName, style: _small(AppTheme.textMuted)),
                ],
              ),
            ),
            const SizedBox(width: 8),
            Text(formatRinggit(invoice.totalAmount), style: _amount(15)),
            const Icon(
              Icons.chevron_right_rounded,
              size: 22,
              color: AppTheme.textMuted,
            ),
          ],
        ),
      ),
    );
  }
}

TextStyle _small([Color color = AppTheme.textLight]) => AppType.text(
      color: color,
      fontSize: 15,
      height: 20 / 15,
    );

TextStyle _medium(double size) => AppType.text(
      color: AppTheme.textDark,
      fontSize: size,
      fontWeight: FontWeight.w700,
      height: 1.3,
    );

TextStyle _amount(double size, [Color color = AppTheme.textDark]) =>
    AppType.mono(color: color, fontSize: size, fontWeight: FontWeight.w600);
