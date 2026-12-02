import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_ui.dart';
import '../application/session_controller.dart';

class SignInPage extends ConsumerStatefulWidget {
  const SignInPage({super.key});

  @override
  ConsumerState<SignInPage> createState() => _SignInPageState();
}

class _SignInPageState extends ConsumerState<SignInPage> {
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _accountLocks = <String, DateTime>{};
  DateTime? _limitedUntil;
  DateTime? _googleRetryUntil;
  Timer? _timer;

  @override
  void dispose() {
    _timer?.cancel();
    _email.dispose();
    _password.dispose();
    super.dispose();
  }

  int _secondsLeft(DateTime? until) {
    final milliseconds = until?.difference(DateTime.now()).inMilliseconds ?? 0;
    return milliseconds <= 0 ? 0 : (milliseconds + 999) ~/ 1000;
  }

  void _showDelay(ApiFailure failure, {String? email}) {
    final delay = failure.retryAfter;
    if (!mounted ||
        !failure.isLoginThrottled ||
        delay == null ||
        delay <= Duration.zero) {
      return;
    }
    final until = DateTime.now().add(delay);
    setState(() {
      if (email == null) {
        _googleRetryUntil = until;
      } else if (failure.statusCode == 429) {
        _limitedUntil = until;
      } else {
        _accountLocks[email] = until;
      }
    });
    _timer ??= Timer.periodic(const Duration(seconds: 1), (timer) {
      setState(() {
        _accountLocks.removeWhere((_, until) => _secondsLeft(until) == 0);
        if (_secondsLeft(_limitedUntil) == 0) _limitedUntil = null;
        if (_secondsLeft(_googleRetryUntil) == 0) _googleRetryUntil = null;
        if (_accountLocks.isEmpty &&
            _limitedUntil == null &&
            _googleRetryUntil == null) {
          timer.cancel();
          _timer = null;
        }
      });
    });
  }

  String _clock(int seconds) {
    final minutes = (seconds ~/ 60).toString().padLeft(2, '0');
    final rest = (seconds % 60).toString().padLeft(2, '0');
    return '$minutes:$rest';
  }

  @override
  Widget build(BuildContext context) {
    final session = ref.watch(sessionProvider);
    final googleAvailable = ref.watch(googleIdentityProvider) != null;
    final limit = _secondsLeft(_limitedUntil);
    final lock = _secondsLeft(_accountLocks[_email.text.trim()]);
    final googleDelay = _secondsLeft(_googleRetryUntil);
    final remaining = limit > lock ? limit : lock;
    return AccountFormPage(
      title: 'Connexion',
      subtitle: 'Connectez-vous à votre compte HabitFlow.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (session.notice case final notice?) ...[
            FeedbackBanner(notice),
            const SizedBox(height: 16),
          ],
          if (remaining > 0) ...[
            FeedbackBanner(
              limit > 0
                  ? 'Trop de requêtes. Réessayez dans ${_clock(remaining)}.'
                  : 'Compte temporairement verrouillé. Réessayez dans ${_clock(remaining)}.',
              isError: true,
            ),
            const SizedBox(height: 16),
          ],
          if (googleDelay > 0) ...[
            FeedbackBanner(
              'Réessayez avec ce compte Google dans ${_clock(googleDelay)}.',
              isError: true,
            ),
            const SizedBox(height: 16),
          ],
          ActionForm(
            fields: [
              _EmailField(_email, onChanged: (_) => setState(() {})),
              PasswordField(controller: _password, label: 'Mot de passe'),
            ],
            submitLabel: 'Se connecter',
            submitEnabled: remaining == 0,
            hideFailure: (failure) =>
                failure.isLoginThrottled &&
                (failure.retryAfter ?? Duration.zero) > Duration.zero,
            onSubmit: () async {
              final email = _email.text.trim();
              try {
                await session.signIn(email, _password.text);
                if (session.phase == SessionPhase.signedIn) {
                  TextInput.finishAutofillContext();
                }
              } on ApiFailure catch (error) {
                _showDelay(error, email: email);
                rethrow;
              }
            },
            alternativeLabel: googleAvailable ? 'Continuer avec Google' : null,
            onAlternative: googleAvailable
                ? () async {
                    try {
                      await session.signInWithGoogle();
                    } on ApiFailure catch (error) {
                      _showDelay(error);
                      rethrow;
                    }
                  }
                : null,
          ),
          const SizedBox(height: 8),
          TextButton(
            onPressed: () => context.go('/connexion/mot-de-passe-oublie'),
            child: const Text('Mot de passe oublié ?'),
          ),
          const Divider(height: 28),
          OutlinedButton(
            onPressed: () => context.go('/connexion/inscription'),
            child: const Text('Créer un compte'),
          ),
          TextButton(
            onPressed: () => context.go('/connexion/activation'),
            child: const Text('Activer mon compte'),
          ),
        ],
      ),
    );
  }
}

