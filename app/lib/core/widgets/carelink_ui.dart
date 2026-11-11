import 'package:flutter/material.dart';
import 'package:patient_app/core/theme/theme.dart';

class CareLinkTextField extends StatelessWidget {
  const CareLinkTextField({
    super.key,
    required this.controller,
    required this.label,
    required this.supportingText,
    required this.hintText,
    this.validator,
    this.keyboardType,
    this.obscureText = false,
    this.maxLength,
    this.autofillHints,
    this.textInputAction,
    this.onFieldSubmitted,
    this.suffixIcon,
    this.isRequired = false,
  });

  final TextEditingController controller;
  final String label;
  final String supportingText;
  final String hintText;
  final String? Function(String?)? validator;
  final TextInputType? keyboardType;
  final bool obscureText;
  final int? maxLength;
  final Iterable<String>? autofillHints;
  final TextInputAction? textInputAction;
  final ValueChanged<String>? onFieldSubmitted;
  final Widget? suffixIcon;

  /// Adds a red asterisk after the label for compulsory fields.
  final bool isRequired;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text.rich(
          TextSpan(
            text: label,
            children: [
              if (isRequired)
                const TextSpan(
                  text: ' *',
                  style: TextStyle(color: AppTheme.redInk),
                  semanticsLabel: ' (required)',
                ),
            ],
          ),
          style: AppType.text(
            color: AppTheme.textDark,
            fontSize: 15,
            fontWeight: FontWeight.w700,
            height: 20 / 15,
          ),
        ),
        const SizedBox(height: 6),
        TextFormField(
          controller: controller,
          validator: validator,
          keyboardType: keyboardType,
          obscureText: obscureText,
          maxLength: maxLength,
          autofillHints: autofillHints,
          textInputAction: textInputAction,
          onFieldSubmitted: onFieldSubmitted,
          autocorrect: !obscureText,
          enableSuggestions: !obscureText,
          style: AppType.text(
            color: AppTheme.textDark,
            fontSize: 16,
            height: 22 / 16,
          ),
          decoration: InputDecoration(
            hintText: hintText,
            helperText: supportingText,
            helperMaxLines: 2,
            errorMaxLines: 2,
            suffixIcon: suffixIcon,
            counterText: '',
            constraints: const BoxConstraints(minHeight: 54),
            contentPadding: const EdgeInsets.symmetric(
              horizontal: 16,
              vertical: 16,
            ),
            hintStyle: AppType.text(
              color: AppTheme.textMuted,
              fontSize: 16,
              height: 22 / 16,
            ),
            helperStyle: AppType.text(
              color: AppTheme.textLight,
              fontSize: 13,
              height: 18 / 13,
            ),
            errorStyle: AppType.text(
              color: AppTheme.redInk,
              fontSize: 13,
              height: 18 / 13,
            ),
          ),
        ),
      ],
    );
  }
}

class CareLinkPrimaryButton extends StatelessWidget {
  const CareLinkPrimaryButton({
    super.key,
    required this.label,
    required this.onPressed,
    this.loading = false,
    this.icon,
  });

  final String label;
  final VoidCallback? onPressed;
  final bool loading;
  final IconData? icon;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      height: 52,
      child: ElevatedButton(
        onPressed: loading ? null : onPressed,
        child: loading
            ? const SizedBox.square(
                dimension: 20,
                child: CircularProgressIndicator(
                  color: Colors.white,
                  strokeWidth: 2,
                ),
              )
            : icon == null
                ? Text(label)
                : Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(icon, size: 20),
                      const SizedBox(width: 8),
                      Flexible(child: Text(label)),
                    ],
                  ),
      ),
    );
  }
}

/// The screen's main decision, pinned above the system navigation.
class CareLinkActionBar extends StatelessWidget {
  const CareLinkActionBar({super.key, required this.child});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        color: AppTheme.surfaceColor,
        border: Border(top: BorderSide(color: AppTheme.borderColor)),
      ),
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 14, 20, 14),
          child: child,
        ),
      ),
    );
  }
}

