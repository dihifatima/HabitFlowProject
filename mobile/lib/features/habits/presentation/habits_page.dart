import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../../categories/application/categories_providers.dart';
import '../../categories/data/category.dart';
import '../../categories/presentation/category_icon_picker.dart';
import '../application/habits_providers.dart';
import '../data/habit.dart';

class HabitsPage extends ConsumerStatefulWidget {
  const HabitsPage({super.key});

  @override
  ConsumerState<HabitsPage> createState() => _HabitsPageState();
}

class _HabitsPageState extends ConsumerState<HabitsPage> {
  late final _search = TextEditingController(
    text: ref.read(habitsListProvider).filters.search,
  );

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final list = ref.watch(habitsListProvider);
    final controller = ref.read(habitsListProvider.notifier);
    final categories = ref.watch(visibleCategoriesProvider);
    final filters = list.filters;
    return HabitModulePage(
      onRefresh: controller.refresh,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const ModuleTitle(
            'Mes habitudes',
            subtitle: 'Recherchez ou filtrez votre liste.',
          ),
          const SizedBox(height: 18),
          TextField(
            key: const Key('habit-search'),
            controller: _search,
            textInputAction: TextInputAction.search,
            onChanged: (value) => controller.changeFilters((
              search: value,
              categoryId: filters.categoryId,
              state: filters.state,
              sort: filters.sort,
            ), debounce: true),
            onSubmitted: (_) => controller.refresh(),
            decoration: const InputDecoration(
              hintText: 'Rechercher par titre',
              labelText: 'Rechercher par titre',
              prefixIcon: Icon(Icons.search_rounded),
            ),
          ),
          const SizedBox(height: 10),
          _filters(filters, categories, controller),
          const SizedBox(height: 12),
          _results(list, controller),
          const SizedBox(height: 16),
          FilledButton.icon(
            onPressed: () => context.push('/habitudes/nouvelle'),
            icon: const Icon(Icons.add_rounded),
            label: const Text('Nouvelle habitude'),
          ),
          const SizedBox(height: 8),
          TextButton.icon(
            onPressed: () => context.push('/categories'),
            icon: const Icon(Icons.category_outlined),
            label: const Text('Gérer mes catégories'),
          ),
        ],
      ),
    );
  }

  Widget _filters(
    HabitFilters filters,
    AsyncValue<List<HabitCategory>> categories,
    HabitsListController controller,
  ) {
    final options = categories.asData?.value ?? const <HabitCategory>[];
    final category = options
        .where((item) => item.id == filters.categoryId)
        .firstOrNull;
    return Wrap(
      spacing: 8,
      runSpacing: 4,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        _FilterMenu<String>(
          tooltip: 'Filtrer par état',
          label: filters.state?.label ?? 'État',
          active: filters.state != null,
          selected: filters.state?.apiValue ?? '',
          options: {
            '': 'Tous les états',
            for (final value in HabitState.values) value.apiValue: value.label,
          },
          onSelected: (value) => controller.changeFilters((
            search: filters.search,
            categoryId: filters.categoryId,
            state: value.isEmpty ? null : HabitState.fromJson(value),
            sort: filters.sort,
          )),
        ),
        _FilterMenu<int>(
          tooltip: 'Filtrer par catégorie',
          label:
              category?.name ??
              (filters.categoryId == null ? 'Catégorie' : 'Catégorie filtrée'),
          active: filters.categoryId != null,
          selected: filters.categoryId ?? 0,
          options: {
            0: 'Toutes les catégories',
            for (final value in options)
              value.id:
                  '${value.name} · ${value.isPersonal ? 'Personnelle' : 'Commune'}',
          },
          onSelected: (value) => controller.changeFilters((
            search: filters.search,
            categoryId: value == 0 ? null : value,
            state: filters.state,
            sort: filters.sort,
          )),
        ),
        _FilterMenu<HabitSort>(
          tooltip: 'Trier les habitudes',
          label: filters.sort == HabitSort.titleAsc
              ? 'Trier'
              : filters.sort.label,
          active: filters.sort != HabitSort.titleAsc,
          selected: filters.sort,
          options: {for (final value in HabitSort.values) value: value.label},
          onSelected: (value) => controller.changeFilters((
            search: filters.search,
            categoryId: filters.categoryId,
            state: filters.state,
            sort: value,
          )),
        ),
        if (categories.hasError)
          IconButton(
            onPressed: () => ref.invalidate(visibleCategoriesProvider),
            icon: const Icon(Icons.refresh_rounded),
            tooltip: 'Recharger les catégories',
          ),
      ],
    );
  }

  Widget _results(HabitsListState list, HabitsListController controller) {
    if (list.loading) {
      return const Padding(
        padding: EdgeInsets.symmetric(vertical: 30),
        child: LoadingView(),
      );
    }
    final error = list.error;
    if (error != null && list.items.isEmpty) {
      return ModuleError(error, onRetry: controller.refresh);
    }
    if (list.items.isEmpty) {
      return Card(
        child: Padding(
          padding: const EdgeInsets.all(18),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                list.hasFilters
                    ? 'Aucun résultat.'
                    : 'Vous n’avez pas encore d’habitude.',
              ),
              if (list.hasFilters)
                TextButton(
                  onPressed: () {
                    _search.clear();
                    controller.changeFilters(defaultHabitFilters);
                  },
                  child: const Text('Effacer les filtres'),
                ),
            ],
          ),
        ),
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (final habit in list.items)
          Padding(
            padding: const EdgeInsets.only(bottom: 9),
            child: _HabitCard(
              key: ValueKey(habit.id),
              habit: habit,
              onTap: () => context.push('/habitudes/${habit.id}'),
            ),
          ),
        if (list.loadingMore)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 14),
            child: LoadingView(),
          )
        else if (error != null)
          ModuleError(error, onRetry: controller.loadMore)
        else if (list.hasMore)
          OutlinedButton(
            onPressed: controller.loadMore,
            child: const Text('Charger plus'),
          ),
      ],
    );
  }
}

