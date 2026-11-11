import 'dart:async';

import 'package:flutter/material.dart';
import 'package:patient_app/core/theme/theme.dart';

class ForegroundAlert {
  ForegroundAlert({required this.title, required this.body, this.onView});

  final String title;
  final String body;
  final VoidCallback? onView;
}

/// Holds the alert on screen. A new alert replaces the current one.
class ForegroundAlertController extends ValueNotifier<ForegroundAlert?> {
  ForegroundAlertController({this.visibleFor = const Duration(seconds: 8)})
      : super(null);

  final Duration visibleFor;
  Timer? _timer;

  void show(ForegroundAlert alert) {
    _timer?.cancel();
    value = alert;
    _timer = Timer(visibleFor, dismiss);
  }

  void dismiss() {
    _timer?.cancel();
    value = null;
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }
}

/// Slides alerts down over [child], which keeps working underneath.
class ForegroundAlertHost extends StatelessWidget {
  const ForegroundAlertHost({
    super.key,
    required this.controller,
    required this.child,
  });

  final ForegroundAlertController controller;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Stack(
      children: [
        child,
        Positioned(
          top: 0,
          left: 0,
          right: 0,
          child: SafeArea(
            bottom: false,
            child: ValueListenableBuilder<ForegroundAlert?>(
              valueListenable: controller,
              builder: (context, alert, _) => AnimatedSwitcher(
                duration: const Duration(milliseconds: 250),
                transitionBuilder: (child, animation) => SlideTransition(
                  position:
                      Tween(begin: const Offset(0, -1.2), end: Offset.zero)
                          .animate(animation),
                  child: child,
                ),
                child: alert == null
                    ? const SizedBox.shrink()
                    : _AlertCard(
                        key: ObjectKey(alert),
                        alert: alert,
                        onDismiss: controller.dismiss,
                      ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _AlertCard extends StatelessWidget {
  const _AlertCard({super.key, required this.alert, required this.onDismiss});

  final ForegroundAlert alert;
  final VoidCallback onDismiss;

  void _view() {
    onDismiss();
    alert.onView?.call();
  }

  @override
  Widget build(BuildContext context) {
    return Dismissible(
      key: ObjectKey(alert),
      direction: DismissDirection.up,
      onDismissed: (_) => onDismiss(),
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
        child: Semantics(
          liveRegion: true,
          child: Material(
            color: AppTheme.surfaceColor,
            elevation: 3,
            shadowColor: const Color(0x33123A3A),
            clipBehavior: Clip.antiAlias,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(16),
              side: const BorderSide(color: AppTheme.borderColor),
            ),
            child: InkWell(
              onTap: alert.onView == null ? null : _view,
              child: Container(
                decoration: const BoxDecoration(
                  border: Border(
                    left: BorderSide(color: AppTheme.deepTeal, width: 6),
                  ),
                ),
                padding: const EdgeInsets.fromLTRB(14, 14, 16, 14),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Icon(Icons.notifications_active_outlined,
                        color: AppTheme.deepTeal),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            alert.title,
                            style: AppType.text(
                              color: AppTheme.textDark,
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          if (alert.body.isNotEmpty) ...[
                            const SizedBox(height: 3),
                            Text(
                              alert.body,
                              maxLines: 3,
                              overflow: TextOverflow.ellipsis,
                              style: AppType.text(
                                color: AppTheme.textLight,
                                fontSize: 15,
                                height: 20 / 15,
                              ),
                            ),
                          ],
                        ],
                      ),
                    ),
                    if (alert.onView != null) ...[
                      const SizedBox(width: 8),
                      Text(
                        'View',
                        style: AppType.text(
                          color: AppTheme.deepTeal,
                          fontSize: 15,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                    ],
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
