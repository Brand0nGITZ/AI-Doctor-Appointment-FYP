import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:patient_app/core/theme/theme.dart';
import 'package:patient_app/core/widgets/carelink_ui.dart';
import 'package:provider/provider.dart';

import '../domain/patient_input_rules.dart';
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
          tidyName(_name.text),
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
        top: false,
        bottom: false,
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
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 390),
              child: Form(
                key: _formKey,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    CareLinkAppBar(
                      title: 'My profile',
                      onBack: () => context.pop(),
                    ),
                    const SizedBox(height: 8),
                    CareLinkCard(
                      padding: EdgeInsets.zero,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Padding(
                            padding: const EdgeInsets.all(16),
                            child: Row(
                              children: [
                                Container(
                                  width: 60,
                                  height: 60,
                                  decoration: const BoxDecoration(
                                    color: AppTheme.deepTeal,
                                    shape: BoxShape.circle,
                                  ),
                                  alignment: Alignment.center,
                                  child: Text(
                                    careLinkInitials(user?.fullName ?? ''),
                                    style: AppType.text(
                                      color: Colors.white,
                                      fontSize: 20,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 14),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        user?.fullName ?? '',
                                        style: AppType.text(
                                          color: AppTheme.textDark,
                                          fontSize: 19,
                                          fontWeight: FontWeight.w700,
                                          height: 24 / 19,
                                        ),
                                      ),
                                      Text(
                                        user?.email ?? '',
                                        overflow: TextOverflow.ellipsis,
                                        style: AppType.text(
                                          color: AppTheme.textLight,
                                          fontSize: 15,
                                          height: 20 / 15,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const CareLinkPerforation(),
                          Padding(
                            padding: const EdgeInsets.fromLTRB(16, 2, 4, 2),
                            child: Row(
                              children: [
                                Expanded(
                                  child: Text(
                                    'Identity: ${user?.identityNumber ?? ''}',
                                    style: AppType.mono(
                                      color: AppTheme.textLight,
                                      fontSize: 14,
                                      fontWeight: FontWeight.w500,
                                    ),
                                  ),
                                ),
                                IconButton(
                                  tooltip: 'Reload from database',
                                  onPressed: auth.isLoading ? null : _reload,
                                  icon: const Icon(Icons.refresh_rounded),
                                  color: AppTheme.deepTeal,
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 24),
                    const CareLinkSectionTitle('Personal details'),
                    const SizedBox(height: 10),
                    CareLinkCard(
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
                            validator: nameError,
                          ),
                          const SizedBox(height: 12),
                          CareLinkTextField(
                            controller: _phone,
                            label: 'Phone number',
                            hintText: '+60 12-345 6789',
                            supportingText: 'Used for appointment reminders.',
                            maxLength: 30,
                            keyboardType: TextInputType.phone,
                            textInputAction: TextInputAction.done,
                            onFieldSubmitted: (_) => _save(),
                            validator: phoneError,
                          ),
                          if (auth.errorMessage != null) ...[
                            const SizedBox(height: 8),
                            Text(
                              auth.errorMessage!,
                              style: AppType.text(
                                color: AppTheme.redInk,
                                fontSize: 15,
                              ),
                            ),
                          ],
                          const SizedBox(height: 14),
                          CareLinkPrimaryButton(
                            label: 'Save changes',
                            loading: auth.isLoading,
                            onPressed: _save,
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 16),
                    SizedBox(
                      height: 52,
                      child: OutlinedButton.icon(
                        onPressed: auth.isLoading ? null : () => auth.logout(),
                        style: OutlinedButton.styleFrom(
                          backgroundColor: AppTheme.redWash,
                          foregroundColor: AppTheme.redInk,
                          side: const BorderSide(color: AppTheme.redInk),
                        ),
                        icon: const Icon(Icons.logout_rounded, size: 20),
                        label: const Text('Sign out securely'),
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
