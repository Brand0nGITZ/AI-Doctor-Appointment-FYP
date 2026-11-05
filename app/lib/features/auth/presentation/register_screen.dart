import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:provider/provider.dart';

import '../domain/patient_input_rules.dart';
import 'auth_provider.dart';

class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final _formKey = GlobalKey<FormState>();
  final _controllers = {
    for (final field in [
      'fullName',
      'identityNumber',
      'phone',
      'email',
      'password',
    ])
      field: TextEditingController(),
  };
  bool _acceptedPrivacy = false;
  bool _showPrivacyError = false;
  bool _passwordHidden = true;

  @override
  void dispose() {
    for (final controller in _controllers.values) {
      controller.dispose();
    }
    super.dispose();
  }

  Future<void> _submit() async {
    final valid = _formKey.currentState!.validate();
    setState(() => _showPrivacyError = !_acceptedPrivacy);
    if (!valid || !_acceptedPrivacy) return;

    final auth = context.read<AuthProvider>();
    final details = {
      for (final entry in _controllers.entries)
        entry.key: switch (entry.key) {
          'password' => entry.value.text,
          'fullName' => tidyName(entry.value.text),
          _ => entry.value.text.trim(),
        },
    };
    final message = await auth.register(details);
    if (!mounted || message == null) return;
    await showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Account created'),
        content: Text(message),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Go to login'),
          ),
        ],
      ),
    );
    if (mounted) context.go('/login');
  }

  String? _validate(String key, String? value) {
    if (value == null || value.trim().isEmpty) return 'This field is required';
    if (key == 'email' &&
        !RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$').hasMatch(value.trim())) {
      return 'Enter a valid email';
    }
    if (key == 'fullName') return nameError(value);
    if (key == 'identityNumber') return icError(value);
    if (key == 'phone') return phoneError(value);
    if (key == 'password' &&
        !RegExp(r'^(?=.*[A-Za-z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,}$')
            .hasMatch(value)) {
      return 'Use 8+ characters with a number and symbol';
    }
    return null;
  }

  CareLinkTextField _field(
    String key,
    String label,
    String hint,
    String supportingText, {
    int maxLength = 120,
    bool secret = false,
    TextInputType? keyboardType,
  }) {
    return CareLinkTextField(
      controller: _controllers[key]!,
      label: label,
      hintText: hint,
      supportingText: supportingText,
      // Every registration field is compulsory (see _validate).
      isRequired: true,
      maxLength: maxLength,
      obscureText: secret && _passwordHidden,
      suffixIcon: secret
          ? IconButton(
              tooltip: _passwordHidden ? 'Show password' : 'Hide password',
              icon: Icon(_passwordHidden
                  ? Icons.visibility_outlined
                  : Icons.visibility_off_outlined),
              onPressed: () => setState(() => _passwordHidden = !_passwordHidden),
            )
          : null,
      keyboardType: keyboardType,
      textInputAction: secret ? TextInputAction.done : TextInputAction.next,
      autofillHints: key == 'email'
          ? const [AutofillHints.email]
          : key == 'password'
              ? const [AutofillHints.newPassword]
              : null,
      validator: (value) => _validate(key, value),
      onFieldSubmitted: secret ? (_) => _submit() : null,
    );
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    return Scaffold(
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 0, 24, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 342),
              child: AutofillGroup(
                child: Form(
                  key: _formKey,
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      CareLinkAppBar(
                        title: 'Create patient account',
                        onBack: () => context.pop(),
                      ),
                      const SizedBox(height: 9),
                      Text(
                        'Step 1 of 1  •  Identity & account',
                        style: GoogleFonts.inter(
                          color: AppTheme.brandText,
                          fontSize: 14,
                          fontWeight: FontWeight.w500,
                          height: 20 / 14,
                        ),
                      ),
                      const SizedBox(height: 9),
                      Text(
                        'Enter details exactly as shown on your identity document.',
                        style: GoogleFonts.inter(
                          color: AppTheme.textLight,
                          fontSize: 14,
                          height: 20 / 14,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text.rich(
                        const TextSpan(
                          children: [
                            TextSpan(
                              text: '*',
                              style: TextStyle(color: AppTheme.errorColor),
                            ),
                            TextSpan(text: ' Required field'),
                          ],
                        ),
                        style: GoogleFonts.inter(
                          color: AppTheme.textMuted,
                          fontSize: 12,
                          height: 16 / 12,
                        ),
                      ),
                      const SizedBox(height: 9),
                      Padding(
                        padding: const EdgeInsets.symmetric(horizontal: 8),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.stretch,
                          children: [
                            _field(
                              'fullName',
                              'Full name',
                              'John Doe',
                              'As shown on MyKad, in English letters.',
                            ),
                            _field(
                              'identityNumber',
                              'IC number',
                              '901212-14-5678',
                              'Used to match clinic records securely.',
                              maxLength: 14,
                            ),
                            _field(
                              'phone',
                              'Phone number',
                              '+60 12-345 6789',
                              'For appointment reminders only.',
                              maxLength: 30,
                              keyboardType: TextInputType.phone,
                            ),
                            _field(
                              'email',
                              'Email address',
                              'john@example.com',
                              'This becomes your CareLink sign-in.',
                              maxLength: 254,
                              keyboardType: TextInputType.emailAddress,
                            ),
                            _field(
                              'password',
                              'Password',
                              '••••••••',
                              '8+ characters with a number and symbol.',
                              maxLength: 128,
                              secret: true,
                            ),
                            CheckboxListTile(
                              value: _acceptedPrivacy,
                              onChanged: auth.isLoading
                                  ? null
                                  : (value) => setState(() {
                                        _acceptedPrivacy = value ?? false;
                                        _showPrivacyError = false;
                                      }),
                              contentPadding: EdgeInsets.zero,
                              dense: true,
                              controlAffinity: ListTileControlAffinity.leading,
                              visualDensity: VisualDensity.compact,
                              title: Text.rich(
                                const TextSpan(
                                  text:
                                      'I agree to the Privacy Notice and consent to secure processing of my health information.',
                                  children: [
                                    TextSpan(
                                      text: ' *',
                                      style: TextStyle(
                                          color: AppTheme.errorColor),
                                      semanticsLabel: ' (required)',
                                    ),
                                  ],
                                ),
                                style: GoogleFonts.inter(
                                  color: AppTheme.textLight,
                                  fontSize: 12,
                                  fontWeight: FontWeight.w500,
                                  height: 16 / 12,
                                  letterSpacing: 0.2,
                                ),
                              ),
                            ),
                            if (_showPrivacyError)
                              Text(
                                'Consent is required to create an account.',
                                style: GoogleFonts.inter(
                                  color: AppTheme.errorColor,
                                  fontSize: 12,
                                ),
                              ),
                            if (auth.errorMessage != null) ...[
                              const SizedBox(height: 8),
                              Text(
                                auth.errorMessage!,
                                style: GoogleFonts.inter(
                                  color: AppTheme.errorColor,
                                  fontSize: 12,
                                ),
                              ),
                            ],
                            const SizedBox(height: 8),
                            CareLinkPrimaryButton(
                              label: 'Create account',
                              loading: auth.isLoading,
                              onPressed: _submit,
                            ),
                          ],
                        ),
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