class SignUpPage extends ConsumerStatefulWidget {
  const SignUpPage({super.key});

  @override
  ConsumerState<SignUpPage> createState() => _SignUpPageState();
}

class _SignUpPageState extends ConsumerState<SignUpPage> {
  final _first = TextEditingController();
  final _last = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();

  @override
  void dispose() {
    _first.dispose();
    _last.dispose();
    _email.dispose();
    _password.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AccountFormPage(
      title: 'Créer un compte',
      subtitle: 'Un code d’activation sera envoyé à votre adresse e-mail.',
      backTo: '/connexion',
      child: ActionForm(
        fields: [
          TextFormField(
            controller: _first,
            textCapitalization: TextCapitalization.words,
            textInputAction: TextInputAction.next,
            autofillHints: const [AutofillHints.givenName],
            decoration: const InputDecoration(labelText: 'Prénom'),
            validator: requireText,
          ),
          TextFormField(
            controller: _last,
            textCapitalization: TextCapitalization.words,
            textInputAction: TextInputAction.next,
            autofillHints: const [AutofillHints.familyName],
            decoration: const InputDecoration(labelText: 'Nom'),
            validator: requireText,
          ),
          _EmailField(_email),
          PasswordField(
            controller: _password,
            label: 'Mot de passe',
            newPassword: true,
          ),
        ],
        submitLabel: 'S’inscrire',
        onSubmit: () async {
          await ref
              .read(authApiProvider)
              .register(
                firstname: _first.text.trim(),
                lastname: _last.text.trim(),
                email: _email.text.trim(),
                password: _password.text,
              );
          if (!context.mounted) return;
          TextInput.finishAutofillContext();
          context.go('/connexion/activation', extra: true);
        },
      ),
    );
  }
}

class ActivationPage extends ConsumerStatefulWidget {
  const ActivationPage({super.key, this.afterRegistration = false});

  final bool afterRegistration;

  @override
  ConsumerState<ActivationPage> createState() => _ActivationPageState();
}

class _ActivationPageState extends ConsumerState<ActivationPage> {
  final _code = TextEditingController();

  @override
  void dispose() {
    _code.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AccountFormPage(
      title: 'Activer votre compte',
      subtitle:
          'Saisissez le code d’activation à six chiffres reçu par e-mail.',
      backTo: '/connexion',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (widget.afterRegistration) ...[
            const FeedbackBanner(
              'Inscription reçue. Consultez votre boîte e-mail.',
            ),
            const SizedBox(height: 16),
          ],
          ActionForm(
            fields: [_CodeField(_code)],
            submitLabel: 'Activer le compte',
            onSubmit: () async {
              await ref.read(authApiProvider).activate(_code.text);
              if (!context.mounted) return;
              showConfirmation(
                context,
                'Compte activé. Vous pouvez vous connecter.',
              );
              context.go('/connexion');
            },
          ),
        ],
      ),
    );
  }
}

class ForgotPasswordPage extends ConsumerStatefulWidget {
  const ForgotPasswordPage({super.key});

  @override
  ConsumerState<ForgotPasswordPage> createState() => _ForgotPasswordPageState();
}

class _ForgotPasswordPageState extends ConsumerState<ForgotPasswordPage> {
  final _email = TextEditingController();

