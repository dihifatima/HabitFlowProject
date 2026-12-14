import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../application/categories_providers.dart';
import '../data/categories_api.dart';
import '../data/category.dart';
import 'category_editor.dart';
import 'category_icon_picker.dart';

class CategoriesPage extends ConsumerStatefulWidget {
  const CategoriesPage({super.key});

  @override
  ConsumerState<CategoriesPage> createState() => _CategoriesPageState();
}

class _CategoriesPageState extends ConsumerState<CategoriesPage> {
  bool _deleting = false;

  Future<void> _delete(HabitCategory category) async {
    final accepted = await confirmModuleDeletion(
      context,
      title: 'Supprimer cette catégorie ?',
      message:
          'La catégorie « ${category.name} » sera supprimée définitivement.',
    );
    if (!accepted || !mounted || _deleting) return;
    setState(() => _deleting = true);
    try {
      await ref.read(categoriesApiProvider).delete(category.id);
      if (!mounted) return;
      ref.read(categoriesRevisionProvider.notifier).state++;
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(const SnackBar(content: Text('Catégorie supprimée.')));
    } on ApiFailure catch (error) {
      if (!mounted) return;
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text(error.message)));
      if (error.errorCode == 'CATEGORY_NOT_FOUND') {
        ref.invalidate(visibleCategoriesProvider);
      }
    } finally {
      if (mounted) setState(() => _deleting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final categories = ref.watch(visibleCategoriesProvider);
    return HabitModulePage(
      backTo: '/habitudes',
      onRefresh: () async {
        ref.invalidate(visibleCategoriesProvider);
        try {
          await ref.read(visibleCategoriesProvider.future);
        } on ApiFailure {
          // The async view keeps the retry action visible.
        }
      },
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const ModuleTitle('Catégories'),
          const SizedBox(height: 20),
          FilledButton.icon(
            onPressed: _deleting ? null : () => showCategoryEditor(context),
            icon: const Icon(Icons.add_rounded),
            label: const Text('Ajouter une catégorie'),
          ),
          const SizedBox(height: 24),
          categories.when(
            skipLoadingOnRefresh: false,
            loading: () => const Padding(
              padding: EdgeInsets.symmetric(vertical: 30),
              child: LoadingView(),
            ),
            error: (error, _) => ModuleError(
              error,
              onRetry: () => ref.invalidate(visibleCategoriesProvider),
            ),
            data: (items) => Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                _section(
                  'Mes catégories personnelles',
                  items.where((item) => item.isPersonal),
                  'Vous n’avez pas encore de catégorie personnelle.',
                ),
                const SizedBox(height: 24),
                _section(
                  'Catégories communes',
                  items.where((item) => !item.isPersonal),
                  'Aucune catégorie commune disponible.',
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _section(
    String title,
    Iterable<HabitCategory> categories,
    String whenEmpty,
  ) => Column(
    crossAxisAlignment: CrossAxisAlignment.stretch,
    children: [
      Text(title, style: Theme.of(context).textTheme.titleLarge),
      const SizedBox(height: 10),
      if (categories.isEmpty) Text(whenEmpty),
      for (final category in categories)
        Padding(
          padding: const EdgeInsets.only(bottom: 8),
          child: Card(
            child: ListTile(
              leading: Icon(categoryIcon(category.icon)),
              title: Text(category.name),
              subtitle: Text(category.isPersonal ? 'Personnelle' : 'Commune'),
              trailing: category.isPersonal
                  ? PopupMenuButton<bool>(
                      enabled: !_deleting,
                      tooltip: 'Actions pour ${category.name}',
                      onSelected: (remove) {
                        if (remove) {
                          _delete(category);
                        } else {
                          showCategoryEditor(context, category: category);
                        }
                      },
                      itemBuilder: (context) => const [
                        PopupMenuItem(value: false, child: Text('Modifier')),
                        PopupMenuItem(value: true, child: Text('Supprimer')),
                      ],
                    )
                  : null,
            ),
          ),
        ),
    ],
  );
}
