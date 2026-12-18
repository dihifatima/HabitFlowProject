import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../../categories/presentation/category_icon_picker.dart';
import '../application/reminders_providers.dart';

class ReminderHabitPickerPage extends ConsumerWidget {
  const ReminderHabitPickerPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final habits = ref.watch(activeHabitsProvider);
    return HabitModulePage(
      backTo: '/notifications',
      onRefresh: () async {
        ref.invalidate(activeHabitsProvider);
        try {
          await ref.read(activeHabitsProvider.future);
        } on ApiFailure {
          // L'erreur reste affichée avec le bouton « Réessayer ».
        }
      },
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const ModuleTitle(
            'Rappels',
            subtitle: 'Choisissez l’habitude à rappeler.',
          ),
          const SizedBox(height: 18),
          habits.when(
            loading: () => const Padding(
              padding: EdgeInsets.symmetric(vertical: 30),
              child: LoadingView(),
            ),
            error: (error, _) => ModuleError(
              error,
              onRetry: () => ref.invalidate(activeHabitsProvider),
            ),
            data: (items) {
              if (items.isEmpty) {
                return Card(
                  child: Padding(
                    padding: const EdgeInsets.all(18),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('Vous n’avez aucune habitude active.'),
                        TextButton(
                          onPressed: () => context.push('/habitudes/nouvelle'),
                          child: const Text('Créer une habitude'),
                        ),
                      ],
                    ),
                  ),
                );
              }
              return Column(
                children: [
                  for (final habit in items)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 9),
                      child: Card(
                        clipBehavior: Clip.antiAlias,
                        child: ListTile(
                          leading: Icon(categoryIcon(habit.category.icon)),
                          title: Text(habit.title),
                          subtitle: Text(
                            '${habit.category.name} · ${habit.frequency.label}',
                          ),
                          trailing: const Icon(Icons.chevron_right_rounded),
                          onTap: () =>
                              context.push('/habitudes/${habit.id}/rappels'),
                        ),
                      ),
                    ),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}
