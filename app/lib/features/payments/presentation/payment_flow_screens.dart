import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';

class InvoiceDetailsScreen extends StatelessWidget {
  const InvoiceDetailsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return _PaymentPage(
      title: 'Invoice details',
      gap: 14,
      children: [
        const Align(
          child: CareLinkStatusBadge(
            label: 'Due today',
            backgroundColor: Color(0xFFFFFBEB),
            foregroundColor: Color(0xFFB45309),
          ),
        ),
        const CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: 'Invoice INV-88421',
          subtitle: 'Kuala Lumpur Family Clinic',
          meta: 'Issued 13 Aug 2026 • Patient John Doe',
        ),
        Container(
          constraints: const BoxConstraints(minHeight: 264),
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 18),
          decoration: _cardDecoration(),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const CareLinkSectionTitle('Charge breakdown'),
              const SizedBox(height: 10),
              const _ChargeRow('Consultation', 'RM 45.00'),
              const _ChargeRow('Medication', 'RM 35.00'),
              const _ChargeRow('Service tax', 'RM 5.50'),
              const Divider(height: 1),
              const SizedBox(height: 12),
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Text('Total', style: _body14Medium),
                  Text(
                    'RM 85.50',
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
        ),
        Container(
          constraints: const BoxConstraints(minHeight: 88),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 13),
          decoration: BoxDecoration(
            color: const Color(0xFFFFFBEB),
            borderRadius: BorderRadius.circular(14),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Documents are currently locked',
                style: _body14Medium.copyWith(color: const Color(0xFFB45309)),
              ),
              const SizedBox(height: 5),
              Text(
                'Your MC and prescription unlock automatically after payment confirmation.',
                style: _label12.copyWith(color: AppTheme.textDark),
              ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'Continue to payment',
            onPressed: () => context.push('/payments/checkout'),
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkSecondaryButton(
            label: 'Download invoice PDF',
            onPressed: () => ScaffoldMessenger.of(context).showSnackBar(
              const SnackBar(content: Text('Invoice download started.')),
            ),
          ),
        ),
      ],
    );
  }
}

class SecureCheckoutScreen extends StatefulWidget {
  const SecureCheckoutScreen({super.key});

  @override
  State<SecureCheckoutScreen> createState() => _SecureCheckoutScreenState();
}

class _SecureCheckoutScreenState extends State<SecureCheckoutScreen> {
  final _cardController = TextEditingController(text: '4242 4242 4242 4242');
  final _expiryController = TextEditingController(text: '12 / 30');
  final _cvcController = TextEditingController(text: '123');
  String _method = 'Card';

  @override
  void dispose() {
    _cardController.dispose();
    _expiryController.dispose();
    _cvcController.dispose();
    super.dispose();
  }

  void _pay() {
    if (_method != 'Card') {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('$_method sandbox is not configured yet.')),
      );
      return;
    }
    if (_cardController.text.replaceAll(' ', '').length < 16 ||
        _expiryController.text.trim().isEmpty ||
        _cvcController.text.trim().length < 3) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Enter valid Stripe test-card details.')),
      );
      return;
    }
    context.push('/payments/complete');
  }

  @override
  Widget build(BuildContext context) {
    return _PaymentPage(
      title: 'Secure checkout',
      children: [
        Container(
          constraints: const BoxConstraints(minHeight: 108),
          padding: const EdgeInsets.symmetric(vertical: 14),
          decoration: BoxDecoration(
            color: AppTheme.primaryTeal,
            borderRadius: BorderRadius.circular(18),
          ),
          child: Column(
            children: [
              Text('TOTAL DUE', style: _label12.copyWith(color: Colors.white)),
              const SizedBox(height: 4),
              Text(
                'RM 85.50',
                style: GoogleFonts.outfit(
                  color: Colors.white,
                  fontSize: 28,
                  fontWeight: FontWeight.w600,
                ),
              ),
              Text(
                'Invoice INV-88421',
                style: _label12.copyWith(color: Colors.white),
              ),
            ],
          ),
        ),
        const SizedBox(height: 13),
        const CareLinkSectionTitle('Payment method'),
        const SizedBox(height: 8),
        Row(
          children: ['Card', 'FPX', 'E-wallet']
              .map((method) => Expanded(
                    child: Padding(
                      padding: EdgeInsets.only(
                        right: method == 'E-wallet' ? 0 : 10,
                      ),
                      child: InkWell(
                        onTap: () => setState(() => _method = method),
                        borderRadius: BorderRadius.circular(14),
                        child: Container(
                          height: 64,
                          decoration: BoxDecoration(
                            color: _method == method
                                ? const Color(0xFFE8F8F6)
                                : Colors.white,
                            border: Border.all(
                              color: _method == method
                                  ? AppTheme.primaryTeal
                                  : AppTheme.borderColor,
                              width: _method == method ? 2 : 1,
                            ),
                            borderRadius: BorderRadius.circular(14),
                          ),
                          alignment: Alignment.center,
                          child: Text(
                            method,
                            style: _body14Medium.copyWith(
                              color: _method == method
                                  ? AppTheme.brandText
                                  : AppTheme.textDark,
                            ),
                          ),
                        ),
                      ),
                    ),
                  ))
              .toList(),
        ),
        const SizedBox(height: 13),
        Container(
          constraints: const BoxConstraints(minHeight: 82),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
          decoration: BoxDecoration(
            color: const Color(0xFFFFFBEB),
            borderRadius: BorderRadius.circular(14),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Stripe sandbox',
                style: _body14Medium.copyWith(color: const Color(0xFFB45309)),
              ),
              const SizedBox(height: 5),
              Text(
                'Prototype payment only. No real charge will be made.',
                style: _label12.copyWith(color: AppTheme.textDark),
              ),
            ],
          ),
        ),
        const SizedBox(height: 13),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkTextField(
            controller: _cardController,
            label: 'Card number',
            hintText: '4242 4242 4242 4242',
            supportingText: 'Use Stripe test card 4242 for this prototype.',
            keyboardType: TextInputType.number,
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                child: _CompactField(
                  label: 'Expiry',
                  controller: _expiryController,
                  hint: '12 / 30',
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _CompactField(
                  label: 'CVC',
                  controller: _cvcController,
                  hint: '123',
                  obscure: true,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 13),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'Pay RM 85.50',
            onPressed: _pay,
          ),
        ),
        const SizedBox(height: 13),
        Text(
          'By continuing, you agree to the clinic refund policy. Payment data is handled by Stripe.',
          textAlign: TextAlign.center,
          style: _label12.copyWith(color: AppTheme.textMuted),
        ),
      ],
    );
  }
}

