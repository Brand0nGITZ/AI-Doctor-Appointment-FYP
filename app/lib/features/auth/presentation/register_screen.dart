import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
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

  Widget _field(
    String key,
    String label,
    String hint,
    String supportingText, {
    int maxLength = 120,
    bool secret = false,
    TextInputType? keyboardType,
  }) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: CareLinkTextField(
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
                onPressed: () =>
                    setState(() => _passwordHidden = !_passwordHidden),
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
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final small = AppType.text(
      color: AppTheme.textLight,
      fontSize: 15,
      height: 20 / 15,
    );
    return Scaffold(
      bottomNavigationBar: CareLinkActionBar(
        child: CareLinkPrimaryButton(
          label: 'Create account',
          loading: auth.isLoading,
          onPressed: _submit,
        ),
      ),
      body: SafeArea(
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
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
                      const SizedBox(height: 8),
                      CareLinkTicket(
                        bandTitle: 'Step 1 of 1  •  Identity & account',
                        bodyPadding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              'Enter details exactly as shown on your identity document.',
                              style: small.copyWith(color: AppTheme.textDark),
                            ),
                            const SizedBox(height: 6),
                            Text.rich(
                              const TextSpan(
                                children: [
                                  TextSpan(
                                    text: '*',
                                    style: TextStyle(color: AppTheme.redInk),
                                  ),
                                  TextSpan(text: ' Required field'),
                                ],
                              ),
                              style: small,
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 18),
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
                      const SizedBox(height: 4),
                      CheckboxListTile(
                        value: _acceptedPrivacy,
                        onChanged: auth.isLoading
                            ? null
                            : (value) => setState(() {
                                  _acceptedPrivacy = value ?? false;
                                  _showPrivacyError = false;
                                }),
                        contentPadding: EdgeInsets.zero,
                        controlAffinity: ListTileControlAffinity.leading,
                        visualDensity: VisualDensity.compact,
                        title: Text.rich(
                          const TextSpan(
                            text:
                                'I agree to the Privacy Notice and consent to secure processing of my health information.',
                            children: [
                              TextSpan(
                                text: ' *',
                                style: TextStyle(color: AppTheme.redInk),
                                semanticsLabel: ' (required)',
                              ),
                            ],
                          ),
                          style: small.copyWith(color: AppTheme.textDark),
                        ),
                      ),
                      if (_showPrivacyError)
                        Text(
                          'Consent is required to create an account.',
                          style: small.copyWith(color: AppTheme.redInk),
                        ),
                      if (auth.errorMessage != null) ...[
                        const SizedBox(height: 8),
                        Text(
                          auth.errorMessage!,
                          style: small.copyWith(color: AppTheme.redInk),
                        ),
                      ],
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
