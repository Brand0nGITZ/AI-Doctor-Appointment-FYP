import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:provider/provider.dart';

import 'auth_provider.dart';

class ProfileScreen extends StatefulWidget {
  const ProfileScreen({super.key});

  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  final _formKey = GlobalKey<FormState>();
  final _name = TextEditingController();
  final _phone = TextEditingController();

  @override
  void initState() {
    super.initState();
    final user = context.read<AuthProvider>().currentUser;
    _name.text = user?.fullName ?? '';
    _phone.text = user?.phone ?? '';
  }

  @override
  void dispose() {
    _name.dispose();
    _phone.dispose();
    super.dispose();
  }

  Future<void> _reload() async {
    final auth = context.read<AuthProvider>();
    if (await auth.reloadProfile() && mounted) {
      _name.text = auth.currentUser!.fullName;
      _phone.text = auth.currentUser!.phone;
    }
  }

  Future<void> _save() async {
    if (!_formKey.currentState!.validate()) return;
    final saved = await context.read<AuthProvider>().updateProfile(
          _name.text.trim(),
          _phone.text.trim(),
        );
    if (mounted && saved) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Profile saved to database')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthProvider>();
    final user = auth.currentUser;
    return Scaffold(
      bottomNavigationBar: SafeArea(
        minimum: const EdgeInsets.fromLTRB(24, 0, 24, 18),
        child: CareLinkBottomNavigation(
          activeIndex: 3,
          onSelected: (index) {
            switch (index) {
              case 0:
                context.go('/home');
                break;
              case 1:
                context.push('/records');
                break;
              case 2:
                context.push('/book');
                break;
              case 3:
                break;
            }
          },
        ),
      ),
      body: SafeArea(
        bottom: false,
        child: Align(
          alignment: Alignment.topCenter,
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 0, 24, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 342),
              child: Form(
                key: _formKey,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    CareLinkAppBar(
                      title: 'My profile',
                      onBack: () => context.pop(),
                    ),
                    const SizedBox(height: 12),
                    Container(
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: const Color(0xFFE8F8F6),
                        borderRadius: BorderRadius.circular(18),
                      ),
                      child: Row(
                        children: [
                          Container(
                            width: 52,
                            height: 52,
                            decoration: const BoxDecoration(
                              color: AppTheme.primaryTeal,
                              shape: BoxShape.circle,
                            ),
                            alignment: Alignment.center,
                            child: const Icon(
                              Icons.person_outline,
                              color: Colors.white,
                            ),
                          ),
                          const SizedBox(width: 14),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  user?.email ?? '',
                                  overflow: TextOverflow.ellipsis,
                                  style: GoogleFonts.inter(
                                    color: AppTheme.textDark,
                                    fontSize: 14,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                                const SizedBox(height: 5),
                                Text(
                                  'Identity: ${user?.identityNumber ?? ''}',
                                  style: GoogleFonts.inter(
                                    color: AppTheme.textLight,
                                    fontSize: 12,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          IconButton(
                            tooltip: 'Reload from database',
                            onPressed: auth.isLoading ? null : _reload,
                            icon: const Icon(Icons.refresh_rounded),
                            color: AppTheme.brandText,
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 18),
                    const CareLinkSectionTitle('Personal details'),
                    const SizedBox(height: 12),
                    Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 8),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          CareLinkTextField(
                            controller: _name,
                            label: 'Full name',
                            hintText: 'John Doe',
                            supportingText:
                                'As shown on your identity document.',
                            maxLength: 120,
                            textInputAction: TextInputAction.next,
                            validator: (value) =>
                                value == null || value.trim().isEmpty
                                    ? 'Enter your name'
                                    : null,
                          ),
                          CareLinkTextField(
                            controller: _phone,
                            label: 'Phone number',
                            hintText: '+60 12-345 6789',
                            supportingText: 'Used for appointment reminders.',
                            maxLength: 30,
                            keyboardType: TextInputType.phone,
                            textInputAction: TextInputAction.done,
                            onFieldSubmitted: (_) => _save(),
                            validator: (value) =>
                                value == null || value.trim().length < 5
                                    ? 'Enter a valid phone number'
                                    : null,
                          ),
                          if (auth.errorMessage != null)
                            Text(
                              auth.errorMessage!,
                              style: GoogleFonts.inter(
                                color: AppTheme.errorColor,
                                fontSize: 12,
                              ),
                            ),
                          const SizedBox(height: 8),
                          CareLinkPrimaryButton(
                            label: 'Save changes',
                            loading: auth.isLoading,
                            onPressed: _save,
                          ),
                          const SizedBox(height: 8),
                          TextButton.icon(
                            onPressed:
                                auth.isLoading ? null : () => auth.logout(),
                            icon: const Icon(Icons.logout_rounded, size: 18),
                            label: const Text('Sign out securely'),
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
    );
  }
}
