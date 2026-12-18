import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:habitflow/features/notifications/presentation/push_service.dart';

import '../../../core/ui/account_navigation.dart';
import '../../../core/ui/account_ui.dart';
import '../../authentication/application/session_controller.dart';
import '../data/profile_api.dart';

class ProfilePage extends ConsumerWidget {
  const ProfilePage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final session = ref.watch(sessionProvider);
    final profile = ref.watch(profileProvider);
    return Scaffold(
      appBar: AppBar(title: const Text('Profil')),
      bottomNavigationBar: session.isClient
          ? const AccountNavigation(selected: AccountDestination.profile)
          : null,
      body: profile.when(
        loading: () => const LoadingView(),
        error: (error, _) => Column(
          children: [
            Expanded(
              child: ErrorView(
                error,
                onRetry: () => ref.invalidate(profileProvider),
              ),
            ),
            Padding(
              padding: const EdgeInsets.all(16),
              child: TextButton(
                onPressed: session.signOut,
                child: const Text('Se déconnecter'),
              ),
            ),
          ],
        ),
        data: (user) => PageBody(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              _ProfileHeader(user: user),
              const SizedBox(height: 24),
              Card(
                child: Column(
                  children: [
                    _ProfileLink(
                      icon: Icons.edit_outlined,
                      label: 'Modifier le profil',
                      route: '/profil/modifier',
                    ),
                    if (session.isClient)
                      _ProfileLink(
                        icon: Icons.photo_camera_outlined,
                        label: 'Modifier la photo',
                        route: '/profil/photo',
                      ),
                    _ProfileLink(
                      icon: Icons.lock_outline_rounded,
                      label: 'Modifier le mot de passe',
                      route: '/profil/mot-de-passe',
                    ),
                    if (session.isClient)
                      _ProfileLink(
                        icon: Icons.tune_rounded,
                        label: 'Préférences de notifications',
                        route: '/profil/preferences',
                      ),
                  ],
                ),
              ),
              const SizedBox(height: 24),

              OutlinedButton.icon(
                onPressed: () async {
                  await ref.read(pushServiceProvider).unregister();
                  await session.signOut(confirmation: 'Vous êtes déconnecté.');
                },
                icon: const Icon(Icons.logout_rounded),
                label: const Text('Se déconnecter'),
              ),

              TextButton(
                onPressed: () => context.go('/profil/supprimer'),
                style: TextButton.styleFrom(
                  foregroundColor: Theme.of(context).colorScheme.error,
                ),
                child: const Text('Supprimer mon compte'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ProfileHeader extends StatelessWidget {
  const _ProfileHeader({required this.user});

  final UserProfile user;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final initials = user.fullName
        .trim()
        .split(RegExp(r'\s+'))
        .where((part) => part.isNotEmpty)
        .take(2)
        .map((part) => part.characters.first.toUpperCase())
        .join();
    final fallback = Center(
      child: initials.isEmpty
          ? Icon(Icons.person_outline, color: colors.onSurface)
          : Text(initials, style: theme.textTheme.headlineSmall),
    );
    final picture = _photoUrl(user.profilePicture);
    return Container(
      decoration: BoxDecoration(
        color: colors.primaryContainer,
        borderRadius: BorderRadius.circular(24),
      ),
      padding: const EdgeInsets.all(24),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          ClipOval(
            child: ColoredBox(
              color: colors.surface,
              child: SizedBox.square(
                dimension: 68,
                child: picture == null
                    ? fallback
                    : Image.network(
                        picture.toString(),
                        fit: BoxFit.cover,
                        cacheWidth: 256,
                        semanticLabel: 'Photo de profil',
                        errorBuilder: (_, _, _) => fallback,
                      ),
              ),
            ),
          ),
          const SizedBox(height: 16),
          Text(user.fullName, style: theme.textTheme.headlineSmall),
          const SizedBox(height: 4),
          Text(
            user.email,
            style: theme.textTheme.bodyLarge?.copyWith(
              color: colors.onPrimaryContainer,
            ),
          ),
        ],
      ),
    );
  }
}

class _ProfileLink extends StatelessWidget {
  const _ProfileLink({
    required this.icon,
    required this.label,
    required this.route,
  });

  final IconData icon;
  final String label;
  final String route;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      leading: Icon(icon),
      title: Text(label),
      trailing: const Icon(Icons.chevron_right),
      onTap: () => context.go(route),
    );
  }
}

class EditProfilePage extends ConsumerWidget {
  const EditProfilePage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final profile = ref.watch(profileProvider);
    return _ProfileEditor(
      title: 'Modifier le profil',
      child: profile.when(
        loading: () => const LoadingView(),
        error: (error, _) =>
            ErrorView(error, onRetry: () => ref.invalidate(profileProvider)),
        data: (user) => PageBody(
          child: _EditNameForm(key: ValueKey(user.id), user: user),
        ),
      ),
    );
  }
}

class _EditNameForm extends ConsumerStatefulWidget {
  const _EditNameForm({super.key, required this.user});

  final UserProfile user;

  @override
  ConsumerState<_EditNameForm> createState() => _EditNameFormState();
}

class _EditNameFormState extends ConsumerState<_EditNameForm> {
  final _first = TextEditingController();
  final _last = TextEditingController();