class CareLinkSecondaryButton extends StatelessWidget {
  const CareLinkSecondaryButton({
    super.key,
    required this.label,
    required this.onPressed,
  });

  final String label;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      height: 52,
      child: OutlinedButton(onPressed: onPressed, child: Text(label)),
    );
  }
}

class CareLinkDestructiveButton extends StatelessWidget {
  const CareLinkDestructiveButton({
    super.key,
    required this.label,
    required this.onPressed,
  });

  final String label;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: double.infinity,
      height: 52,
      child: OutlinedButton(
        onPressed: onPressed,
        style: OutlinedButton.styleFrom(
          backgroundColor: AppTheme.surfaceColor,
          foregroundColor: AppTheme.redInk,
          side: const BorderSide(color: AppTheme.redInk),
        ),
        child: Text(label),
      ),
    );
  }
}

class CareLinkAppBar extends StatelessWidget {
  const CareLinkAppBar({
    super.key,
    required this.title,
    required this.onBack,
    this.trailing,
  });

  final String title;
  final VoidCallback onBack;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 56,
      child: Row(
        children: [
          IconButton(
            onPressed: onBack,
            tooltip: 'Back',
            padding: EdgeInsets.zero,
            constraints: const BoxConstraints.tightFor(width: 40, height: 48),
            alignment: Alignment.centerLeft,
            icon: const Icon(
              Icons.arrow_back_rounded,
              size: 24,
              color: AppTheme.textDark,
            ),
          ),
          const SizedBox(width: 4),
          Expanded(
            child: Text(
              title,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: AppType.text(
                color: AppTheme.textDark,
                fontSize: 20,
                fontWeight: FontWeight.w700,
                height: 26 / 20,
              ),
            ),
          ),
          if (trailing != null) trailing!,
        ],
      ),
    );
  }
}

/// A filter or tab pill; the selected one is filled teal.
class CareLinkPill extends StatelessWidget {
  const CareLinkPill({
    super.key,
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      selected: selected,
      button: true,
      child: Material(
        color: selected ? AppTheme.deepTeal : AppTheme.surfaceColor,
        shape: StadiumBorder(
          side: BorderSide(
              color: selected ? AppTheme.deepTeal : AppTheme.borderColor),
        ),
        child: InkWell(
          onTap: onTap,
          customBorder: const StadiumBorder(),
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 18, vertical: 11),
            child: Text(label,
                style: AppType.text(
                    color: selected ? Colors.white : AppTheme.textDark,
                    fontSize: 15,
                    fontWeight: FontWeight.w700)),
          ),
        ),
      ),
    );
  }
}

class CareLinkSectionTitle extends StatelessWidget {
  const CareLinkSectionTitle(this.title, {super.key});

  final String title;

  @override
  Widget build(BuildContext context) {
    return Text(
      title,
      style: AppType.text(
        color: AppTheme.textDark,
        fontSize: 20,
        fontWeight: FontWeight.w700,
        height: 26 / 20,
      ),
    );
  }
}

/// Which ink a stamp is pressed in.
enum StampTone { teal, amber, red, muted }

extension on StampTone {
  Color get ink => switch (this) {
        StampTone.teal => AppTheme.deepTeal,
        StampTone.amber => AppTheme.amberInk,
        StampTone.red => AppTheme.redInk,
        StampTone.muted => AppTheme.textLight,
      };
}

/// The status stamp: uppercase, letter-spaced, pressed in one ink with a thin
/// inner ring. Always straight. Amber stamps are dashed, like a provisional
/// mark, so pending reads differently from confirmed without relying on colour.
class CareLinkStamp extends StatelessWidget {
  const CareLinkStamp({
    super.key,
    required this.label,
    this.tone = StampTone.teal,
    this.large = true,
  });

  final String label;
  final StampTone tone;

  /// Large stamps sit on a ticket; small ones sit in list rows.
  final bool large;

  @override
  Widget build(BuildContext context) {
    return Semantics(
      label: label,
      child: ExcludeSemantics(child: _stamp()),
    );
  }

