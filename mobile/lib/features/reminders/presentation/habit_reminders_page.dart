import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../../habits/application/habits_providers.dart';
import '../../habits/data/habit.dart';
import '../application/reminders_providers.dart';
import '../data/reminder.dart';
import '../data/reminders_api.dart';

class HabitRemindersPage extends ConsumerStatefulWidget {
  const HabitRemindersPage({super.key, required this.habitId});

  final String habitId;

  @override
  ConsumerState<HabitRemindersPage> createState() => _HabitRemindersPageState();
}

class _HabitRemindersPageState extends ConsumerState<HabitRemindersPage> {
  final _pending = <String>{};

  String _timeLabel(Reminder reminder) => MaterialLocalizations.of(
    context,
  ).formatTimeOfDay(reminder.time, alwaysUse24HourFormat: true);

  Future<void> _refresh() async {
    ref.invalidate(habitRemindersProvider(widget.habitId));
    try {
      await ref.read(habitRemindersProvider(widget.habitId).future);
    } on ApiFailure {
      // La liste affiche l'erreur et le bouton « Réessayer ».
    }
  }

  Future<void> _toggle(Reminder reminder, bool enabled) async {
    if (!_pending.add(reminder.id)) return;
    setState(() {});
    try {
      await ref
          .read(remindersApiProvider)
          .setEnabled(widget.habitId, reminder.id, enabled);
      if (!mounted) return;
      ref.invalidate(habitRemindersProvider(widget.habitId));
    } on ApiFailure catch (error) {
      if (mounted) showConfirmation(context, error.message);
    } finally {
      if (mounted) setState(() => _pending.remove(reminder.id));
    }
  }

  Future<void> _delete(Reminder reminder) async {
    final accepted = await confirmModuleDeletion(
      context,
      title: 'Supprimer ce rappel ?',
      message:
          'Le rappel de ${_timeLabel(reminder)} (${describeDays(reminder.days)}) '
          'sera supprimé définitivement.',
    );
    if (!accepted || !mounted || !_pending.add(reminder.id)) return;
    setState(() {});
    try {
      await ref.read(remindersApiProvider).delete(widget.habitId, reminder.id);
      if (!mounted) return;
      ref.invalidate(habitRemindersProvider(widget.habitId));
      showConfirmation(context, 'Rappel supprimé.');
    } on ApiFailure catch (error) {
      if (mounted) showConfirmation(context, error.message);
    } finally {
      if (mounted) setState(() => _pending.remove(reminder.id));
    }
  }

  @override
  Widget build(BuildContext context) {
    final habit = ref.watch(habitDetailProvider(widget.habitId));
    final reminders = ref.watch(habitRemindersProvider(widget.habitId));
    return HabitModulePage(
      backTo: '/habitudes/${widget.habitId}',
      onRefresh: _refresh,
      child: habit.when(
        loading: () => const LoadingView(),
        error: (error, _) => ModuleError(
          error,
          onRetry: () => ref.invalidate(habitDetailProvider(widget.habitId)),
        ),
        data: (habit) => _content(habit, reminders),
      ),
    );
  }

  Widget _content(Habit habit, AsyncValue<List<Reminder>> reminders) {
    final archived = habit.state == HabitState.archived;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        ModuleTitle('Rappels', subtitle: habit.title),
        const SizedBox(height: 16),
        if (archived) ...[
          const FeedbackBanner(
            'Cette habitude est archivée : vous ne pouvez plus créer ni activer de rappel.',
          ),
          const SizedBox(height: 12),
        ],
        reminders.when(
          loading: () => const Padding(
            padding: EdgeInsets.symmetric(vertical: 30),
            child: LoadingView(),
          ),
          error: (error, _) => ModuleError(
            error,
            onRetry: () =>
                ref.invalidate(habitRemindersProvider(widget.habitId)),
          ),
          data: (items) => _list(items, archived),
        ),
      ],
    );
  }

  Widget _list(List<Reminder> items, bool archived) {
    final full = items.length >= maxRemindersPerHabit;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (items.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(18),
              child: Text('Aucun rappel pour cette habitude.'),
            ),
          ),
        for (final reminder in items)
          Padding(
            padding: const EdgeInsets.only(bottom: 9),
            child: _ReminderCard(
              key: ValueKey(reminder.id),
              reminder: reminder,
              timeLabel: _timeLabel(reminder),
              pending: _pending.contains(reminder.id),
              canEnable: !archived,
              onToggle: (enabled) => _toggle(reminder, enabled),
              onEdit: () => context.push(
                '/habitudes/${widget.habitId}/rappels/${reminder.id}/modifier',
              ),
              onDelete: () => _delete(reminder),
            ),
          ),
        const SizedBox(height: 7),
        FilledButton.icon(
          onPressed: archived || full
              ? null
              : () => context.push(
                  '/habitudes/${widget.habitId}/rappels/nouveau',
                ),
          icon: const Icon(Icons.add_alarm_rounded),
          label: const Text('Ajouter un rappel'),
        ),
        if (full)
          const Padding(
            padding: EdgeInsets.only(top: 8),
            child: Text(
              'Vous avez atteint le maximum de $maxRemindersPerHabit rappels.',
              textAlign: TextAlign.center,
            ),
          ),
      ],
    );
  }
}

class _ReminderCard extends StatelessWidget {
  const _ReminderCard({
    super.key,
    required this.reminder,
    required this.timeLabel,
    required this.pending,
    required this.canEnable,
    required this.onToggle,
    required this.onEdit,
    required this.onDelete,
  });

  final Reminder reminder;
  final String timeLabel;
  final bool pending;
  final bool canEnable;
  final ValueChanged<bool> onToggle;
  final VoidCallback onEdit;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    return Card(
      clipBehavior: Clip.antiAlias,
      child: ListTile(
        onTap: onEdit,
        leading: Icon(
          reminder.enabled ? Icons.alarm_on_rounded : Icons.alarm_off_rounded,
        ),
        title: Text(timeLabel, style: Theme.of(context).textTheme.titleLarge),
        subtitle: Text(
          reminder.enabled
              ? describeDays(reminder.days)
              : '${describeDays(reminder.days)} · Désactivé',
        ),
        trailing: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (pending)
              const SizedBox.square(
                dimension: 24,
                child: CircularProgressIndicator(strokeWidth: 2),
              )
            else
              Switch(
                value: reminder.enabled,
                onChanged: reminder.enabled || canEnable ? onToggle : null,
              ),
            PopupMenuButton<bool>(
              enabled: !pending,
              tooltip: 'Actions pour le rappel de $timeLabel',
              onSelected: (remove) {
                if (remove) {
                  onDelete();
                } else {
                  onEdit();
                }
              },
              itemBuilder: (context) => const [
                PopupMenuItem(value: false, child: Text('Modifier')),
                PopupMenuItem(value: true, child: Text('Supprimer')),
              ],
            ),
          ],
        ),
      ),
    );
  }
}