  @override
  void dispose() {
    _first.dispose();
    _last.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ActionForm(
      fields: [
        Text('Nom affiché · ${widget.user.fullName}'),
        TextFormField(
          controller: _first,
          textCapitalization: TextCapitalization.words,
          textInputAction: TextInputAction.next,
          decoration: const InputDecoration(labelText: 'Prénom'),
          validator: requireText,
        ),
        TextFormField(
          controller: _last,
          textCapitalization: TextCapitalization.words,
          decoration: const InputDecoration(labelText: 'Nom'),
          validator: requireText,
        ),
      ],
      submitLabel: 'Enregistrer',
      onSubmit: () async {
        await ref
            .read(profileApiProvider)
            .updateProfile(_first.text.trim(), _last.text.trim());
        if (!context.mounted) return;
        ref.invalidate(profileProvider);
        showConfirmation(context, 'Profil mis à jour.');
        context.go('/profil');
      },
    );
  }
}

class EditPicturePage extends ConsumerStatefulWidget {
  const EditPicturePage({super.key});

  @override
  ConsumerState<EditPicturePage> createState() => _EditPicturePageState();
}

class _EditPicturePageState extends ConsumerState<EditPicturePage> {
  final _url = TextEditingController();

  @override
  void dispose() {
    _url.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return _ProfileEditor(
      title: 'Modifier la photo',
      child: PageBody(
        child: ActionForm(
          fields: [
            const Text('Collez l’URL HTTPS d’une photo déjà hébergée.'),
            TextFormField(
              controller: _url,
              keyboardType: TextInputType.url,
              autocorrect: false,
              decoration: const InputDecoration(labelText: 'URL de la photo'),
              validator: (value) => _photoUrl(value) == null
                  ? 'Saisissez une URL HTTPS valide.'
                  : null,
            ),
          ],
          submitLabel: 'Enregistrer la photo',
          onSubmit: () async {
            await ref.read(profileApiProvider).updatePicture(_url.text.trim());
            if (!context.mounted) return;
            ref.invalidate(profileProvider);
            showConfirmation(context, 'Photo de profil mise à jour.');
            context.go('/profil');
          },
        ),
      ),
    );
  }
}

Uri? _photoUrl(String? value) {
  final uri = Uri.tryParse(value?.trim() ?? '');
  return uri != null &&
          uri.scheme == 'https' &&
          uri.host.isNotEmpty &&
          uri.userInfo.isEmpty
      ? uri
      : null;
}

class ChangePasswordPage extends ConsumerStatefulWidget {
  const ChangePasswordPage({super.key});

  @override
  ConsumerState<ChangePasswordPage> createState() => _ChangePasswordPageState();
}

class _ChangePasswordPageState extends ConsumerState<ChangePasswordPage> {
  final _current = TextEditingController();
  final _new = TextEditingController();
  final _confirm = TextEditingController();

  @override
  void dispose() {
    _current.dispose();
    _new.dispose();
    _confirm.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return _ProfileEditor(
      title: 'Modifier le mot de passe',
      child: PageBody(
        child: ActionForm(
          fields: [
            PasswordField(
              controller: _current,
              label: 'Mot de passe actuel',
              minLength: 1,
            ),
            PasswordField(
              controller: _new,
              label: 'Nouveau mot de passe',
              newPassword: true,
            ),
            PasswordField(
              controller: _confirm,
              label: 'Confirmer le nouveau mot de passe',
              newPassword: true,
              matches: _new,
            ),
          ],
          submitLabel: 'Modifier le mot de passe',
          onSubmit: () async {
            final session = ref.read(sessionProvider);
            await ref
                .read(profileApiProvider)
                .updatePassword(_current.text, _new.text);
            await session.signOut(
              confirmation: 'Mot de passe modifié. Reconnectez-vous.',
            );
          },
        ),
      ),
    );
  }
}

class DeleteAccountPage extends ConsumerStatefulWidget {
  const DeleteAccountPage({super.key});

  @override
  ConsumerState<DeleteAccountPage> createState() => _DeleteAccountPageState();
}

class _DeleteAccountPageState extends ConsumerState<DeleteAccountPage> {
  final _password = TextEditingController();

  @override
  void dispose() {
    _password.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return _ProfileEditor(
      title: 'Supprimer mon compte',
      child: PageBody(
        child: ActionForm(
          fields: [
            const Text(
              'Saisissez votre mot de passe pour confirmer la désactivation de votre compte.',
            ),
            PasswordField(
              controller: _password,
              label: 'Mot de passe',
              minLength: 1,
            ),
          ],
          submitLabel: 'Supprimer le compte',
          destructive: true,
          onSubmit: () async {
            final session = ref.read(sessionProvider);
            await ref.read(profileApiProvider).deleteAccount(_password.text);
            await session.signOut(
              confirmation: 'Votre compte a été désactivé.',
            );
          },
        ),
      ),
    );
  }
}

class _ProfileEditor extends StatelessWidget {
  const _ProfileEditor({required this.title, required this.child});

  final String title;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        leading: BackButton(onPressed: () => context.go('/profil')),
        title: Text(title),
      ),
      body: child,
    );
  }
}