  Widget _stamp() {
    final ink = tone.ink;
    final text = Text(
      label.toUpperCase(),
      textAlign: TextAlign.center,
      style: AppType.text(
        color: ink,
        fontSize: large ? 15 : 13,
        fontWeight: FontWeight.w700,
        letterSpacing: large ? 1.6 : 1.1,
        height: large ? 19 / 15 : 16 / 13,
      ),
    );
    final padding = large
        ? const EdgeInsets.symmetric(horizontal: 12, vertical: 6)
        : const EdgeInsets.symmetric(horizontal: 10, vertical: 4);
    if (tone == StampTone.amber) {
      return CustomPaint(
        painter: _DashedStampPainter(ink, large ? 2 : 1.6),
        child: Padding(padding: padding, child: text),
      );
    }
    return Container(
      decoration: BoxDecoration(
        border: Border.all(color: ink, width: large ? 2.5 : 1.8),
        borderRadius: BorderRadius.circular(8),
      ),
      child: Container(
        margin: EdgeInsets.all(large ? 1.5 : 1),
        decoration: BoxDecoration(
          border: Border.all(
            color: ink.withValues(alpha: 0.35),
            width: large ? 1.5 : 1,
          ),
          borderRadius: BorderRadius.circular(6),
        ),
        padding: padding - EdgeInsets.all(large ? 1.5 : 1),
        child: text,
      ),
    );
  }
}

class _DashedStampPainter extends CustomPainter {
  _DashedStampPainter(this.color, this.width);

  final Color color;
  final double width;

  @override
  void paint(Canvas canvas, Size size) {
    final paint = Paint()
      ..color = color
      ..style = PaintingStyle.stroke
      ..strokeWidth = width;
    final rect = RRect.fromRectAndRadius(
      Offset(width / 2, width / 2) &
          Size(size.width - width, size.height - width),
      const Radius.circular(8),
    );
    final path = Path()..addRRect(rect);
    for (final metric in path.computeMetrics()) {
      var distance = 0.0;
      while (distance < metric.length) {
        canvas.drawPath(metric.extractPath(distance, distance + 5), paint);
        distance += 8;
      }
    }
  }

  @override
  bool shouldRepaint(_DashedStampPainter old) =>
      old.color != color || old.width != width;
}

/// A status label in list rows and detail screens. It keeps its old colour
/// API so callers pass an ink; it now renders as a small straight stamp.
class CareLinkStatusBadge extends StatelessWidget {
  const CareLinkStatusBadge({
    super.key,
    required this.label,
    this.backgroundColor = AppTheme.tealWash,
    this.foregroundColor = AppTheme.deepTeal,
    this.height = 28,
    this.fontSize = 12,
  });

  final String label;
  final Color backgroundColor;
  final Color foregroundColor;
  final double height;
  final double fontSize;

  @override
  Widget build(BuildContext context) {
    final tone = switch (foregroundColor.toARGB32()) {
      0xFF8A5A00 => StampTone.amber,
      0xFFB4232C => StampTone.red,
      0xFF4A6262 || 0xFF5E7474 || 0xFF123A3A => StampTone.muted,
      _ => StampTone.teal,
    };
    return CareLinkStamp(label: label, tone: tone, large: false);
  }
}

/// Card stock: the base surface for every grouped block.
class CareLinkCard extends StatelessWidget {
  const CareLinkCard({
    super.key,
    required this.child,
    this.padding = const EdgeInsets.all(16),
    this.onTap,
    this.radius = 16,
  });

  final Widget child;
  final EdgeInsetsGeometry padding;
  final VoidCallback? onTap;
  final double radius;

  @override
  Widget build(BuildContext context) {
    final shape = RoundedRectangleBorder(
      side: const BorderSide(color: AppTheme.borderColor),
      borderRadius: BorderRadius.circular(radius),
    );
    return DecoratedBox(
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(radius),
        boxShadow: const [
          BoxShadow(
            color: Color(0x0F123A3A),
            offset: Offset(0, 2),
            blurRadius: 6,
          ),
        ],
      ),
      child: Material(
        color: AppTheme.surfaceColor,
        shape: shape,
        clipBehavior: Clip.antiAlias,
        child: onTap == null
            ? Padding(padding: padding, child: child)
            : InkWell(
                onTap: onTap,
                child: Padding(padding: padding, child: child),
              ),
      ),
    );
  }
}

