import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'account_navigation.dart';
import 'account_ui.dart';
import '../network/api_failure.dart';

ThemeData _moduleTheme(ThemeData theme) {
  const background = Color(0xFFF8FAFC);
  final colors = theme.colorScheme.copyWith(
    primary: const Color(0xFF254E91),
    onPrimary: Colors.white,
    primaryContainer: const Color(0xFFDCE7FA),
    onPrimaryContainer: const Color(0xFF254E91),
    secondaryContainer: const Color(0xFFE6EDF8),
    onSecondaryContainer: const Color(0xFF254E91),
    surface: background,
    onSurface: const Color(0xFF1E293B),
    onSurfaceVariant: const Color(0xFF475569),
    outlineVariant: const Color(0xFFD6E0EF),
  );
  return theme.copyWith(
    colorScheme: colors,
    scaffoldBackgroundColor: background,
    appBarTheme: AppBarTheme(
      backgroundColor: background,
      foregroundColor: colors.onSurface,
      scrolledUnderElevation: 0,
    ),
    dialogTheme: theme.dialogTheme.copyWith(
      backgroundColor: background,
      insetPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 20),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(24)),
    ),
  );
}

Future<T?> showModuleDialog<T>(BuildContext context, WidgetBuilder builder) {
  final theme = _moduleTheme(Theme.of(context));
  return showDialog<T>(
    context: context,
    builder: (_) => Theme(
      data: theme,
      child: Builder(builder: builder),
    ),
  );
}

class HabitModulePage extends StatelessWidget {
  const HabitModulePage({
    super.key,
    required this.child,
    this.backTo,
    this.onRefresh,
    this.showNavigation = true,
  });

  final Widget child;
  final String? backTo;
  final Future<void> Function()? onRefresh;
  final bool showNavigation;

  @override
  Widget build(BuildContext context) {
    return Theme(
      data: _moduleTheme(Theme.of(context)),
      child: Scaffold(
        appBar: AppBar(
          automaticallyImplyLeading: false,
          leading: backTo == null
              ? null
              : BackButton(
                  onPressed: () {
                    if (context.canPop()) {
                      context.pop();
                    } else {
                      context.go(backTo!);
                    }
                  },
                ),
          titleSpacing: backTo == null ? 24 : 4,
          title: const HabitFlowMark(),
        ),
        body: PageBody(onRefresh: onRefresh, child: child),
        bottomNavigationBar: showNavigation
            ? const AccountNavigation(selected: AccountDestination.habits)
            : null,
      ),
    );
  }
}

class ModulePickerButton extends StatelessWidget {
  const ModulePickerButton({
    super.key,
    required this.label,
    required this.value,
    required this.onPressed,
    this.icon,
    this.errorText,
  });

  final String label;
  final String value;
  final VoidCallback? onPressed;
  final IconData? icon;
  final String? errorText;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(label, style: theme.textTheme.labelLarge),
        const SizedBox(height: 6),
        OutlinedButton(
          onPressed: onPressed,
          style: OutlinedButton.styleFrom(
            backgroundColor: Colors.white,
            side: BorderSide(
              color: errorText == null
                  ? theme.colorScheme.outlineVariant
                  : theme.colorScheme.error,
            ),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
            ),
          ),
          child: Row(
            children: [
              if (icon != null) ...[Icon(icon), const SizedBox(width: 12)],
              Expanded(child: Text(value, softWrap: true)),
              const Icon(Icons.expand_more_rounded),
            ],
          ),
        ),
        if (errorText != null)
          Padding(
            padding: const EdgeInsets.only(left: 12, top: 6),
            child: Semantics(
              liveRegion: true,
              child: Text(
                errorText!,
                style: theme.textTheme.bodySmall?.copyWith(
                  color: theme.colorScheme.error,
                ),
              ),
            ),
          ),
      ],
    );
  }
}

class ModuleTitle extends StatelessWidget {
  const ModuleTitle(this.title, {super.key, this.subtitle});

  final String title;
  final String? subtitle;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Semantics(
          header: true,
          child: Text(title, style: theme.textTheme.headlineMedium),
        ),
        if (subtitle != null) ...[
          const SizedBox(height: 6),
          Text(
            subtitle!,
            style: theme.textTheme.bodyMedium?.copyWith(
              color: theme.colorScheme.onSurfaceVariant,
            ),
          ),
        ],
      ],
    );
  }
}

class ModuleError extends StatelessWidget {
  const ModuleError(this.error, {super.key, this.onRetry});

  final Object error;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      FeedbackBanner(
        error is ApiFailure
            ? (error as ApiFailure).message
            : ApiFailure.unexpectedResponse.message,
        isError: true,
      ),
      if (onRetry != null) ...[
        const SizedBox(height: 12),
        OutlinedButton(onPressed: onRetry, child: const Text('Réessayer')),
      ],
    ],
  );
}

Future<bool> confirmModuleDeletion(
  BuildContext context, {
  required String title,
  required String message,
}) async =>
    await showModuleDialog<bool>(
      context,
      (context) => AlertDialog(
        scrollable: true,
        title: Text(title),
        content: Text(message),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(false),
            child: const Text('Annuler'),
          ),
          FilledButton(
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(context).colorScheme.error,
              foregroundColor: Theme.of(context).colorScheme.onError,
            ),
            onPressed: () => Navigator.of(context).pop(true),
            child: const Text('Supprimer'),
          ),
        ],
      ),
    ) ??
    false;
