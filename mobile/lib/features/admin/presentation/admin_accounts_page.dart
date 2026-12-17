import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/ui/account_ui.dart';
import '../data/admin_api.dart';
import 'admin_ui.dart';

class AdminAccountsPage extends ConsumerWidget {
  const AdminAccountsPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return AdminScaffold(
      index: 0,
      title: 'Comptes',
      subtitle: 'Administration · Accès réservé',
      children: ref
          .watch(adminAccountsProvider)
          .when(
            loading: () => const [LoadingView()],
            error: (e, _) => [
              SizedBox(
                height: 240,
                child: ErrorView(
                  e,
                  onRetry: () => ref.invalidate(adminAccountsProvider),
                ),
              ),
            ],
            data: (data) => [
              Row(
                children: [
                  _stat('Comptes actifs', data.active),
                  const SizedBox(width: 12),
                  _stat('Catégories communes', data.categories),
                ],
              ),
              const SizedBox(height: 24),
              const Text(
                'Comptes utilisateurs',
                style: TextStyle(fontSize: 19, fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 12),
              if (data.accounts.isEmpty)
                const Text('Aucun compte utilisateur.'),
              for (final account in data.accounts)
                AdminTile(
                  icon: Icons.person_outline,
                  title: account.name,
                  subtitle: account.email,
                  trailing: Text(
                    account.isActive ? 'Actif' : 'Inactif',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      color: account.isActive ? ink : action,
                    ),
                  ),
                  onTap: () => _toggle(context, ref, account),
                ),
              const SizedBox(height: 24),
              OutlinedButton(
                onPressed: () => context.go('/admin/categories'),
                child: const Text('Gérer les catégories communes'),
              ),
            ],
          ),
    );
  }

  Widget _stat(String label, int value) => Expanded(
    child: Container(
      height: 112,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: Colors.white,
        border: Border.all(color: line),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(label, style: const TextStyle(fontSize: 12, color: muted)),
          Text(
            '$value',
            style: const TextStyle(fontSize: 36, fontFamily: 'serif'),
          ),
        ],
      ),
    ),
  );

  Future<void> _toggle(
    BuildContext context,
    WidgetRef ref,
    AdminAccount account,
  ) async {
    final block = account.isActive;
    final verb = block ? 'Désactiver' : 'Réactiver';
    if (!await confirm(context, '$verb ${account.name} ?', verb)) return;
    if (!context.mounted) return;
    await runAdminAction(context, () async {
      await ref.read(adminApiProvider).setBlocked(account.id, block);
      if (context.mounted) ref.invalidate(adminAccountsProvider);
    }, success: 'Statut mis à jour.');
  }
}