/// The appointment slip: a deep teal header band, a body, and optionally a
/// perforated tear line with side notches above a stub carrying a reference.
class CareLinkTicket extends StatelessWidget {
  const CareLinkTicket({
    super.key,
    required this.bandTitle,
    required this.child,
    this.bandTrailing,
    this.bandColor = AppTheme.deepTeal,
    this.stub,
    this.onTap,
    this.bodyPadding = const EdgeInsets.fromLTRB(16, 16, 16, 16),
    this.bandFontSize = 15,
  });

  final String bandTitle;
  final Widget? bandTrailing;
  final Color bandColor;
  final Widget child;
  final Widget? stub;
  final VoidCallback? onTap;
  final EdgeInsetsGeometry bodyPadding;
  final double bandFontSize;

  @override
  Widget build(BuildContext context) {
    final content = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          color: bandColor,
          padding: EdgeInsets.symmetric(
              horizontal: 16, vertical: bandFontSize > 15 ? 14 : 10),
          child: Row(
            children: [
              Expanded(
                child: Text(
                  bandTitle,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: AppType.text(
                    color: Colors.white,
                    fontSize: bandFontSize,
                    fontWeight: FontWeight.w700,
                    height: 1.3,
                  ),
                ),
              ),
              if (bandTrailing != null) ...[
                const SizedBox(width: 12),
                DefaultTextStyle.merge(
                  style: AppType.text(
                    color: Colors.white,
                    fontSize: 15,
                    height: 20 / 15,
                  ),
                  child: IconTheme.merge(
                    data: const IconThemeData(color: Colors.white, size: 18),
                    child: bandTrailing!,
                  ),
                ),
              ],
            ],
          ),
        ),
        Padding(padding: bodyPadding, child: child),
        if (stub != null) ...[
          const CareLinkPerforation(),
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 14),
            child: DefaultTextStyle.merge(
              style: AppType.text(
                color: AppTheme.textLight,
                fontSize: 15,
                height: 20 / 15,
              ),
              child: stub!,
            ),
          ),
        ],
      ],
    );
    return CareLinkCard(
      padding: EdgeInsets.zero,
      onTap: onTap,
      child: content,
    );
  }
}

/// A dashed tear line with semicircle notches cut into both card edges.
class CareLinkPerforation extends StatelessWidget {
  const CareLinkPerforation({super.key});

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 16,
      child: CustomPaint(painter: _PerforationPainter()),
    );
  }
}

class _PerforationPainter extends CustomPainter {
  @override
  void paint(Canvas canvas, Size size) {
    final mid = size.height / 2;
    final notch = Paint()..color = AppTheme.backgroundColor;
    final rim = Paint()
      ..color = AppTheme.borderColor
      ..style = PaintingStyle.stroke;
    for (final x in [0.0, size.width]) {
      canvas.drawCircle(Offset(x, mid), 7, notch);
      canvas.drawCircle(Offset(x, mid), 7, rim);
    }
    final dash = Paint()
      ..color = const Color(0xFFBFCDC8)
      ..strokeWidth = 1.2;
    for (var x = 14.0; x < size.width - 14; x += 9) {
      canvas.drawLine(Offset(x, mid), Offset(x + 5, mid), dash);
    }
  }

  @override
  bool shouldRepaint(_PerforationPainter oldDelegate) => false;
}

/// Initials for an avatar, skipping titles such as "Dr." so a doctor shows
/// "LW" rather than "D".
String careLinkInitials(String name) {
  const titles = {'dr', 'dr.', 'prof', 'prof.', 'dato', "dato'", 'datuk'};
  final parts = name
      .trim()
      .split(RegExp(r'\s+'))
      .where((part) => part.isNotEmpty)
      .where((part) => !titles.contains(part.toLowerCase()))
      .toList();
  if (parts.isEmpty) return '?';
  final first = parts.first[0];
  final second = parts.length > 1 ? parts[1][0] : '';
  return (first + second).toUpperCase();
}

