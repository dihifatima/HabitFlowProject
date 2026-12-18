import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../../categories/presentation/category_icon_picker.dart';
import '../application/habits_providers.dart';
import '../data/habit.dart';
import '../data/habits_api.dart';

class HabitDetailPage extends ConsumerStatefulWidget {
  const HabitDetailPage({super.key, required this.habitId});

  final String habitId;

  @override
  ConsumerState<HabitDetailPage> createState() => _HabitDetailPageState();
}

class _HabitDetailPageState extends ConsumerState<HabitDetailPage> {
  bool _deleting = false;
  ApiFailure? _deleteError;

  Future<void> _delete(Habit habit) async {
    final accepted = await confirmModuleDeletion(
      context,
      title: 'Supprimer cette habitude ?',
      message:
          '« ${habit.title} » et sa cible seront supprimées définitivement.',
    );
    if (!accepted || !mounted || _deleting) return;
    setState(() {
      _deleting = true;
      _deleteError = null;
    });
    try {
      await ref.read(habitsApiProvider).delete(habit.id);
      if (!mounted) return;
      ref.read(habitsRevisionProvider.notifier).state++;
      context.go('/habitudes');
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(const SnackBar(content: Text('Habitude supprimée.')));
    } on ApiFailure catch (error) {
      if (mounted) setState(() => _deleteError = error);
    } finally {
      if (mounted) setState(() => _deleting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final resource = habitDetailProvider(widget.habitId);
    return HabitModulePage(
      backTo: '/habitudes',
      child: ref
          .watch(resource)
          .when(
            skipLoadingOnRefresh: false,
            loading: () => const LoadingView(),
            error: (error, _) =>
                ModuleError(error, onRetry: () => ref.invalidate(resource)),
            data: _detail,
          ),
    );
  }

  Widget _detail(Habit habit) {
    final format = MaterialLocalizations.of(context).formatMediumDate;
    final error = _deleteError;
    final description = habit.description;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ModuleTitle(
          habit.title,
          subtitle: '${habit.category.name} · ${habit.frequency.label}',
        ),
        const SizedBox(height: 16),
        _GoalCard(habit: habit),
        const SizedBox(height: 14),
        Card(
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: 6),
            child: Column(
              children: [
                if (description != null && description.isNotEmpty)
                  ListTile(
                    title: const Text('Description'),
                    subtitle: Text(description),
                  ),
                ListTile(
                  leading: Icon(categoryIcon(habit.category.icon)),
                  title: const Text('Catégorie'),
                  subtitle: Text(
                    '${habit.category.name} · ${habit.category.isPersonal ? 'Personnelle' : 'Commune'}',
                  ),
                ),
                ListTile(
                  title: const Text('Fréquence'),
                  subtitle: Text(habit.frequency.label),
                ),
                ListTile(
                  title: const Text('Unité'),
                  subtitle: Text(habit.unit),
                ),
                ListTile(
                  title: const Text('Date de début'),
                  subtitle: Text(format(habit.startDate)),
                ),
                ListTile(
                  title: const Text('État'),
                  subtitle: Text(habit.state.label),
                ),
                if (habit.archivedOn case final archived?)
                  ListTile(
                    title: const Text('Date d’archivage'),
                    subtitle: Text(format(archived)),
                  ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        if (error != null) ...[ModuleError(error), const SizedBox(height: 12)],
        FilledButton.icon(
          onPressed: _deleting
              ? null
              : () => context.push('/habitudes/${habit.id}/modifier'),
          icon: const Icon(Icons.edit_outlined),
          label: const Text('Modifier l’habitude'),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: _deleting
              ? null
              : () => context.push('/habitudes/${habit.id}/rappels'),
          icon: const Icon(Icons.alarm_rounded),
          label: const Text('Gérer les rappels'),
        ),
        const SizedBox(height: 8),
        Builder(
          builder: (context) => TextButton.icon(
            onPressed: _deleting ? null : () => _delete(habit),
            style: TextButton.styleFrom(
              foregroundColor: Theme.of(context).colorScheme.error,
            ),
            icon: const Icon(Icons.delete_outline),
            label: const Text('Supprimer l’habitude'),
          ),
        ),
        if (_deleting)
          const LinearProgressIndicator(semanticsLabel: 'Suppression en cours'),
      ],
    );
  }
}

class _GoalCard extends StatelessWidget {
  const _GoalCard({required this.habit});

  final Habit habit;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final goal = habit.initialGoal;
    return Card(
      color: theme.colorScheme.primaryContainer,
      child: Padding(
        padding: const EdgeInsets.all(18),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('Cible initiale', style: theme.textTheme.titleSmall),
            const SizedBox(height: 6),
            if (goal == null)
              const Text('Aucune cible disponible.')
            else ...[
              Text(
                '${_formatQuantity(goal.target)} ${habit.unit}',
                style: theme.textTheme.headlineMedium,
              ),
              Text(
                'À partir du ${MaterialLocalizations.of(context).formatMediumDate(goal.validFrom)}',
                style: theme.textTheme.bodySmall,
              ),
            ],
          ],
        ),
      ),
    );
  }

  String _formatQuantity(num quantity) {
    return quantity == quantity.round()
        ? quantity.round().toString()
        : quantity.toString().replaceFirst('.', ',');
  }
}