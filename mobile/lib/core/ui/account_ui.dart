import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../network/api_failure.dart';

class HabitFlowMark extends StatelessWidget {
  const HabitFlowMark({super.key});

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Row(
      children: [
        Container(
          width: 44,
          height: 44,
          decoration: BoxDecoration(
            color: theme.colorScheme.primary,
            borderRadius: BorderRadius.circular(14),
          ),
          child: Icon(
            Icons.task_alt_rounded,
            color: theme.colorScheme.onPrimary,
            size: 25,
          ),
        ),
        const SizedBox(width: 12),
        Text('HabitFlow', style: theme.textTheme.titleLarge),
      ],
    );
  }
}

class PageBody extends StatelessWidget {
  const PageBody({
    super.key,
    required this.child,
    this.onRefresh,
    this.width = 520,
  });

  final Widget child;
  final Future<void> Function()? onRefresh;
  final double width;

  @override
  Widget build(BuildContext context) {
    final scroll = ListView(
      padding: const EdgeInsets.fromLTRB(24, 24, 24, 32),
      physics: onRefresh == null ? null : const AlwaysScrollableScrollPhysics(),
      children: [
        Center(
          child: ConstrainedBox(
            constraints: BoxConstraints(maxWidth: width),
            child: SizedBox(width: double.infinity, child: child),
          ),
        ),
      ],
    );
    final refresh = onRefresh;
    return SafeArea(
      top: false,
      child: refresh == null
          ? scroll
          : RefreshIndicator(onRefresh: refresh, child: scroll),
    );
  }
}

class AccountFormPage extends StatelessWidget {
  const AccountFormPage({
    super.key,
    required this.title,
    this.subtitle,
    this.backTo,
    required this.child,
  });

  final String title;
  final String? subtitle;
  final String? backTo;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Scaffold(
      appBar: backTo == null
          ? null
          : AppBar(leading: BackButton(onPressed: () => context.go(backTo!))),
      body: SafeArea(
        bottom: false,
        child: PageBody(
          width: 460,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const HabitFlowMark(),
              const SizedBox(height: 32),
              Text(title, style: theme.textTheme.headlineMedium),
              if (subtitle != null) ...[
                const SizedBox(height: 10),
                Text(
                  subtitle!,
                  style: theme.textTheme.bodyLarge?.copyWith(
                    color: theme.colorScheme.onSurfaceVariant,
                  ),
                ),
              ],
              const SizedBox(height: 28),
              child,
            ],
          ),
        ),
      ),
    );
  }
}

class FeedbackBanner extends StatelessWidget {
  const FeedbackBanner(this.message, {super.key, this.isError = false});

  final String message;
  final bool isError;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final foreground = isError
        ? colors.onErrorContainer
        : colors.onPrimaryContainer;
    return Semantics(
      liveRegion: true,
      child: Container(
        decoration: BoxDecoration(
          color: isError ? colors.errorContainer : colors.primaryContainer,
          borderRadius: BorderRadius.circular(14),
        ),
        padding: const EdgeInsets.all(14),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Icon(
              isError
                  ? Icons.error_outline_rounded
                  : Icons.info_outline_rounded,
              color: foreground,
              size: 21,
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Text(message, style: TextStyle(color: foreground)),
            ),
          ],
        ),
      ),
    );
  }
}

class LoadingView extends StatelessWidget {
  const LoadingView({super.key});

  @override
  Widget build(BuildContext context) {
    return const Center(
      child: CircularProgressIndicator(semanticsLabel: 'Chargement en cours'),
    );
  }
}

class ErrorView extends StatelessWidget {
  const ErrorView(this.error, {super.key, required this.onRetry});

  final Object error;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return PageBody(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          FeedbackBanner(
            error is ApiFailure
                ? (error as ApiFailure).message
                : ApiFailure.unexpectedResponse.message,
            isError: true,
          ),
          const SizedBox(height: 16),
          OutlinedButton(onPressed: onRetry, child: const Text('Réessayer')),
        ],
      ),
    );
  }
}

class ActionForm extends StatefulWidget {
  const ActionForm({
    super.key,
    required this.fields,
    required this.submitLabel,
    required this.onSubmit,
    this.alternativeLabel,
    this.onAlternative,
    this.submitEnabled = true,
    this.destructive = false,
    this.hideFailure,
  });

