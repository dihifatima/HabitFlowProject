import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../../../core/ui/habit_module_ui.dart';
import '../application/habit_tracking_providers.dart';
import '../data/habit.dart';
import '../data/habit_tracking_api.dart';
import 'habit_record_form.dart';

class HabitRecordsPage extends ConsumerStatefulWidget {
  const HabitRecordsPage({
    super.key,
    required this.habit,
    required this.calendar,
  });

  final Habit habit;
  final HabitCalendar calendar;

  @override
  ConsumerState<HabitRecordsPage> createState() => _HabitRecordsPageState();
}

class _HabitRecordsPageState extends ConsumerState<HabitRecordsPage> {
  DateTime? _date;
  int _page = 0;
  bool _deleting = false;
  Object? _error;

  Future<void> _filter() async {
    final today = widget.calendar.today;
    final start = widget.habit.startDate;
    final date = await showDatePicker(
      context: context,
      helpText: 'Historique par date',
      initialDate: _date ?? today,
      firstDate: start.isAfter(today) ? today : start,
      lastDate: today,
    );
    if (date != null && mounted) {
      setState(() {
        _date = date;
        _page = 0;
        _error = null;
      });
    }
  }

  Future<void> _edit(HabitRecord record) async {
    await openHabitRecordForm(
      context,
      widget.habit,
      widget.calendar,
      record: record,
    );
    if (mounted) {
      setState(() {
        _page = 0;
        _error = null;
      });
    }
  }

  Future<void> _delete(HabitRecord record) async {
    final accepted = await confirmModuleDeletion(
      context,
      title: 'Supprimer cette réalisation ?',
      message: 'Cette saisie sera retirée de votre historique.',
    );
    if (!accepted || !mounted || _deleting) return;
    setState(() {
      _deleting = true;
      _error = null;
    });
    try {
      await ref.read(habitTrackingApiProvider).deleteRecord(record.id);
      if (!mounted) return;
      setState(() => _page = 0);
      ref.read(habitTrackingRevisionProvider(widget.habit.id).notifier).state++;
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(const SnackBar(content: Text('Réalisation supprimée.')));
    } on Object catch (error) {
      if (mounted) setState(() => _error = error);
    } finally {
      if (mounted) setState(() => _deleting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final locale = MaterialLocalizations.of(context);
    final filter = (habitId: widget.habit.id, date: _date, page: _page);
    final resource = habitRecordsProvider(filter);
    final date = _date;
    return HabitModulePage(
      backTo: '/habitudes/${widget.habit.id}',
      onRefresh: () => ref
          .refresh(resource.future)
          .then<void>((_) {}, onError: (Object _) {}),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          ModuleTitle('Historique des saisies', subtitle: widget.habit.title),
          const SizedBox(height: 16),
          OutlinedButton.icon(
            onPressed: _deleting ? null : _filter,
            icon: const Icon(Icons.calendar_month_outlined),
            label: Text(
              date == null ? 'Filtrer par date' : locale.formatFullDate(date),
            ),
          ),
          if (date != null)
            TextButton(
              onPressed: _deleting
                  ? null
                  : () => setState(() {
                      _date = null;
                      _page = 0;
                      _error = null;
                    }),
              child: const Text('Toutes les dates'),
            ),
          if (_error case final error?) ModuleError(error),
          const SizedBox(height: 10),
          ref
              .watch(resource)
              .when(
                skipLoadingOnRefresh: false,
                loading: () => const LoadingView(),
                error: (error, _) =>
                    ModuleError(error, onRetry: () => ref.invalidate(resource)),
                data: (result) => Column(
                  children: [
                    if (result.items.isEmpty)
                      const ListTile(title: Text('Aucune réalisation.')),
                    for (final row in result.items)
                      Card(
                        child: ListTile(
                          title: Text(
                            '${formatHabitQuantity(row.quantity)} ${widget.habit.unit}',
                          ),
                          subtitle: Text(locale.formatFullDate(row.recordDate)),
                          trailing: PopupMenuButton<String>(
                            enabled: !_deleting,
                            tooltip: 'Actions pour cette réalisation',
                            onSelected: (action) {
                              if (action == 'edit') {
                                _edit(row);
                              } else {
                                _delete(row);
                              }
                            },
                            itemBuilder: (_) => const [
                              PopupMenuItem(
                                value: 'edit',
                                child: Text('Corriger'),
                              ),
                              PopupMenuItem(
                                value: 'delete',
                                child: Text('Supprimer'),
                              ),
                            ],
                          ),
                        ),
                      ),
                    if (_page > 0 || result.hasMore)
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          TextButton(
                            onPressed: _page == 0 || _deleting
                                ? null
                                : () => setState(() => _page--),
                            child: const Text('Précédent'),
                          ),
                          TextButton(
                            onPressed: !result.hasMore || _deleting
                                ? null
                                : () => setState(() => _page++),
                            child: const Text('Suivant'),
                          ),
                        ],
                      ),
                  ],
                ),
              ),
        ],
      ),
    );
  }
}
