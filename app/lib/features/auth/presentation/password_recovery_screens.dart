import 'dart:async';

import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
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
        const _RecoveryVisual(icon: Icons.lock_outline_rounded),
        const _RecoveryHeading('Reset your password'),
        const _RecoveryBody(
          'Enter your registered email. We’ll send a secure reset link that expires in 15 minutes.',
        ),
        CareLinkCard(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Form(
                key: _formKey,
                child: CareLinkTextField(
                  controller: _emailController,
                  label: 'Email address',
                  hintText: 'john@example.com',
                  supportingText:
                      'Use the email linked to your patient profile.',
                  keyboardType: TextInputType.emailAddress,
                  autofillHints: const [AutofillHints.email],
                  textInputAction: TextInputAction.done,
                  onFieldSubmitted: (_) => _sendResetLink(),
                  validator: (value) {
                    final email = value?.trim() ?? '';
                    if (email.isEmpty) return 'Please enter your email';
                    if (!RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$')
                        .hasMatch(email)) {
                      return 'Please enter a valid email';
                    }
                    return null;
                  },
                ),
              ),
              const SizedBox(height: 12),
              CareLinkPrimaryButton(
                label: 'Send reset link',
                loading: loading,
                onPressed: _sendResetLink,
              ),
            ],
          ),
        ),
        TextButton(
          onPressed: loading ? null : () => context.go('/login'),
          child: const Text('Back to sign in'),
        ),
        Text(
          'Can’t access your email? Contact clinic support to verify your identity.',
          textAlign: TextAlign.center,
          style: _bodyStyle,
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
      children: [
        const _RecoveryVisual(icon: Icons.mail_outline_rounded, round: true),
        const _RecoveryHeading('Reset link sent'),
        Text.rich(
          TextSpan(
            children: [
              const TextSpan(text: 'We sent instructions to '),
              TextSpan(
                text: widget.email,
                style: const TextStyle(
                  color: AppTheme.textDark,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const TextSpan(
                text:
                    '. Open the link on this device to create a new password.',
              ),
            ],
          ),
          style: _bodyStyle,
        ),
        CareLinkCard(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Padding(
                padding: EdgeInsets.only(top: 2),
                child: Icon(Icons.shield_outlined,
                    size: 20, color: AppTheme.deepTeal),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('For your security', style: _bodyStrongStyle),
                    const SizedBox(height: 4),
                    Text(
                      'The link expires after 15 minutes and can only be used once. Check spam if it does not arrive.',
                      style: _bodyStyle,
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        CareLinkPrimaryButton(
          label: 'Open email app',
          icon: Icons.mail_outline_rounded,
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

/// Shown after sign-up, and on every login, until the patient opens the link
/// in the verification email. Nothing else in the app opens before that.
class VerifyEmailScreen extends StatefulWidget {
  const VerifyEmailScreen({super.key});

  /// Firebase blocks an account that asks for too many emails.
  static const resendWait = 20;

  @override
  State<VerifyEmailScreen> createState() => _VerifyEmailScreenState();
}

class _VerifyEmailScreenState extends State<VerifyEmailScreen>
    with WidgetsBindingObserver {
  Timer? _timer;
  Timer? _watch;
  int _secondsRemaining = 0;

  // The link opens in the browser, so keep asking Firebase while this page
  // is open, and again as soon as the patient comes back to the app. When it
  // says yes, the router opens the app.
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _watch = Timer.periodic(const Duration(seconds: 4),
        (_) => context.read<AuthProvider>().refreshEmailVerified());
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      context.read<AuthProvider>().refreshEmailVerified();
    }
  }

  void _startTimer() {
    _timer?.cancel();
    setState(() => _secondsRemaining = VerifyEmailScreen.resendWait);
    _timer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (!mounted) return;
      if (_secondsRemaining <= 1) timer.cancel();
      setState(() => _secondsRemaining--);
    });
  }

  void _showError(AuthProvider auth, String fallback) {
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
      content: Text(auth.errorMessage ?? fallback),
      backgroundColor: Theme.of(context).colorScheme.error,
    ));
  }

  Future<void> _resend() async {
    final auth = context.read<AuthProvider>();
    if (await auth.resendVerificationEmail()) {
      if (!mounted) return;
      _startTimer();
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('A new verification email was sent.')),
      );
      return;
    }
    if (mounted) _showError(auth, 'Unable to resend the email.');
  }

  Future<void> _startAgain() async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Start again?'),
        content: const Text(
            'This removes the account you just made, so you can sign up again with the right email.'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Cancel'),
          ),
          TextButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Start again'),
          ),
        ],
      ),
    );
    if (confirmed != true || !mounted) return;
    final auth = context.read<AuthProvider>();
    if (await auth.startAgain()) {
      if (mounted) context.go('/register');
      return;
    }
    if (mounted) _showError(auth, 'Unable to remove the account.');
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _watch?.cancel();
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final loading = auth.isLoading;
    final email = auth.currentUser?.email ?? 'your email';
    final countdown = _secondsRemaining.toString().padLeft(2, '0');
    return _RecoveryPage(
      title: 'Check your email',
      onBack: auth.logout,
      children: [
        const _RecoveryVisual(
            icon: Icons.mark_email_unread_outlined, round: true),
        const _RecoveryHeading('Verify your email'),
        Text.rich(
          TextSpan(
            children: [
              const TextSpan(text: 'We sent a verification link to '),
              TextSpan(
                text: email,
                style: const TextStyle(
                  color: AppTheme.textDark,
                  fontWeight: FontWeight.w700,
                ),
              ),
              const TextSpan(
                text: '. Open the link, then come back. CareLink opens by '
                    'itself once your email is verified.',
              ),
            ],
          ),
          style: _bodyStyle,
        ),
        CareLinkCard(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Padding(
                padding: EdgeInsets.only(top: 2),
                child: Icon(Icons.shield_outlined,
                    size: 20, color: AppTheme.deepTeal),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('Why we ask', style: _bodyStrongStyle),
                    const SizedBox(height: 4),
                    Text(
                      'It confirms this email is yours before you can book. Check spam if it does not arrive.',
                      style: _bodyStyle,
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        Row(
          children: [
            const SizedBox.square(
              dimension: 18,
              child: CircularProgressIndicator(
                  strokeWidth: 2, color: AppTheme.deepTeal),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Text('Waiting for you to open the link…',
                  style: _bodyStrongStyle),
            ),
          ],
        ),
        CareLinkSecondaryButton(
          label: _secondsRemaining == 0
              ? 'Resend email'
              : 'Resend in 00:$countdown',
          onPressed: loading || _secondsRemaining > 0 ? null : _resend,
        ),
        TextButton(
          onPressed: loading ? null : _startAgain,
          child: const Text('Wrong email? Start again'),
        ),
        TextButton(
          onPressed: loading ? null : auth.logout,
          child: const Text('Log out'),
        ),
      ],
    );
  }
}

class _RecoveryPage extends StatelessWidget {
  const _RecoveryPage(
      {required this.title, required this.children, this.onBack});

  final String title;
  final List<Widget> children;
  final VoidCallback? onBack;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  CareLinkAppBar(
                      title: title, onBack: onBack ?? () => context.pop()),
                  const SizedBox(height: 12),
                  for (var index = 0; index < children.length; index++) ...[
                    // The heading sits tight to its explanation.
                    if (index > 0) SizedBox(height: index == 2 ? 6 : 16),
                    children[index],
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
  const _RecoveryVisual({required this.icon, this.round = false});

  final IconData icon;
  final bool round;

  @override
  Widget build(BuildContext context) {
    return Align(
      alignment: Alignment.centerLeft,
      child: Container(
        width: 64,
        height: 64,
        decoration: BoxDecoration(
          color: AppTheme.tealWash,
          shape: round ? BoxShape.circle : BoxShape.rectangle,
          borderRadius: round ? null : BorderRadius.circular(16),
        ),
        alignment: Alignment.center,
        child: Icon(icon, size: 28, color: AppTheme.deepTeal),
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
        style: AppType.text(
          color: AppTheme.textDark,
          fontSize: 26,
          fontWeight: FontWeight.w700,
          height: 32 / 26,
        ),
      );
}

class _RecoveryBody extends StatelessWidget {
  const _RecoveryBody(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Text(text, style: _bodyStyle);
}

TextStyle get _bodyStyle => AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );

TextStyle get _bodyStrongStyle => AppType.text(
      color: AppTheme.textDark,
      fontSize: 15,
      fontWeight: FontWeight.w700,
      height: 20 / 15,
    );