  final List<Widget> fields;
  final String submitLabel;
  final Future<void> Function() onSubmit;
  final String? alternativeLabel;
  final Future<void> Function()? onAlternative;
  final bool submitEnabled;
  final bool destructive;
  final bool Function(ApiFailure)? hideFailure;

  @override
  State<ActionForm> createState() => _ActionFormState();
}

class _ActionFormState extends State<ActionForm> {
  final _form = GlobalKey<FormState>();
  bool _working = false;
  ApiFailure? _failure;

  Future<void> _submit({bool alternative = false}) async {
    if (_working) return;
    if (!alternative && !(_form.currentState?.validate() ?? false)) {
      setState(() => _failure = null);
      return;
    }
    FocusScope.of(context).unfocus();
    setState(() {
      _working = true;
      _failure = null;
    });
    try {
      if (alternative) {
        await widget.onAlternative?.call();
      } else {
        await widget.onSubmit();
      }
    } on ApiFailure catch (error) {
      if (mounted) setState(() => _failure = error);
    } finally {
      if (mounted) setState(() => _working = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    final failure = _failure;
    return AutofillGroup(
      onDisposeAction: AutofillContextAction.cancel,
      child: Form(
        key: _form,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (failure != null &&
                !(widget.hideFailure?.call(failure) ?? false)) ...[
              FeedbackBanner(failure.message, isError: true),
              const SizedBox(height: 16),
            ],
            for (final field in widget.fields)
              Padding(
                padding: const EdgeInsets.only(bottom: 16),
                child: AbsorbPointer(absorbing: _working, child: field),
              ),
            FilledButton(
              onPressed: _working || !widget.submitEnabled ? null : _submit,
              style: widget.destructive
                  ? FilledButton.styleFrom(
                      backgroundColor: colors.error,
                      foregroundColor: colors.onError,
                    )
                  : null,
              child: Text(widget.submitLabel),
            ),
            if (_working) ...[
              const SizedBox(height: 10),
              const LinearProgressIndicator(semanticsLabel: 'Envoi en cours'),
            ],
            if (widget.onAlternative != null &&
                widget.alternativeLabel != null) ...[
              const SizedBox(height: 12),
              OutlinedButton(
                onPressed: _working ? null : () => _submit(alternative: true),
                child: Text(widget.alternativeLabel!),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class PasswordField extends StatefulWidget {
  const PasswordField({
    super.key,
    required this.controller,
    required this.label,
    this.minLength = 8,
    this.newPassword = false,
    this.matches,
  });

  final TextEditingController controller;
  final String label;
  final int minLength;
  final bool newPassword;
  final TextEditingController? matches;

  @override
  State<PasswordField> createState() => _PasswordFieldState();
}

class _PasswordFieldState extends State<PasswordField> {
  bool _hidden = true;

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: widget.controller,
      obscureText: _hidden,
      autocorrect: false,
      enableSuggestions: false,
      keyboardType: TextInputType.visiblePassword,
      autofillHints: [
        widget.newPassword ? AutofillHints.newPassword : AutofillHints.password,
      ],
      decoration: InputDecoration(
        labelText: widget.label,
        suffixIcon: IconButton(
          tooltip: _hidden
              ? 'Afficher le mot de passe'
              : 'Masquer le mot de passe',
          onPressed: () => setState(() => _hidden = !_hidden),
          icon: Icon(
            _hidden ? Icons.visibility_outlined : Icons.visibility_off_outlined,
          ),
        ),
      ),
      validator: (value) {
        if (value == null || value.isEmpty) return 'Saisissez le mot de passe.';
        if (value.length < widget.minLength) {
          return 'Utilisez au moins ${widget.minLength} caractères.';
        }
        if (widget.matches != null && value != widget.matches!.text) {
          return 'Les mots de passe doivent correspondre.';
        }
        return null;
      },
    );
  }
}

String? requireText(String? value) =>
    value == null || value.trim().isEmpty ? 'Ce champ est obligatoire.' : null;

void showConfirmation(BuildContext context, String message) {
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(message)));
}