  @override
  void dispose() {
    _email.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AccountFormPage(
      title: 'Mot de passe oublié',
      subtitle: 'Demandez un code pour réinitialiser votre mot de passe.',
      backTo: '/connexion',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ActionForm(
            fields: [_EmailField(_email)],
            submitLabel: 'Demander un code',
            onSubmit: () async {
              await ref
                  .read(authApiProvider)
                  .forgotPassword(_email.text.trim());
              if (context.mounted) {
                context.go(
                  '/connexion/mot-de-passe-oublie/reinitialisation',
                  extra: true,
                );
              }
            },
          ),
          const SizedBox(height: 8),
          TextButton(
            onPressed: () =>
                context.go('/connexion/mot-de-passe-oublie/reinitialisation'),
            child: const Text('J’ai déjà un code'),
          ),
        ],
      ),
    );
  }
}

class ResetPasswordPage extends ConsumerStatefulWidget {
  const ResetPasswordPage({super.key, this.afterRequest = false});

  final bool afterRequest;

  @override
  ConsumerState<ResetPasswordPage> createState() => _ResetPasswordPageState();
}

class _ResetPasswordPageState extends ConsumerState<ResetPasswordPage> {
  final _code = TextEditingController();
  final _password = TextEditingController();
  final _confirm = TextEditingController();

  @override
  void dispose() {
    _code.dispose();
    _password.dispose();
    _confirm.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AccountFormPage(
      title: 'Réinitialiser le mot de passe',
      subtitle:
          'Saisissez votre code à six chiffres et choisissez un mot de passe.',
      backTo: '/connexion/mot-de-passe-oublie',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (widget.afterRequest) ...[
            const FeedbackBanner(
              'Si un compte correspond à cette adresse, un code vous a été envoyé.',
            ),
            const SizedBox(height: 16),
          ],
          ActionForm(
            fields: [
              _CodeField(_code),
              PasswordField(
                controller: _password,
                label: 'Nouveau mot de passe',
                newPassword: true,
              ),
              PasswordField(
                controller: _confirm,
                label: 'Confirmer le mot de passe',
                newPassword: true,
                matches: _password,
              ),
            ],
            submitLabel: 'Réinitialiser le mot de passe',
            onSubmit: () async {
              await ref
                  .read(authApiProvider)
                  .resetPassword(_code.text, _password.text);
              if (!context.mounted) return;
              showConfirmation(
                context,
                'Mot de passe réinitialisé. Vous pouvez vous connecter.',
              );
              context.go('/connexion');
            },
          ),
        ],
      ),
    );
  }
}

class _EmailField extends StatelessWidget {
  const _EmailField(this.controller, {this.onChanged});

  final TextEditingController controller;
  final ValueChanged<String>? onChanged;

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: controller,
      keyboardType: TextInputType.emailAddress,
      textInputAction: TextInputAction.next,
      autofillHints: const [AutofillHints.email],
      autocorrect: false,
      onChanged: onChanged,
      decoration: const InputDecoration(labelText: 'Adresse e-mail'),
      validator: (value) {
        final email = value?.trim() ?? '';
        return RegExp(r'^[^\s@]+@[^\s@]+$').hasMatch(email)
            ? null
            : 'Saisissez une adresse e-mail valide.';
      },
    );
  }
}

class _CodeField extends StatelessWidget {
  const _CodeField(this.controller);

  final TextEditingController controller;

  @override
  Widget build(BuildContext context) {
    return TextFormField(
      controller: controller,
      keyboardType: TextInputType.number,
      textInputAction: TextInputAction.next,
      autofillHints: const [AutofillHints.oneTimeCode],
      inputFormatters: [FilteringTextInputFormatter.digitsOnly],
      maxLength: 6,
      decoration: const InputDecoration(labelText: 'Code à six chiffres'),
      validator: (value) =>
          value?.length == 6 ? null : 'Saisissez les six chiffres du code.',
    );
  }
}

class SessionPage extends ConsumerWidget {
  const SessionPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    if (session.phase == SessionPhase.checking) {
      return const Scaffold(body: LoadingView());
    }
    return AccountFormPage(
      title: 'Session HabitFlow',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          FeedbackBanner(
            session.restoreError?.message ?? ApiFailure.sessionExpired.message,
            isError: true,
          ),
          const SizedBox(height: 16),
          FilledButton(
            onPressed: session.restore,
            child: const Text('Réessayer'),
          ),
          TextButton(
            onPressed: session.signOut,
            child: const Text('Se déconnecter'),
          ),
        ],
      ),
    );
  }
}
