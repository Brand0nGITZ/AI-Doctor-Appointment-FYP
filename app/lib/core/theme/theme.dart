import 'package:flutter/material.dart';

/// Klinik Appointment Card palette. Every visit is a card you can hold: card
/// stock on a Clinic Mint ground, deep teal header bands, stamped status.
class AppTheme {
  // Ink and ground.
  static const Color primaryColor = Color(0xFF123A3A);
  static const Color textDark = Color(0xFF123A3A);
  static const Color textLight = Color(0xFF4A6262);
  // Placeholder and tertiary text; 4.8:1 on card stock.
  static const Color textMuted = Color(0xFF5E7474);
  static const Color backgroundColor = Color(0xFFE8F1EE);
  static const Color surfaceColor = Color(0xFFFAFBF8);
  static const Color borderColor = Color(0xFFD9E2DE);
  static const Color dividerSoft = Color(0xFFE1EAE6);

  // Teal: deep teal carries bands, filled buttons and teal text; logo teal is
  // for the logo, icons and accents only, never behind small white text.
  static const Color brandText = Color(0xFF00756C);
  static const Color deepTeal = Color(0xFF00756C);
  static const Color primaryTeal = Color(0xFF009C8F);
  static const Color accentColor = Color(0xFF00756C);
  static const Color tealWash = Color(0xFFE3F1EE);
  static const Color tealIndicator = Color(0xFFCDEBE5);

  // Status inks for stamps and notices.
  static const Color amberInk = Color(0xFF8A5A00);
  static const Color amberWash = Color(0xFFFFF1D6);
  static const Color redInk = Color(0xFFB4232C);
  static const Color redWash = Color(0xFFFBECEC);
  static const Color mutedBand = Color(0xFF4A6262);

  static const Color errorColor = redInk;
  static const Color warningColor = amberInk;
  static const Color infoColor = deepTeal;

