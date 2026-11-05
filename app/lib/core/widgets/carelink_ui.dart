import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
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
                  style: TextStyle(color: AppTheme.errorColor),
                  semanticsLabel: ' (required)',
                ),
            ],
          ),
          style: GoogleFonts.inter(
            color: AppTheme.textDark,
            fontSize: 12,
            fontWeight: FontWeight.w500,
            height: 16 / 12,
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
          style: GoogleFonts.inter(
            color: AppTheme.textDark,
            fontSize: 14,
            height: 20 / 14,
          ),
          decoration: InputDecoration(
            hintText: hintText,
            helperText: supportingText,
            errorMaxLines: 2,
            suffixIcon: suffixIcon,
            counterText: '',
            constraints: const BoxConstraints(minHeight: 52),
            contentPadding:
                const EdgeInsets.symmetric(horizontal: 16, vertical: 15),
            hintStyle: GoogleFonts.inter(
              color: AppTheme.textLight,
              fontSize: 14,
              height: 20 / 14,
            ),
            helperStyle: GoogleFonts.inter(
              color: AppTheme.textMuted,
              fontSize: 12,
              height: 16 / 12,
            ),
            errorStyle: GoogleFonts.inter(
              color: AppTheme.errorColor,
              fontSize: 12,
              height: 16 / 12,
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
  });

  final String label;
  final VoidCallback? onPressed;
  final bool loading;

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
            : Text(label),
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
      child: OutlinedButton(
        onPressed: onPressed,
        style: OutlinedButton.styleFrom(
          foregroundColor: AppTheme.brandText,
          side: const BorderSide(color: AppTheme.primaryTeal),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(12),
          ),
          textStyle: GoogleFonts.inter(
            fontSize: 14,
            fontWeight: FontWeight.w600,
          ),
        ),
        child: Text(label),
      ),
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
          backgroundColor: const Color(0xFFFEF2F2),
          foregroundColor: const Color(0xFFB91C1C),
          side: const BorderSide(color: AppTheme.errorColor),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(12),
          ),
          textStyle: GoogleFonts.inter(
            fontSize: 14,
            fontWeight: FontWeight.w600,
          ),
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
      height: 52,
      child: Row(
        children: [
          IconButton(
            onPressed: onBack,
            padding: EdgeInsets.zero,
            constraints: const BoxConstraints.tightFor(width: 24, height: 48),
            icon: const Icon(Icons.arrow_back_ios_new_rounded, size: 18),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Text(
              title,
              style: GoogleFonts.outfit(
                color: AppTheme.textDark,
                fontSize: 20,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
          if (trailing != null) trailing!,
        ],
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
      style: GoogleFonts.outfit(
        color: AppTheme.textDark,
        fontSize: 20,
        fontWeight: FontWeight.w600,
        height: 28 / 20,
      ),
    );
  }
}

class CareLinkStatusBadge extends StatelessWidget {
  const CareLinkStatusBadge({
    super.key,
    required this.label,
    this.backgroundColor = const Color(0xFFECFDF5),
    this.foregroundColor = const Color(0xFF16A34A),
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
    return Container(
      height: height,
      padding: const EdgeInsets.symmetric(horizontal: 10),
      decoration: BoxDecoration(
        color: backgroundColor,
        borderRadius: BorderRadius.circular(999),
      ),
      alignment: Alignment.center,
      child: Text(
        label,
        style: GoogleFonts.inter(
          color: foregroundColor,
          fontSize: fontSize,
          fontWeight: FontWeight.w600,
        ),
      ),
    );
  }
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
    return Material(
      color: AppTheme.surfaceColor,
      shape: RoundedRectangleBorder(
        side: const BorderSide(color: AppTheme.borderColor),
        borderRadius: BorderRadius.circular(16),
      ),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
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
                      color: const Color(0xFFE8F8F6),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    alignment: Alignment.center,
                    child: Icon(icon, size: 22, color: AppTheme.brandText),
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
                              style: GoogleFonts.inter(
                                color: AppTheme.textDark,
                                fontSize: 14,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ),
                          if (badge != null) ...[
                            const SizedBox(width: 8),
                            badge!,
                          ],
                        ],
                      ),
                      const SizedBox(height: 5),
                      Text(
                        subtitle,
                        style: GoogleFonts.inter(
                          color: AppTheme.textLight,
                          fontSize: 12,
                        ),
                      ),
                      const SizedBox(height: 5),
                      Text(
                        meta,
                        style: GoogleFonts.inter(
                          color: AppTheme.textMuted,
                          fontSize: 12,
                          fontWeight: FontWeight.w500,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class CareLinkBottomNavigation extends StatelessWidget {
  const CareLinkBottomNavigation({
    super.key,
    required this.activeIndex,
    required this.onSelected,
  });

  final int activeIndex;
  final ValueChanged<int> onSelected;

  static const _items = [
    (Icons.home_outlined, 'Home'),
    (Icons.description_outlined, 'Records'),
    (Icons.calendar_month_outlined, 'Appointments'),
    (Icons.person_outline, 'Profile'),
  ];

  @override
  Widget build(BuildContext context) {
    return Container(
      height: 68,
      padding: const EdgeInsets.all(7),
      decoration: BoxDecoration(
        color: AppTheme.surfaceColor,
        border: Border.all(color: AppTheme.borderColor),
        borderRadius: BorderRadius.circular(12),
        boxShadow: const [
          BoxShadow(
            color: Color(0x1410213A),
            offset: Offset(0, 1),
            blurRadius: 3,
          ),
        ],
      ),
      child: Row(
        children: List.generate(_items.length, (index) {
          final active = index == activeIndex;
          final item = _items[index];
          return Expanded(
            child: InkWell(
              onTap: () => onSelected(index),
              borderRadius: BorderRadius.circular(12),
              child: Container(
                height: 52,
                decoration: BoxDecoration(
                  color: active ? const Color(0xFFE8F8F6) : Colors.transparent,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Icon(
                      item.$1,
                      size: 20,
                      color: active ? AppTheme.brandText : AppTheme.textMuted,
                    ),
                    const SizedBox(height: 4),
                    FittedBox(
                      fit: BoxFit.scaleDown,
                      child: Text(
                        item.$2,
                        maxLines: 1,
                        style: GoogleFonts.inter(
                          color:
                              active ? AppTheme.brandText : AppTheme.textMuted,
                          fontSize: 11,
                          fontWeight:
                              active ? FontWeight.w600 : FontWeight.w500,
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
    );
  }
}
