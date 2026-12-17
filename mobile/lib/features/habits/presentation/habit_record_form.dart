import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/habit_module_ui.dart';
import '../application/habit_tracking_providers.dart';
import '../data/habit.dart';
import '../data/habit_tracking_api.dart';

class HabitRecordForm extends ConsumerStatefulWidget {
  const HabitRecordForm({
    super.key,
    required this.habit,
    required this.calendar,
    this.record,
  });

  final Habit habit;
  final HabitCalendar calendar;
  final HabitRecord? record;

  @override
  ConsumerState<HabitRecordForm> createState() => _HabitRecordFormState();
}

class _HabitRecordFormState extends ConsumerState<HabitRecordForm> {
  final _form = GlobalKey<FormState>();
  late final TextEditingController _quantity;
  late DateTime _date;
  String? _clientKey;
  bool _saving = false;
  Object? _error;

  DateTime get _lastDate {
    final today = widget.calendar.today;
    final archive = widget.habit.archivedOn;
    return archive != null && !archive.isAfter(today)
        ? shiftHabitDate(archive, -1)
        : today;
  }

  @override
  void initState() {
    super.initState();
    final record = widget.record;
    _date = record?.recordDate ?? _lastDate;
    _quantity = TextEditingController(
      text: record == null ? '' : formatHabitQuantity(record.quantity),
    );
  }

  @override
  void dispose() {
    _quantity.dispose();
    super.dispose();
  }

  Future<void> _pickDate() async {
    final last = _lastDate;
    if (last.isBefore(widget.habit.startDate)) return;
    final selected = await showDatePicker(
      context: context,
      helpText: 'Date de réalisation',
      initialDate: _date.isAfter(last) ? last : _date,
      firstDate: widget.habit.startDate,
      lastDate: last,
    );
    if (selected != null && mounted) setState(() => _date = selected);
  }

  Future<void> _save() async {
    if (_saving || !_form.currentState!.validate()) return;
    if (_date.isBefore(widget.habit.startDate) || _date.isAfter(_lastDate)) {
      setState(() => _error = const _InvalidRecordDate());
      return;
    }
    final quantity = parseHabitQuantity(_quantity.text)!;
    final api = ref.read(habitTrackingApiProvider);
    final timeZone = widget.calendar.timeZone;
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      final record = widget.record;
      if (record == null) {
        await api.addRecord(
          widget.habit.id,
          date: _date,
          quantity: quantity,
          clientKey: _clientKey ??= newRecordClientKey(),
          timeZone: timeZone,
        );
      } else {
        await api.updateRecord(
          record.id,
          date: _date,
          quantity: quantity,
          timeZone: timeZone,
        );
      }
      if (!mounted) return;
      ref.read(habitTrackingRevisionProvider(widget.habit.id).notifier).state++;
      Navigator.of(context).pop(true);
    } on Object catch (error) {
      if (mounted) setState(() => _error = error);
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final correction = widget.record != null;
    final format = MaterialLocalizations.of(context).formatMediumDate;
    final error = _error;
    return PopScope(
      canPop: !_saving,
      child: HabitModulePage(
        backTo: _saving ? null : '/habitudes/${widget.habit.id}',
        showNavigation: false,
        child: Form(
          key: _form,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              ModuleTitle(
                correction ? 'Corriger la réalisation' : 'Saisir une quantité',
                subtitle: widget.habit.title,
              ),
              const SizedBox(height: 20),
              TextFormField(
                key: const Key('record-quantity'),
                controller: _quantity,
                enabled: !_saving,
                onChanged: (_) => setState(() {}),
                keyboardType: const TextInputType.numberWithOptions(
                  decimal: true,
                ),
                decoration: InputDecoration(
                  labelText: 'Quantité (${widget.habit.unit})',
                ),
                validator: (value) => parseHabitQuantity(value ?? '') == null
                    ? 'Saisissez une quantité positive ou nulle, avec au plus trois décimales.'
                    : null,
              ),
              const SizedBox(height: 14),
              ModulePickerButton(
                key: const Key('record-date'),
                label: 'Date de réalisation',
                value: format(_date),
                onPressed: _saving ? null : _pickDate,
                icon: Icons.calendar_today_outlined,
              ),
              if (parseHabitQuantity(_quantity.text) case final quantity?)
                _preview(quantity),
              if (error != null) ...[
                const SizedBox(height: 12),
                if (error is _InvalidRecordDate)
                  const Text(
                    'Choisissez une date comprise dans la période de suivi.',
                  )
                else
                  ModuleError(error),
              ],
              const SizedBox(height: 20),
              FilledButton(
                onPressed: _saving ? null : _save,
                child: Text(
                  correction
                      ? 'Enregistrer la correction'
                      : 'Enregistrer la réalisation',
                ),
              ),
              TextButton(
                onPressed: _saving ? null : () => Navigator.of(context).pop(),
                child: const Text('Annuler'),
              ),
            ],
          ),
        ),
      ),
    );
  }

  Widget _preview(num quantity) {
    final habit = widget.habit;
    final progress = ref
        .watch(habitProgressProvider((habit: habit, date: _date)))
        .asData
        ?.value;
    final goal = progress?.goal;
    if (progress == null || goal == null) return const SizedBox.shrink();
    var sum = progress.quantityInThousandths + (quantity * 1000).round();
    if (widget.record case final previous?) {
      if (periodStart(habit, previous.recordDate) ==
              periodStart(habit, _date) &&
          !previous.recordDate.isBefore(goal.validFrom) &&
          (goal.validUntil == null ||
              previous.recordDate.isBefore(goal.validUntil!))) {
        sum -= (previous.quantity * 1000).round();
      }
    }
    return Card(
      margin: const EdgeInsets.only(top: 16),
      child: ListTile(
        title: Text(
          widget.record == null
              ? 'Après cette saisie'
              : 'Après cette correction',
        ),
        subtitle: Text(
          '${formatHabitQuantity(sum / 1000)} / ${formatHabitQuantity(goal.target)} ${habit.unit}',
        ),
      ),
    );
  }
}

class _InvalidRecordDate {
  const _InvalidRecordDate();
}

Future<void> openHabitRecordForm(
  BuildContext context,
  Habit habit,
  HabitCalendar calendar, {
  HabitRecord? record,
}) async {
  final saved = await Navigator.of(context).push<bool>(
    MaterialPageRoute(
      builder: (_) =>
          HabitRecordForm(habit: habit, calendar: calendar, record: record),
    ),
  );
  if (saved == true && context.mounted) {
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          record == null ? 'Réalisation enregistrée.' : 'Réalisation corrigée.',
        ),
      ),
    );
  }
}