  static ThemeData get lightTheme {
    const scheme = ColorScheme.light(
      primary: deepTeal,
      onPrimary: Colors.white,
      primaryContainer: tealIndicator,
      onPrimaryContainer: textDark,
      secondary: primaryTeal,
      onSecondary: Colors.white,
      surface: surfaceColor,
      onSurface: textDark,
      onSurfaceVariant: textLight,
      surfaceContainerHighest: Color(0xFFDDE8E4),
      outline: borderColor,
      outlineVariant: dividerSoft,
      error: redInk,
      onError: Colors.white,
      brightness: Brightness.light,
    );
    final base = ThemeData(
      useMaterial3: true,
      colorScheme: scheme,
      fontFamily: AppType.reading,
    );
    final rounded12 = RoundedRectangleBorder(
      borderRadius: BorderRadius.circular(12),
    );
    return base.copyWith(
      scaffoldBackgroundColor: backgroundColor,
      dividerColor: borderColor,
      dividerTheme: const DividerThemeData(
        color: dividerSoft,
        thickness: 1,
        space: 1,
      ),
      textTheme: base.textTheme
          .apply(
            fontFamily: AppType.reading,
            bodyColor: textDark,
            displayColor: textDark,
          )
          .copyWith(
            displayLarge: AppType.text(
              fontSize: 32,
              fontWeight: FontWeight.w700,
              color: textDark,
            ),
            titleLarge: AppType.text(
              fontSize: 22,
              fontWeight: FontWeight.w700,
              color: textDark,
            ),
            bodyLarge: AppType.text(fontSize: 16, color: textDark),
            bodyMedium: AppType.text(fontSize: 15, color: textLight),
          ),
      appBarTheme: AppBarTheme(
        backgroundColor: backgroundColor,
        surfaceTintColor: Colors.transparent,
        elevation: 0,
        scrolledUnderElevation: 0,
        centerTitle: false,
        iconTheme: const IconThemeData(color: textDark),
        titleTextStyle: AppType.text(
          color: textDark,
          fontSize: 20,
          fontWeight: FontWeight.w700,
        ),
      ),
      cardTheme: CardThemeData(
        color: surfaceColor,
        surfaceTintColor: Colors.transparent,
        elevation: 0,
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          side: const BorderSide(color: borderColor),
          borderRadius: BorderRadius.circular(16),
        ),
      ),
      elevatedButtonTheme: ElevatedButtonThemeData(
        style: ElevatedButton.styleFrom(
          backgroundColor: deepTeal,
          foregroundColor: Colors.white,
          disabledBackgroundColor: const Color(0xFFC9D6D2),
          disabledForegroundColor: textLight,
          elevation: 0,
          minimumSize: const Size(48, 48),
          padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 14),
          shape: rounded12,
          textStyle: AppType.text(fontSize: 16, fontWeight: FontWeight.w700),
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          backgroundColor: deepTeal,
          foregroundColor: Colors.white,
          minimumSize: const Size(48, 48),
          shape: rounded12,
          textStyle: AppType.text(fontSize: 16, fontWeight: FontWeight.w700),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          foregroundColor: deepTeal,
          backgroundColor: surfaceColor,
          minimumSize: const Size(48, 48),
          side: const BorderSide(color: deepTeal),
          shape: rounded12,
          textStyle: AppType.text(fontSize: 16, fontWeight: FontWeight.w700),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(
          foregroundColor: deepTeal,
          minimumSize: const Size(48, 48),
          textStyle: AppType.text(fontSize: 15, fontWeight: FontWeight.w700),
        ),
      ),
      chipTheme: ChipThemeData(
        backgroundColor: surfaceColor,
        selectedColor: deepTeal,
        side: const BorderSide(color: borderColor),
        labelStyle: AppType.text(fontSize: 15, fontWeight: FontWeight.w700),
        shape: const StadiumBorder(),
      ),
      snackBarTheme: SnackBarThemeData(
        backgroundColor: textDark,
        contentTextStyle: AppType.text(fontSize: 15, color: Colors.white),
        actionTextColor: tealIndicator,
        behavior: SnackBarBehavior.floating,
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: surfaceColor,
        surfaceTintColor: Colors.transparent,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        titleTextStyle: AppType.text(
          fontSize: 20,
          fontWeight: FontWeight.w700,
          color: textDark,
        ),
        contentTextStyle: AppType.text(fontSize: 15, color: textLight),
      ),
      bottomSheetTheme: const BottomSheetThemeData(
        backgroundColor: surfaceColor,
        surfaceTintColor: Colors.transparent,
      ),
      progressIndicatorTheme: const ProgressIndicatorThemeData(
        color: deepTeal,
        linearTrackColor: dividerSoft,
      ),
      textSelectionTheme: const TextSelectionThemeData(
        cursorColor: deepTeal,
        selectionColor: tealIndicator,
        selectionHandleColor: deepTeal,
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: Colors.white,
        contentPadding: const EdgeInsets.symmetric(
          horizontal: 16,
          vertical: 16,
        ),
        hintStyle: AppType.text(fontSize: 16, color: textMuted),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: borderColor),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: borderColor),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: deepTeal, width: 2),
        ),
        errorBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: redInk),
        ),
        focusedErrorBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: const BorderSide(color: redInk, width: 2),
        ),
      ),
    );
  }
}

/// The two bundled faces: Atkinson Hyperlegible for all reading, Overpass Mono
/// for times, dates, references, queue numbers and amounts.
class AppType {
  static const String reading = 'AtkinsonHyperlegible';
  static const String monoFamily = 'OverpassMono';

  static TextStyle text({
    double? fontSize,
    FontWeight? fontWeight,
    Color? color,
    double? height,
    double? letterSpacing,
    FontStyle? fontStyle,
    TextDecoration? decoration,
    Color? decorationColor,
  }) {
    return TextStyle(
      fontFamily: reading,
      fontSize: fontSize,
      fontWeight: fontWeight,
      color: color,
      height: height,
      letterSpacing: letterSpacing,
      fontStyle: fontStyle,
      decoration: decoration,
      decorationColor: decorationColor,
    );
  }

  /// Overpass Mono is a variable font, so the weight is set on its axis too.
  static TextStyle mono({
    double? fontSize,
    FontWeight fontWeight = FontWeight.w600,
    Color? color,
    double? height,
    double? letterSpacing,
    TextDecoration? decoration,
    Color? decorationColor,
  }) {
    return TextStyle(
      fontFamily: monoFamily,
      fontSize: fontSize,
      fontWeight: fontWeight,
      fontVariations: [FontVariation('wght', fontWeight.value.toDouble())],
      color: color,
      height: height,
      letterSpacing: letterSpacing,
      decoration: decoration,
      decorationColor: decorationColor,
      fontFeatures: const [FontFeature.tabularFigures()],
    );
  }
}
