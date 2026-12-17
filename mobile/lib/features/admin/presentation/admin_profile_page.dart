import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/ui/account_ui.dart';
import '../../authentication/application/session_controller.dart';
import '../../profile/data/profile_api.dart';
import 'admin_ui.dart';

class AdminProfilePage extends ConsumerWidget {
  const AdminProfilePage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return AdminScaffold(
      index: 2,
      title: 'Mon profil',
      subtitle: 'Compte et préférences personnelles.',
      children: ref
          .watch(profileProvider)
          .when(
            loading: () => const [LoadingView()],
            error: (e, _) => [
              SizedBox(
                height: 240,
                child: ErrorView(
                  e,
                  onRetry: () => ref.invalidate(profileProvider),
                ),
              ),
            ],
            data: (user) => [_ProfileForm(key: ValueKey(user.id), user: user)],
          ),
    );
  }
}

class _ProfileForm extends ConsumerStatefulWidget {
  const _ProfileForm({super.key, required this.user});

  final UserProfile user;

  @override
  ConsumerState<_ProfileForm> createState() => _ProfileFormState();
}

class _ProfileFormState extends ConsumerState<_ProfileForm> {
  late final TextEditingController _first;
  late final TextEditingController _last;
  var _saving = false;

  @override
  void initState() {
    super.initState();
    final parts = widget.user.fullName.trim().split(RegExp(r'\s+'));
    _first = TextEditingController(text: parts.first);
    _last = TextEditingController(text: parts.skip(1).join(' '));
  }

  @override
  void dispose() {
    _first.dispose();
    _last.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    final first = _first.text.trim();
    final last = _last.text.trim();
    if (first.isEmpty || last.isEmpty) {
      showConfirmation(context, 'Renseignez le prénom et le nom.');
      return;
    }
    setState(() => _saving = true);
    await runAdminAction(context, () async {
      await ref.read(profileApiProvider).updateProfile(first, last);
      ref.invalidate(profileProvider);
    }, success: 'Profil mis à jour.');
    if (mounted) setState(() => _saving = false);
  }

  Widget _label(String text) => Padding(
    padding: const EdgeInsets.only(top: 16, bottom: 6),
    child: Text(text, style: const TextStyle(fontSize: 12, color: muted)),
  );

  @override
  Widget build(BuildContext context) {
    final user = widget.user;
    final initial = user.fullName.trim().isEmpty
        ? '?'
        : user.fullName.trim()[0].toUpperCase();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            color: Colors.white,
            border: Border.all(color: line),
            borderRadius: BorderRadius.circular(20),
          ),
          child: Row(
            children: [
              CircleAvatar(
                radius: 24,
                backgroundColor: mist,
                child: Text(
                  initial,
                  style: const TextStyle(
                    fontWeight: FontWeight.w800,
                    color: ink,
                  ),
                ),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      user.fullName,
                      style: const TextStyle(
                        fontWeight: FontWeight.w800,
                        fontSize: 16,
                        color: ink,
                      ),
                    ),
                    Text(
                      user.email,
                      style: const TextStyle(fontSize: 12, color: muted),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        _label('Prénom'),
        TextField(
          controller: _first,
          textCapitalization: TextCapitalization.words,
          decoration: const InputDecoration(
            prefixIcon: Icon(Icons.person_outline),
          ),
        ),
        _label('Nom'),
        TextField(
          controller: _last,
          textCapitalization: TextCapitalization.words,
          decoration: const InputDecoration(
            prefixIcon: Icon(Icons.person_outline),
          ),
        ),
        const SizedBox(height: 16),
        AdminTile(
          icon: Icons.lock_outline,
          title: 'Mot de passe',
          trailing: const Icon(Icons.chevron_right, color: ink),
          onTap: () => context.go('/profil/mot-de-passe'),
        ),
        const SizedBox(height: 16),
        FilledButton(
          onPressed: _saving ? null : _save,
          child: const Text('Enregistrer le profil'),
        ),
        const SizedBox(height: 8),
        OutlinedButton(
          onPressed: () async {
            if (await confirm(context, 'Se déconnecter ?', 'Quitter')) {
              await ref
                  .read(sessionProvider)
                  .signOut(confirmation: 'Vous êtes déconnecté.');
            }
          },
          child: const Text('Se déconnecter'),
        ),
      ],
    );
  }
}
