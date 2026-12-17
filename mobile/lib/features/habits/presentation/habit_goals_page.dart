import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../application/habit_tracking_providers.dart';
import '../data/habit.dart';
import '../data/habit_tracking_api.dart';

class HabitGoalsPage extends ConsumerStatefulWidget {
  const HabitGoalsPage({
    super.key,
    required this.habit,
    required this.calendar,
  });

  final Habit habit;
  final HabitCalendar calendar;

  @override
  ConsumerState<HabitGoalsPage> createState() => _HabitGoalsPageState();
}

class _HabitGoalsPageState extends ConsumerState<HabitGoalsPage> {
  bool _deleting = false;
  Object? _error;

  void _refresh() =>
      ref.read(habitTrackingRevisionProvider(widget.habit.id).notifier).state++;

  Future<void> _edit({HabitGoal? goal}) async {
    final api = ref.read(habitTrackingApiProvider);
    final habit = widget.habit;
    final timeZone = widget.calendar.timeZone;
    final saved = await showModuleDialog<bool>(
      context,
      (_) => _GoalEditor(
        unit: habit.unit,
        start: goal?.validFrom ?? nextHabitPeriod(habit, widget.calendar.today),
        goal: goal,
        save: goal == null
            ? (target) => api.scheduleGoal(habit.id, target, timeZone)
            : (target) => api.updateGoal(goal.id, target, timeZone),
      ),
    );
    if (saved == true && mounted) {
      setState(() => _error = null);
      _refresh();
    }
  }

  Future<void> _remove(HabitGoal goal, {required bool scheduled}) async {
    final label = scheduled ? 'Annuler la programmation' : 'Clôturer la cible';
    final boundary = nextHabitPeriod(widget.habit, widget.calendar.today);
    final date = MaterialLocalizations.of(context).formatMediumDate(boundary);
    final accepted = await showModuleDialog<bool>(
      context,
      (context) => AlertDialog(
        title: Text('$label ?'),
        content: Text(
          scheduled
              ? 'Cette cible programmée sera retirée.'
              : 'La cible cessera de s’appliquer au plus tard le $date.',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(context).pop(),
            child: const Text('Retour'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(context).pop(true),
            child: Text(label),
          ),
        ],
      ),
    );
    if (accepted != true || !mounted || _deleting) return;
    setState(() {
      _deleting = true;
      _error = null;
    });
    try {
      await ref
          .read(habitTrackingApiProvider)
          .deleteGoal(goal.id, widget.calendar.timeZone);
      if (mounted) _refresh();
    } on Object catch (error) {
      if (mounted) setState(() => _error = error);
    } finally {
      if (mounted) setState(() => _deleting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final habit = widget.habit;
    final resource = habitGoalsProvider(habit.id);
    return HabitModulePage(
      backTo: '/habitudes/${habit.id}',
      onRefresh: () => ref
          .refresh(resource.future)
          .then<void>((_) {}, onError: (Object _) {}),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ModuleTitle('Objectifs', subtitle: habit.title),
          const SizedBox(height: 16),
          if (_error case final error?) ModuleError(error),
          ref
              .watch(resource)
              .when(
                skipLoadingOnRefresh: false,
                loading: () => const LoadingView(),
                error: (error, _) =>
                    ModuleError(error, onRetry: () => ref.invalidate(resource)),
                data: _goals,
              ),
        ],
      ),
    );
  }

  Widget _goals(List<HabitGoal> goals) {
    final habit = widget.habit;
    final today = widget.calendar.today;
    final canEdit = habit.state == HabitState.active && !_deleting;
    final format = MaterialLocalizations.of(context).formatMediumDate;
    final hasScheduled = goals.any((goal) => goal.validFrom.isAfter(today));
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (goals.isEmpty)
          const ListTile(title: Text('Aucune cible enregistrée.')),
        for (final goal in goals.reversed)
          Builder(
            builder: (context) {
              final end = goal.validUntil;
              final scheduled = goal.validFrom.isAfter(today);
              final current = !scheduled && (end == null || end.isAfter(today));
              return Card(
                child: Column(
                  children: [
                    ListTile(
                      title: Text(
                        scheduled
                            ? 'Cible programmée'
                            : current && habit.state == HabitState.active
                            ? 'Cible courante'
                            : 'Historique des cibles',
                      ),
                      subtitle: Text(
                        'À partir du ${format(goal.validFrom)}${end == null ? '' : ' · fin le ${format(end)}'}',
                      ),
                      trailing: Text(
                        '${formatHabitQuantity(goal.target)} ${habit.unit}',
                      ),
                    ),
                    if (canEdit && scheduled)
                      TextButton(
                        onPressed: () => _edit(goal: goal),
                        child: const Text('Modifier la cible programmée'),
                      ),
                    if (canEdit && (scheduled || current))
                      TextButton(
                        onPressed: () => _remove(goal, scheduled: scheduled),
                        child: Text(
                          scheduled
                              ? 'Annuler la programmation'
                              : 'Clôturer la cible',
                        ),
                      ),
                  ],
                ),
              );
            },
          ),
        if (canEdit &&
            !hasScheduled &&
            !nextHabitPeriod(habit, today).isBefore(habit.startDate))
          FilledButton(
            onPressed: _edit,
            child: const Text('Programmer une cible'),
          ),
      ],
    );
  }
}

class _GoalEditor extends StatefulWidget {
  const _GoalEditor({
    required this.unit,
    required this.start,
    required this.goal,
    required this.save,
  });

  final String unit;
  final DateTime start;
  final HabitGoal? goal;
  final Future<HabitGoal> Function(num) save;

  @override
  State<_GoalEditor> createState() => _GoalEditorState();
}

class _GoalEditorState extends State<_GoalEditor> {
  final _form = GlobalKey<FormState>();
  late final _target = TextEditingController(
    text: widget.goal == null ? '' : formatHabitQuantity(widget.goal!.target),
  );
  bool _saving = false;
  Object? _error;

  @override
  void dispose() {
    _target.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_saving || !_form.currentState!.validate()) return;
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await widget.save(parseInitialTarget(_target.text)!);
      if (mounted) Navigator.of(context).pop(true);
    } on Object catch (error) {
      if (mounted) setState(() => _error = error);
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final date = MaterialLocalizations.of(
      context,
    ).formatMediumDate(widget.start);
    return AlertDialog(
      scrollable: true,
      title: Text(
        widget.goal == null
            ? 'Programmer une cible'
            : 'Modifier la cible programmée',
      ),
      content: Form(
        key: _form,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('À partir du $date'),
            const SizedBox(height: 12),
            TextFormField(
              key: const Key('tracking-target'),
              controller: _target,
              enabled: !_saving,
              keyboardType: const TextInputType.numberWithOptions(
                decimal: true,
              ),
              decoration: InputDecoration(labelText: 'Cible (${widget.unit})'),
              validator: (value) => parseInitialTarget(value ?? '') == null
                  ? 'Saisissez une cible positive avec au plus trois décimales.'
                  : null,
            ),
            if (_error case final error?) ModuleError(error),
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: _saving ? null : () => Navigator.of(context).pop(),
          child: const Text('Annuler'),
        ),
        FilledButton(
          onPressed: _saving ? null : _submit,
          child: const Text('Enregistrer la cible'),
        ),
      ],
    );
  }
}
