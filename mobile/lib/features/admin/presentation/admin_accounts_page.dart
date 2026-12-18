import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/ui/account_ui.dart';
import '../data/admin_api.dart';
import 'admin_ui.dart';

class AdminAccountsPage extends ConsumerStatefulWidget {
  const AdminAccountsPage({super.key});

  @override
  ConsumerState<AdminAccountsPage> createState() => _AdminAccountsPageState();
}

class _AdminAccountsPageState extends ConsumerState<AdminAccountsPage> {
  Timer? _debounce;

  @override
  void dispose() {
    _debounce?.cancel();
    super.dispose();
  }

  void _search(String value) {
    _debounce?.cancel();
    _debounce = Timer(const Duration(milliseconds: 400), () {
      if (mounted) ref.read(adminSearchProvider.notifier).state = value;
    });
  }

  Widget _chip(String label, String? value) {
    final selected = ref.watch(adminStatusFilterProvider) == value;
    return ChoiceChip(
      label: Text(label),
      selected: selected,
      showCheckmark: false,
      selectedColor: ink,
      backgroundColor: Colors.white,
      side: const BorderSide(color: line),
      labelStyle: TextStyle(color: selected ? Colors.white : ink),
      onSelected: (_) =>
          ref.read(adminStatusFilterProvider.notifier).state = value,
    );
  }

  @override
  Widget build(BuildContext context) {
    return AdminScaffold(
      index: 1,
      title: 'Comptes',
      subtitle: 'Administration · Accès réservé',
      children: [
        TextField(
          onChanged: _search,
          decoration: const InputDecoration(
            prefixIcon: Icon(Icons.search),
            hintText: 'Rechercher par nom ou e-mail',
          ),
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 8,
          children: [
            _chip('Tous', null),
            _chip('Actifs', 'ACTIVE'),
            _chip('Désactivés', 'BLOCKED'),
          ],
        ),
        const SizedBox(height: 20),
        ...ref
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
              data: (accounts) => [
                if (accounts.isEmpty)
                  const Text('Aucun compte ne correspond à la recherche.'),
                for (final a in accounts)
                  AdminTile(
                    icon: Icons.person_outline,
                    title: a.name,
                    subtitle: '${a.email} · ${a.roles.join(', ')}',
                    trailing: Text(
                      a.isActive ? 'Actif' : 'Inactif',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: a.isActive ? ink : action,
                      ),
                    ),
                    onTap: () => context.go('/admin/comptes/${a.id}'),
                  ),
              ],
            ),
        const SizedBox(height: 16),
        OutlinedButton(
          onPressed: () => context.go('/admin/roles'),
          child: const Text('Rôles et permissions'),
        ),
        const SizedBox(height: 8),
        OutlinedButton(
          onPressed: () => context.go('/admin/categories'),
          child: const Text('Gérer les catégories communes'),
        ),
      ],
    );
  }
}
