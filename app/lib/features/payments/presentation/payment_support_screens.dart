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
                onPressed: () =>
                    setState(() => _invoices = _service.invoices()),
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
            _SummaryCard(total: total, count: paid.length),
            const _Heading('Transactions'),
            if (paid.isEmpty)
              Text('No completed payments yet.', style: _small())
            else
              ...paid.map(
                (invoice) => InkWell(
                  borderRadius: BorderRadius.circular(16),
                  onTap: () =>
                      context.push('/payments/invoice', extra: invoice.id),
                  child: _PaymentCard(invoice),
                ),
              ),
          ],
        );
      },
    );
  }
}

class DigitalDocumentRequestScreen extends StatefulWidget {
  const DigitalDocumentRequestScreen({super.key});

  @override
  State<DigitalDocumentRequestScreen> createState() =>
      _DigitalDocumentRequestScreenState();
}

class _DigitalDocumentRequestScreenState
    extends State<DigitalDocumentRequestScreen> {
  final _selected = <String>{
    'Medical certificate',
    'Consultation summary',
    'Itemised receipt',
  };

  void _toggle(String title) {
    setState(() {
      _selected.contains(title)
          ? _selected.remove(title)
          : _selected.add(title);
    });
  }

  void _submit() {
    if (_selected.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Select at least one document.')),
      );
      return;
    }
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          '${_selected.length} document${_selected.length == 1 ? '' : 's'} requested.',
        ),
      ),
    );
    context.go('/records');
  }

  @override
  Widget build(BuildContext context) => _SupportPage(
        title: 'Request digital documents',
        children: [
          const _TintCard(
            text: 'Payment completed • Eligible to request',
            background: Color(0xFFECFDF5),
            color: Color(0xFF16A34A),
          ),
          const _InfoCard(
            title: '13 Aug 2026 • Dr. Sarah Tan',
            subtitle: 'Kuala Lumpur Family Clinic • Receipt RCPT-88421',
          ),
          const _Heading('Choose documents'),
          _DocumentChoice(
            title: 'Medical certificate',
            subtitle: 'Valid for 13–14 Aug 2026',
            selected: _selected.contains('Medical certificate'),
            onTap: () => _toggle('Medical certificate'),
          ),
          _DocumentChoice(
            title: 'Consultation summary',
            subtitle: 'Symptoms, assessment and advice',
            selected: _selected.contains('Consultation summary'),
            onTap: () => _toggle('Consultation summary'),
          ),
          _DocumentChoice(
            title: 'Itemised receipt',
            subtitle: 'Charges and payment details',
            selected: _selected.contains('Itemised receipt'),
            onTap: () => _toggle('Itemised receipt'),
          ),
          const _InfoCard(
            title: 'Delivery method',
            subtitle: 'CareLink app + john@example.com',
          ),
          const _TintCard(
            text:
                'Clinic-issued documents are usually approved within one business day.',
            background: Color(0xFFFFFBEB),
            color: Color(0xFFB45309),
          ),
          CareLinkPrimaryButton(
            label:
                'Request ${_selected.length} document${_selected.length == 1 ? '' : 's'}',
            onPressed: _submit,
          ),
        ],
      );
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
                  context.go('/appointments/details');
                case 3:
                  context.go('/profile');
              }
            },
          ),
        ),
      );
}

class _SummaryCard extends StatelessWidget {
  const _SummaryCard({required this.total, required this.count});
  final double total;
  final int count;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: const Color(0xFFE8F8F6),
          borderRadius: BorderRadius.circular(16),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('TOTAL PAID', style: _small(AppTheme.brandText, true)),
            const SizedBox(height: 6),
            Text(
              formatRinggit(total),
              style: GoogleFonts.outfit(
                color: AppTheme.textDark,
                fontSize: 28,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              '$count completed clinic ${count == 1 ? 'payment' : 'payments'}',
              style: _small(),
            ),
          ],
        ),
      );
}

class _Heading extends StatelessWidget {
  const _Heading(this.text);
  final String text;

  @override
  Widget build(BuildContext context) => Text(
        text,
        style: GoogleFonts.outfit(
          color: AppTheme.textDark,
          fontSize: 16,
          fontWeight: FontWeight.w600,
        ),
      );
}

class _PaymentCard extends StatelessWidget {
  const _PaymentCard(this.invoice);
  final Invoice invoice;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: _cardDecoration,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(child: Text(invoice.clinicName, style: _medium(13))),
              Text(formatRinggit(invoice.totalAmount), style: _medium(15)),
            ],
          ),
          const SizedBox(height: 6),
          Text(
            '${formatInvoiceDate(invoice.paidAt!)} • ${invoice.paymentMethodLabel} • ${invoice.invoiceNumber}',
            style: _small(AppTheme.textMuted),
          ),
          const SizedBox(height: 6),
          const CareLinkStatusBadge(
            label: 'Paid',
            backgroundColor: Color(0xFFECFDF5),
            foregroundColor: Color(0xFF16A34A),
          ),
        ],
      ),
    );
  }
}

class _DocumentChoice extends StatelessWidget {
  const _DocumentChoice({
    required this.title,
    required this.subtitle,
    required this.selected,
    required this.onTap,
  });
  final String title;
  final String subtitle;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) => InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: Container(
          height: 56,
          padding: const EdgeInsets.symmetric(horizontal: 10),
          decoration: BoxDecoration(
            color: selected ? const Color(0xFFE8F8F6) : Colors.white,
            border: Border.all(
              color: selected ? AppTheme.primaryTeal : AppTheme.borderColor,
            ),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Row(
            children: [
              Container(
                width: 20,
                height: 20,
                decoration: BoxDecoration(
                  color: selected ? AppTheme.primaryTeal : Colors.white,
                  border: Border.all(color: AppTheme.primaryTeal),
                  borderRadius: BorderRadius.circular(6),
                ),
                child: selected
                    ? const Icon(Icons.check, color: Colors.white, size: 14)
                    : null,
              ),
              const SizedBox(width: 6),
              Expanded(
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(title, style: _medium(13)),
                    Text(subtitle, style: _small(AppTheme.textMuted)),
                  ],
                ),
              ),
            ],
          ),
        ),
      );
}

class _InfoCard extends StatelessWidget {
  const _InfoCard({required this.title, required this.subtitle});
  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(14),
        decoration: _cardDecoration,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(title, style: _medium(14)),
            const SizedBox(height: 6),
            Text(subtitle, style: _small(AppTheme.textMuted)),
          ],
        ),
      );
}

class _TintCard extends StatelessWidget {
  const _TintCard({
    required this.text,
    required this.background,
    required this.color,
  });
  final String text;
  final Color background;
  final Color color;

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: background,
          borderRadius: BorderRadius.circular(16),
        ),
        child: Text(text, style: _small(color, true)),
      );
}

BoxDecoration get _cardDecoration => BoxDecoration(
      color: Colors.white,
      border: Border.all(color: AppTheme.borderColor),
      borderRadius: BorderRadius.circular(16),
    );

TextStyle _small([Color color = AppTheme.textLight, bool strong = false]) =>
    GoogleFonts.inter(
      color: color,
      fontSize: 11,
      fontWeight: strong ? FontWeight.w600 : FontWeight.w400,
      height: 1.4,
    );

TextStyle _medium(double size) => GoogleFonts.inter(
      color: AppTheme.textDark,
      fontSize: size,
      fontWeight: FontWeight.w600,
      height: 1.35,
    );
