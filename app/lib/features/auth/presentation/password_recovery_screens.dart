import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:provider/provider.dart';

import 'auth_provider.dart';

class ForgotPasswordScreen extends StatefulWidget {
  const ForgotPasswordScreen({super.key});

  @override
  State<ForgotPasswordScreen> createState() => _ForgotPasswordScreenState();
}

class _ForgotPasswordScreenState extends State<ForgotPasswordScreen> {
  final _formKey = GlobalKey<FormState>();
  final _emailController = TextEditingController();

  Future<void> _sendResetLink() async {
    if (!_formKey.currentState!.validate()) return;
    final auth = context.read<AuthProvider>();
    final email = _emailController.text.trim();
    if (await auth.resetPassword(email) && mounted) {
      context.push('/reset-link-sent', extra: email);
      return;
    }
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(auth.errorMessage ?? 'Unable to send reset link.'),
        backgroundColor: Theme.of(context).colorScheme.error,
      ),
    );
  }

  @override
  void dispose() {
    _emailController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final loading = context.watch<AuthProvider>().isLoading;
    return _RecoveryPage(
      title: 'Forgot password',
      children: [
        const _RecoveryVisual(icon: Icons.key_rounded),
        const _RecoveryHeading('Reset your password'),
        const _RecoveryBody(
          'Enter your registered email. We’ll send a secure reset link that expires in 15 minutes.',
        ),
        Form(
          key: _formKey,
          child: CareLinkTextField(
            controller: _emailController,
            label: 'Email address',
            hintText: 'john@example.com',
            supportingText: 'Use the email linked to your patient profile.',
            keyboardType: TextInputType.emailAddress,
            autofillHints: const [AutofillHints.email],
            textInputAction: TextInputAction.done,
            onFieldSubmitted: (_) => _sendResetLink(),
            validator: (value) {
              final email = value?.trim() ?? '';
              if (email.isEmpty) return 'Please enter your email';
              if (!RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$').hasMatch(email)) {
                return 'Please enter a valid email';
              }
              return null;
            },
          ),
        ),
        CareLinkPrimaryButton(
          label: 'Send reset link',
          loading: loading,
          onPressed: _sendResetLink,
        ),
        CareLinkSecondaryButton(
          label: 'Back to sign in',
          onPressed: loading ? null : () => context.go('/login'),
        ),
        Text(
          'Can’t access your email? Contact clinic support to verify your identity.',
          textAlign: TextAlign.center,
          style: _labelStyle,
        ),
      ],
    );
  }
}

class ResetLinkSentScreen extends StatefulWidget {
  const ResetLinkSentScreen({super.key, required this.email});

  final String email;

  @override
  State<ResetLinkSentScreen> createState() => _ResetLinkSentScreenState();
}

class _ResetLinkSentScreenState extends State<ResetLinkSentScreen> {
  Timer? _timer;
  int _secondsRemaining = 42;

  @override
  void initState() {
    super.initState();
    _startTimer();
  }

  void _startTimer() {
    _timer?.cancel();
    _secondsRemaining = 42;
    _timer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (!mounted) return;
      if (_secondsRemaining <= 1) {
        timer.cancel();
        setState(() => _secondsRemaining = 0);
      } else {
        setState(() => _secondsRemaining--);
      }
    });
  }

  Future<void> _resend() async {
    final auth = context.read<AuthProvider>();
    if (await auth.resetPassword(widget.email) && mounted) {
      _startTimer();
      setState(() {});
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('A new reset link was sent.')),
      );
      return;
    }
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text(auth.errorMessage ?? 'Unable to resend link.')),
    );
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final loading = context.watch<AuthProvider>().isLoading;
    final countdown = _secondsRemaining.toString().padLeft(2, '0');
    return _RecoveryPage(
      title: 'Check your email',
      gap: 20,
      children: [
        const _RecoveryVisual(
          icon: Icons.check_rounded,
          size: 88,
          iconSize: 42,
          background: Color(0xFFECFDF5),
          foreground: Color(0xFF16A34A),
        ),
        const _RecoveryHeading('Reset link sent'),
        _RecoveryBody(
          'We sent instructions to ${widget.email}. Open the link on this device to create a new password.',
        ),
        Container(
          constraints: const BoxConstraints(minHeight: 148),
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: const Color(0xFFE8F8F6),
            borderRadius: BorderRadius.circular(16),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('For your security', style: _bodyMediumStyle),
              const SizedBox(height: 8),
              Text(
                'The link expires after 15 minutes and can only be used once. Check spam if it does not arrive.',
                style: _bodyStyle,
              ),
            ],
          ),
        ),
        CareLinkPrimaryButton(
          label: 'Open email app',
          onPressed: () => ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(
              content: Text('Open your preferred email app to continue.'),
            ),
          ),
        ),
        CareLinkSecondaryButton(
          label: _secondsRemaining == 0
              ? 'Resend reset link'
              : 'Resend in 00:$countdown',
          onPressed: loading || _secondsRemaining > 0 ? null : _resend,
        ),
        TextButton(
          onPressed: () => context.go('/login'),
          child: const Text('Back to sign in'),
        ),
      ],
    );
  }
}

class _RecoveryPage extends StatelessWidget {
  const _RecoveryPage({
    required this.title,
    required this.children,
    this.gap = 18,
  });

  final String title;
  final List<Widget> children;
  final double gap;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 0, 24, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 342),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(title: title, onBack: () => context.pop()),
                  for (final child in children) ...[
                    SizedBox(height: gap),
                    child,
                  ],
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _RecoveryVisual extends StatelessWidget {
  const _RecoveryVisual({
    required this.icon,
    this.size = 72,
    this.iconSize = 30,
    this.background = const Color(0xFFE8F8F6),
    this.foreground = AppTheme.primaryTeal,
  });

  final IconData icon;
  final double size;
  final double iconSize;
  final Color background;
  final Color foreground;

  @override
  Widget build(BuildContext context) {
    return Align(
      child: Container(
        width: size,
        height: size,
        decoration: BoxDecoration(
          color: background,
          borderRadius: BorderRadius.circular(size == 72 ? 24 : 28),
        ),
        alignment: Alignment.center,
        child: Icon(icon, size: iconSize, color: foreground),
      ),
    );
  }
}

class _RecoveryHeading extends StatelessWidget {
  const _RecoveryHeading(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Text(
        text,
        textAlign: TextAlign.center,
        style: GoogleFonts.outfit(
          color: AppTheme.textDark,
          fontSize: 24,
          fontWeight: FontWeight.w600,
          height: 32 / 24,
          letterSpacing: -0.1,
        ),
      );
}

class _RecoveryBody extends StatelessWidget {
  const _RecoveryBody(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Text(
        text,
        textAlign: TextAlign.center,
        style: _bodyStyle,
      );
}

TextStyle get _bodyStyle => GoogleFonts.inter(
      color: AppTheme.textLight,
      fontSize: 14,
      height: 20 / 14,
    );

TextStyle get _bodyMediumStyle => GoogleFonts.inter(
      color: AppTheme.textDark,
      fontSize: 14,
      fontWeight: FontWeight.w500,
      height: 20 / 14,
    );

TextStyle get _labelStyle => GoogleFonts.inter(
      color: AppTheme.textMuted,
      fontSize: 12,
      fontWeight: FontWeight.w500,
      height: 16 / 12,
      letterSpacing: 0.2,
    );
