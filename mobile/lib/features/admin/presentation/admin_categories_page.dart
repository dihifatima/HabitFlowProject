import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../data/admin_api.dart';
import 'admin_ui.dart';

const _icons = {
  'droplet': Icons.water_drop_outlined,
  'book': Icons.menu_book_outlined,
  'activity': Icons.directions_run,
  'bell': Icons.notifications_none,
};

class AdminCategoriesPage extends ConsumerWidget {
  const AdminCategoriesPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return AdminScaffold(
      index: 2,
      title: 'Catégories communes',
      subtitle: 'Référentiel partagé',
      children: ref
          .watch(adminCategoriesProvider)
          .when(
            loading: () => const [LoadingView()],
            error: (e, _) => [
              SizedBox(
                height: 240,
                child: ErrorView(
                  e,
                  onRetry: () => ref.invalidate(adminCategoriesProvider),
                ),
              ),
            ],
            data: (categories) => [
              for (final (i, category) in categories.indexed)
                AdminTile(
                  icon: _icons[category.icon] ?? Icons.category_outlined,
                  title: category.name,
                  // Comme la maquette : chevron sur la première ligne.
                  trailing: i == 0
                      ? const Icon(Icons.chevron_right, color: action)
                      : null,
                  onTap: () => _options(context, ref, category),
                ),
              const SizedBox(height: 16),
              FilledButton(
                onPressed: () => _edit(context, ref),
                child: const Stack(
                  alignment: Alignment.center,
                  children: [
                    Align(
                      alignment: Alignment.centerLeft,
                      child: Icon(Icons.add),
                    ),
                    Text('Ajouter une catégorie'),
                  ],
                ),
              ),
              const SizedBox(height: 16),
              Container(
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: mist,
                  borderRadius: BorderRadius.circular(14),
                ),
                child: const Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Catégorie utilisée',
                      style: TextStyle(fontWeight: FontWeight.w700),
                    ),
                    SizedBox(height: 4),
                    Text(
                      'Une catégorie liée à une habitude doit être conservée.',
                      style: TextStyle(fontSize: 12, color: muted),
                    ),
                  ],
                ),
              ),
            ],
          ),
    );
  }

  Future<void> _options(
    BuildContext context,
    WidgetRef ref,
    AdminCategory category,
  ) async {
    final rename = await showModalBottomSheet<bool>(
      context: context,
      builder: (sheet) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(Icons.edit_outlined),
              title: const Text('Renommer'),
              onTap: () => Navigator.pop(sheet, true),
            ),
            ListTile(
              leading: const Icon(Icons.delete_outline),
              title: const Text('Supprimer'),
              onTap: () => Navigator.pop(sheet, false),
            ),
          ],
        ),
      ),
    );
    if (rename == null || !context.mounted) return;
    if (rename) return _edit(context, ref, category);
    if (!await confirm(context, 'Supprimer ${category.name} ?', 'Supprimer')) {
      return;
    }
    if (!context.mounted) return;
    await runAdminAction(
      context,
      () async {
        await ref.read(adminApiProvider).deleteCategory(category.id);
        if (context.mounted) ref.invalidate(adminCategoriesProvider);
      },
      success: 'Catégorie supprimée.',
      conflict: 'Une catégorie liée à une habitude doit être conservée.',
    );
  }

  Future<void> _edit(
    BuildContext context,
    WidgetRef ref, [
    AdminCategory? current,
  ]) async {
    var name = current?.name ?? '';
    final result = await showDialog<String>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(current == null ? 'Nouvelle catégorie' : 'Renommer'),
        content: TextFormField(
          initialValue: name,
          autofocus: true,
          maxLength: 100,
          decoration: const InputDecoration(labelText: 'Nom'),
          onChanged: (value) => name = value,
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog),
            child: const Text('Annuler'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, name.trim()),
            child: const Text('Enregistrer'),
          ),
        ],
      ),
    );
    if (result == null || result.isEmpty || !context.mounted) return;
    await runAdminAction(
      context,
      () async {
        await ref.read(adminApiProvider).saveCategory(result, current: current);
        if (context.mounted) ref.invalidate(adminCategoriesProvider);
      },
      success: 'Catégorie enregistrée.',
      conflict: 'Une catégorie porte déjà ce nom.',
    );
  }
}