class PaymentCompleteScreen extends StatelessWidget {
  const PaymentCompleteScreen({super.key});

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
          'RM 85.50 was paid securely. Your documents are now available.',
          textAlign: TextAlign.center,
          style: _body14,
        ),
        const Align(
          child: CareLinkStatusBadge(
            label: 'Paid',
            backgroundColor: Color(0xFFE8F8F6),
            foregroundColor: AppTheme.brandText,
          ),
        ),
        const CareLinkInfoCard(
          icon: Icons.description_outlined,
          title: 'Receipt RCPT-88421',
          subtitle: 'KL Family Clinic • Visa •••• 4242',
          meta: '13 Aug 2026 • RM85.50',
        ),
        const CareLinkSectionTitle('Documents unlocked'),
        const _UnlockedDocument(
          title: 'Medical certificate (MC-77312)',
          subtitle: 'Valid 13–14 Aug 2026',
        ),
        const _UnlockedDocument(
          title: 'Digital prescription',
          subtitle: '3 medicines • Issued by Dr. Sarah Tan',
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkPrimaryButton(
            label: 'View medical certificate',
            onPressed: () => context.push('/records/details'),
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: CareLinkSecondaryButton(
            label: 'Request digital documents',
            onPressed: () => context.push('/payments/documents/request'),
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

class _ChargeRow extends StatelessWidget {
  const _ChargeRow(this.label, this.amount);

  final String label;
  final String amount;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 38,
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(label, style: _body14),
          Text(amount, style: _body14Medium),
        ],
      ),
    );
  }
}

class _CompactField extends StatelessWidget {
  const _CompactField({
    required this.label,
    required this.controller,
    required this.hint,
    this.obscure = false,
  });

  final String label;
  final TextEditingController controller;
  final String hint;
  final bool obscure;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(label, style: _label12.copyWith(color: AppTheme.textDark)),
        const SizedBox(height: 5),
        SizedBox(
          height: 50,
          child: TextField(
            controller: controller,
            obscureText: obscure,
            keyboardType: TextInputType.number,
            style: _body14.copyWith(color: AppTheme.textDark),
            decoration: InputDecoration(
              hintText: hint,
              contentPadding: const EdgeInsets.symmetric(horizontal: 14),
            ),
          ),
        ),
      ],
    );
  }
}

class _UnlockedDocument extends StatelessWidget {
  const _UnlockedDocument({required this.title, required this.subtitle});

  final String title;
  final String subtitle;

  @override
  Widget build(BuildContext context) {
    return Container(
      constraints: const BoxConstraints(minHeight: 78),
      padding: const EdgeInsets.symmetric(horizontal: 14),
      decoration: BoxDecoration(
        color: const Color(0xFFECFDF5),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Row(
        children: [
          Expanded(
            child: Column(
              mainAxisAlignment: MainAxisAlignment.center,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: _body14Medium),
                const SizedBox(height: 3),
                Text(subtitle, style: _label12),
              ],
            ),
          ),
          const Icon(Icons.arrow_forward_rounded, color: Color(0xFF16A34A)),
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
                  CareLinkAppBar(title: title, onBack: () => context.pop()),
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