class _FilterMenu<T> extends StatelessWidget {
  const _FilterMenu({
    required this.tooltip,
    required this.label,
    required this.active,
    required this.selected,
    required this.options,
    required this.onSelected,
  });

  final String tooltip;
  final String label;
  final bool active;
  final T selected;
  final Map<T, String> options;
  final ValueChanged<T> onSelected;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return PopupMenuButton<T>(
      tooltip: tooltip,
      initialValue: selected,
      onSelected: onSelected,
      itemBuilder: (_) => [
        for (final option in options.entries)
          CheckedPopupMenuItem<T>(
            value: option.key,
            checked: option.key == selected,
            child: Text(option.value),
          ),
      ],
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 44, maxWidth: 220),
        child: Chip(
          backgroundColor: active
              ? colors.primaryContainer
              : colors.secondaryContainer,
          label: Text(label, overflow: TextOverflow.ellipsis),
          avatar: const Icon(Icons.expand_more, size: 17),
          side: BorderSide.none,
        ),
      ),
    );
  }
}

class _HabitCard extends StatelessWidget {
  const _HabitCard({super.key, required this.habit, required this.onTap});

  final Habit habit;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(15),
          child: Row(
            children: [
              Icon(
                categoryIcon(habit.category.icon),
                color: theme.colorScheme.primary,
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(habit.title, style: theme.textTheme.titleMedium),
                    const SizedBox(height: 3),
                    Text(
                      '${habit.category.name} · ${habit.frequency.label} · ${habit.unit}',
                      style: theme.textTheme.bodySmall,
                    ),
                    if (habit.description case final description?
                        when description.isNotEmpty)
                      Padding(
                        padding: const EdgeInsets.only(top: 5),
                        child: Text(
                          description,
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ),
                    if (habit.state == HabitState.archived)
                      Text(
                        habit.state.label,
                        style: theme.textTheme.labelMedium,
                      ),
                  ],
                ),
              ),
              const Icon(Icons.chevron_right_rounded),
            ],
          ),
        ),
      ),
    );
  }
}
