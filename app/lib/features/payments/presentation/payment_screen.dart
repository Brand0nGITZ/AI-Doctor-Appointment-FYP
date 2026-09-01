import 'package:flutter/material.dart';

class PaymentScreen extends StatelessWidget {
  const PaymentScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Bills & Documents')),
      body: Padding(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Card(
              color: Color(0xFFFEF3C7),
              child: Padding(
                padding: EdgeInsets.all(16.0),
                child: Row(
                  children: [
                    Icon(Icons.payment, size: 36, color: Colors.orange),
                    SizedBox(width: 16),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text('Outstanding Invoice', style: TextStyle(fontWeight: FontWeight.bold, fontSize: 16)),
                          Text('Consultation & Medication: RM 85.50', style: TextStyle(fontSize: 14)),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 24),
            const Text(
              'Gated Digital Documents',
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 8),
            const Text(
              'These files will unlock automatically once payment is completed via the sandbox.',
              style: TextStyle(color: Colors.grey, fontSize: 12),
            ),
            const SizedBox(height: 16),
            ListTile(
              leading: const Icon(Icons.lock_outline, color: Colors.red),
              title: const Text('Medical Certificate (MC-77312)'),
              subtitle: const Text('PDF • Unlocked post-payment'),
              onTap: () {},
            ),
            ListTile(
              leading: const Icon(Icons.lock_outline, color: Colors.red),
              title: const Text('Digital Prescription'),
              subtitle: const Text('PDF • Unlocked post-payment'),
              onTap: () {},
            ),
            const Spacer(),
            ElevatedButton(
              onPressed: () {},
              child: const Text('Pay RM 85.50 (Stripe Sandbox)'),
            ),
          ],
        ),
      ),
    );
  }
}
extension on ThemeData {
  Color get amberContainer => const Color(0xFFFEF3C7); // Light Amber
}
