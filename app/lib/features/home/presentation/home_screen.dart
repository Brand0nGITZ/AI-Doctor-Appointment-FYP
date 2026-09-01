import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

class HomeScreen extends StatelessWidget {
  const HomeScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('CareLink Patient Portal'),
        actions: [
          IconButton(
            icon: const Icon(Icons.logout),
            onPressed: () => context.go('/login'),
          ),
        ],
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // Welcome banner
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  colors: [
                    Theme.of(context).colorScheme.primary,
                    Theme.of(context).colorScheme.secondary,
                  ],
                ),
                borderRadius: BorderRadius.circular(16),
              ),
              child: const Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Welcome back, John Doe',
                    style: TextStyle(color: Colors.white, fontSize: 20, fontWeight: FontWeight.bold),
                  ),
                  SizedBox(height: 4),
                  Text(
                    'Check your appointments or triage your symptoms using AI.',
                    style: TextStyle(color: Colors.white70, fontSize: 14),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 24),
            const Text(
              'Quick Actions',
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 12),
            // Quick Action Grid
            GridView.count(
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              crossAxisCount: 2,
              crossAxisSpacing: 12,
              mainAxisSpacing: 12,
              childAspectRatio: 1.3,
              children: [
                _buildActionCard(
                  context,
                  title: 'AI Symptom Chat',
                  subtitle: 'Triage symptoms',
                  icon: Icons.chat_bubble_outline,
                  color: Colors.teal.shade50,
                  onTap: () => context.push('/chat'),
                ),
                _buildActionCard(
                  context,
                  title: 'Book Clinic',
                  subtitle: 'Schedule visit',
                  icon: Icons.calendar_month_outlined,
                  color: Colors.blue.shade50,
                  onTap: () => context.push('/book'),
                ),
                _buildActionCard(
                  context,
                  title: 'My Profile & QR',
                  subtitle: 'Check-in pass',
                  icon: Icons.qr_code_2,
                  color: Colors.purple.shade50,
                  onTap: () {
                    // Show a simple check-in QR modal
                    showDialog(
                      context: context,
                      builder: (ctx) => AlertDialog(
                        title: const Text('Arrived? Scan QR at Counter', textAlign: TextAlign.center),
                        content: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Container(
                              width: 200,
                              height: 200,
                              color: Colors.grey.shade200,
                              child: const Icon(Icons.qr_code, size: 120),
                            ),
                            const SizedBox(height: 12),
                            const Text('app:app-77312:p-983274', style: TextStyle(fontFamily: 'monospace')),
                          ],
                        ),
                      ),
                    );
                  },
                ),
                _buildActionCard(
                  context,
                  title: 'Bills & Payments',
                  subtitle: 'Settlements',
                  icon: Icons.payment_outlined,
                  color: Colors.teal.shade50,
                  onTap: () => context.push('/payments'),
                ),
              ],
            ),
            const SizedBox(height: 24),
            const Text(
              'Upcoming Appointments',
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 12),
            Card(
              child: ListTile(
                leading: const Icon(Icons.alarm, color: Colors.teal),
                title: const Text('Dr. Sarah Tan - General Medicine'),
                subtitle: const Text('Kuala Lumpur Family Clinic\nTomorrow at 09:00 AM'),
                trailing: Chip(
                  label: const Text('Confirmed'),
                  backgroundColor: Colors.teal.shade100,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildActionCard(
    BuildContext context, {
    required String title,
    required String subtitle,
    required IconData icon,
    required Color color,
    required VoidCallback onTap,
  }) {
    return Card(
      color: color,
      elevation: 0,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16)),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: Padding(
          padding: const EdgeInsets.all(16.0),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(icon, color: Theme.of(context).colorScheme.primary, size: 28),
              const SizedBox(height: 8),
              Text(
                title,
                style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 15),
              ),
              Text(
                subtitle,
                style: const TextStyle(color: Colors.black54, fontSize: 12),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