class CareLinkInfoCard extends StatelessWidget {
  const CareLinkInfoCard({
    super.key,
    required this.title,
    required this.subtitle,
    required this.meta,
    this.icon,
    this.onTap,
    this.height = 124,
    this.badge,
  });

  final String title;
  final String subtitle;
  final String meta;
  final IconData? icon;
  final VoidCallback? onTap;
  final double height;
  final Widget? badge;

  @override
  Widget build(BuildContext context) {
    return CareLinkCard(
      onTap: onTap,
      padding: EdgeInsets.zero,
      child: ConstrainedBox(
        constraints: BoxConstraints(minHeight: height),
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            children: [
              if (icon != null) ...[
                Container(
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: AppTheme.tealWash,
                    borderRadius: BorderRadius.circular(12),
                  ),
                  alignment: Alignment.center,
                  child: Icon(icon, size: 22, color: AppTheme.primaryTeal),
                ),
                const SizedBox(width: 14),
              ],
              Expanded(
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(
                          child: Text(
                            title,
                            style: AppType.text(
                              color: AppTheme.textDark,
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                              height: 21 / 16,
                            ),
                          ),
                        ),
                        if (badge != null) ...[
                          const SizedBox(width: 8),
                          badge!,
                        ],
                      ],
                    ),
                    const SizedBox(height: 4),
                    Text(
                      subtitle,
                      style: AppType.text(
                        color: AppTheme.textLight,
                        fontSize: 15,
                        height: 20 / 15,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      meta,
                      style: AppType.text(
                        color: AppTheme.textLight,
                        fontSize: 14,
                        height: 19 / 14,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Material 3 navigation bar: full width on card stock with a pill indicator.
class CareLinkBottomNavigation extends StatelessWidget {
  const CareLinkBottomNavigation({
    super.key,
    required this.activeIndex,
    required this.onSelected,
  });

  final int activeIndex;
  final ValueChanged<int> onSelected;

  static const _items = [
    (Icons.home_outlined, Icons.home_rounded, 'Home'),
    (Icons.description_outlined, Icons.description_rounded, 'Records'),
    (
      Icons.calendar_month_outlined,
      Icons.calendar_month_rounded,
      'Appointments',
    ),
    (Icons.person_outline, Icons.person_rounded, 'Profile'),
  ];

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        color: AppTheme.surfaceColor,
        border: Border(top: BorderSide(color: AppTheme.borderColor)),
      ),
      child: SafeArea(
        top: false,
        child: SizedBox(
          height: 80,
          child: Row(
            children: List.generate(_items.length, (index) {
              final active = index == activeIndex;
              final item = _items[index];
              return Expanded(
                child: Semantics(
                  selected: active,
                  button: true,
                  child: InkWell(
                    onTap: () => onSelected(index),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Container(
                          width: 64,
                          height: 32,
                          decoration: BoxDecoration(
                            color: active
                                ? AppTheme.tealIndicator
                                : Colors.transparent,
                            borderRadius: BorderRadius.circular(16),
                          ),
                          alignment: Alignment.center,
                          child: Icon(
                            active ? item.$2 : item.$1,
                            size: 22,
                            color:
                                active ? AppTheme.deepTeal : AppTheme.textLight,
                          ),
                        ),
                        const SizedBox(height: 4),
                        FittedBox(
                          fit: BoxFit.scaleDown,
                          child: Text(
                            item.$3,
                            maxLines: 1,
                            style: AppType.text(
                              color: active
                                  ? AppTheme.textDark
                                  : AppTheme.textLight,
                              fontSize: 13,
                              fontWeight:
                                  active ? FontWeight.w700 : FontWeight.w400,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            }),
          ),
        ),
      ),
    );
  }
}
