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

class ReminderFormPage extends ConsumerStatefulWidget {
  const ReminderFormPage({super.key, required this.habitId, this.reminderId});

  final String habitId;
  final String? reminderId;

  @override
  ConsumerState<ReminderFormPage> createState() => _ReminderFormPageState();
}

class _ReminderFormPageState extends ConsumerState<ReminderFormPage> {
  // Un rafraîchissement ne doit pas écraser le brouillon en cours.
  ({Habit habit, Reminder? reminder})? _initial;

  Widget _shell(Widget child) => HabitModulePage(
    backTo: '/habitudes/${widget.habitId}/rappels',
    showNavigation: false,
    child: child,
  );

  @override
  Widget build(BuildContext context) {
    final initial = _initial;
    if (initial != null) {
      return _ReminderEditor(habit: initial.habit, reminder: initial.reminder);
    }
    final id = widget.habitId;
    final habit = ref.watch(habitDetailProvider(id));
    final AsyncValue<List<Reminder>> reminders = widget.reminderId == null
        ? const AsyncData<List<Reminder>>([])
        : ref.watch(habitRemindersProvider(id));

    final error = habit.error ?? reminders.error;
    if (error != null) {
      return _shell(
        ModuleError(
          error,
          onRetry: () {
            ref.invalidate(habitDetailProvider(id));
            ref.invalidate(habitRemindersProvider(id));
          },
        ),
      );
    }
    final loadedHabit = habit.asData?.value;
    final list = reminders.asData?.value;
    if (loadedHabit == null || list == null) return _shell(const LoadingView());

    final reminder = widget.reminderId == null
        ? null
        : list.where((item) => item.id == widget.reminderId).firstOrNull;
    if (widget.reminderId != null && reminder == null) {
      return _shell(
        const ModuleError(
          ApiFailure('Ce rappel n’est plus disponible.', statusCode: 404),
        ),
      );
    }
    _initial = (habit: loadedHabit, reminder: reminder);
    return _ReminderEditor(habit: loadedHabit, reminder: reminder);
  }
}

class _ReminderEditor extends ConsumerStatefulWidget {
  const _ReminderEditor({required this.habit, this.reminder});

  final Habit habit;
  final Reminder? reminder;

  @override
  ConsumerState<_ReminderEditor> createState() => _ReminderEditorState();
}

class _ReminderEditorState extends ConsumerState<_ReminderEditor> {
  late TimeOfDay _time =
      widget.reminder?.time ?? const TimeOfDay(hour: 8, minute: 0);
  late bool _enabled = widget.reminder?.enabled ?? true;
  late final Set<ReminderDay> _days = {
    ...(widget.reminder?.days ??
        (widget.habit.frequency == HabitFrequency.daily
            ? ReminderDay.values
            : const <ReminderDay>[])),
  };

  String get _listRoute => '/habitudes/${widget.habit.id}/rappels';

  Future<void> _pickTime() async {
    final picked = await showTimePicker(
      context: context,
      initialTime: _time,
      helpText: 'Heure du rappel',
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(context).copyWith(alwaysUse24HourFormat: true),
        child: child!,
      ),
    );
    if (mounted && picked != null) setState(() => _time = picked);
  }

  Future<void> _save() async {
    final zone = await ref.read(deviceTimeZoneProvider.future);
    final draft = ReminderDraft(
      time: _time,
      days: Set.of(_days),
      timeZone: zone,
      enabled: _enabled,
    );
    final api = ref.read(remindersApiProvider);
    final reminder = widget.reminder;
    if (reminder == null) {
      await api.create(widget.habit.id, draft);
    } else {
      await api.update(widget.habit.id, reminder.id, draft);
    }
    if (!mounted) return;
    ref.invalidate(habitRemindersProvider(widget.habit.id));
    if (context.canPop()) {
      context.pop();
    } else {
      context.go(_listRoute);
    }
    showConfirmation(
      context,
      reminder == null ? 'Rappel créé.' : 'Rappel modifié.',
    );
  }

  @override
  Widget build(BuildContext context) {
    final reminder = widget.reminder;
    final archived = widget.habit.state == HabitState.archived;
    final zone = ref.watch(deviceTimeZoneProvider);
    final timeLabel = MaterialLocalizations.of(
      context,
    ).formatTimeOfDay(_time, alwaysUse24HourFormat: true);

    return HabitModulePage(
      backTo: _listRoute,
      showNavigation: false,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ModuleTitle(
            reminder == null ? 'Nouveau rappel' : 'Modifier le rappel',
            subtitle: widget.habit.title,
          ),
          const SizedBox(height: 20),
          if (archived)
            const FeedbackBanner(
              'Cette habitude est archivée : impossible de configurer un rappel.',
              isError: true,
            )
          else
            ActionForm(
              submitLabel: reminder == null
                  ? 'Créer le rappel'
                  : 'Enregistrer les modifications',
              onSubmit: _save,
              submitEnabled: zone.hasValue,
              fields: [
                ModulePickerButton(
                  key: const Key('reminder-time'),
                  label: 'Heure',
                  value: timeLabel,
                  icon: Icons.schedule_rounded,
                  onPressed: _pickTime,
                ),
                _daysField(),
                Card(
                  child: SwitchListTile(
                    title: const Text('Activer ce rappel'),
                    subtitle: Text(
                      _enabled
                          ? 'Vous serez prévenu aux jours choisis.'
                          : 'Le rappel est enregistré mais inactif.',
                    ),
                    value: _enabled,
                    onChanged: (value) => setState(() => _enabled = value),
                  ),
                ),
                Text(
                  'Fuseau horaire · ${zone.asData?.value ?? 'détection…'}',
                  style: Theme.of(context).textTheme.bodySmall,
                ),
              ],
            ),
        ],
      ),
    );
  }

  Widget _daysField() {
    return FormField<Set<ReminderDay>>(
      key: const Key('reminder-days'),
      initialValue: Set.of(_days),
      autovalidateMode: AutovalidateMode.onUserInteraction,
      validator: (_) => _days.isEmpty ? 'Choisissez au moins un jour.' : null,
      builder: (field) {
        void change(void Function() update) {
          setState(update);
          field.didChange(Set.of(_days));
        }

        final theme = Theme.of(field.context);
        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Jours', style: theme.textTheme.labelLarge),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 4,
              children: [
                for (final day in ReminderDay.values)
                  FilterChip(
                    label: Text(day.shortLabel),
                    tooltip: day.label,
                    selected: _days.contains(day),
                    onSelected: (selected) => change(() {
                      if (selected) {
                        _days.add(day);
                      } else {
                        _days.remove(day);
                      }
                    }),
                  ),
              ],
            ),
            Wrap(
              spacing: 8,
              children: [
                TextButton(
                  onPressed: () => change(() {
                    _days
                      ..clear()
                      ..addAll(ReminderDay.values);
                  }),
                  child: const Text('Tous les jours'),
                ),
                TextButton(
                  onPressed: () => change(() {
                    _days
                      ..clear()
                      ..addAll(ReminderDay.values.take(5));
                  }),
                  child: const Text('Lun – Ven'),
                ),
              ],
            ),
            if (field.errorText != null)
              Padding(
                padding: const EdgeInsets.only(left: 12, top: 4),
                child: Semantics(
                  liveRegion: true,
                  child: Text(
                    field.errorText!,
                    style: theme.textTheme.bodySmall?.copyWith(
                      color: theme.colorScheme.error,
                    ),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}
