import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/ui/account_ui.dart';
import '../data/progress_api.dart';
import 'progress_widgets.dart';

class HistoryPage extends ConsumerWidget {
  const HistoryPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final filter = ref.watch(historyFilterProvider);
    final notifier = ref.read(historyFilterProvider.notifier);
    final habits =
        ref.watch(dashboardProvider).valueOrNull?.habits ??
        const <HabitProgress>[];
    return PScaffold(
      title: 'Historique',
      subtitle: 'Vos réalisations précédentes',
      backTo: '/bilan',
      onRefresh: () async {
        ref.invalidate(historyProvider);
        await ref.read(historyProvider.future);
      },
      children: [
        DropdownButtonFormField<String?>(
          key: ValueKey(filter.habitId),
          initialValue: filter.habitId,
          decoration: const InputDecoration(
            prefixIcon: Icon(Icons.filter_list),
          ),
          items: [
            const DropdownMenuItem(
              value: null,
              child: Text('Toutes les habitudes'),
            ),
            for (final h in habits)
              DropdownMenuItem(value: h.id, child: Text(h.title)),
          ],
          onChanged: (v) => notifier.state = filter.copyWith(
            habitId: v,
            clearHabit: v == null,
            size: 30,
          ),
        ),
        const SizedBox(height: 10),
        Row(
          children: [
            Expanded(
              child: OutlinedButton.icon(
                style: OutlinedButton.styleFrom(
                  foregroundColor: hfAction,
                  backgroundColor: Colors.white,
                  side: const BorderSide(color: hfLine),
                  minimumSize: const Size(0, 48),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                  ),
                ),
                icon: const Icon(Icons.date_range_outlined),
                label: Text(
                  filter.range == null
                      ? 'Toutes les dates'
                      : '${shortDate(filter.range!.start)} → ${shortDate(filter.range!.end)}',
                ),
                onPressed: () async {
                  final now = DateTime.now();
                  final picked = await showDateRangePicker(
                    context: context,
                    firstDate: DateTime(2024),
                    lastDate: DateTime(now.year, now.month, now.day),
                    initialDateRange: filter.range,
                  );
                  if (picked != null) {
                    notifier.state = filter.copyWith(range: picked, size: 30);
                  }
                },
              ),
            ),
            if (!filter.isEmpty) ...[
              const SizedBox(width: 8),
              IconButton(
                tooltip: 'Effacer les filtres',
                onPressed: () => notifier.state = const HistoryFilter(),
                icon: const Icon(Icons.close, color: hfAction),
                style: IconButton.styleFrom(
                  backgroundColor: Colors.white,
                  side: const BorderSide(color: hfLine),
                ),
              ),
            ],
          ],
        ),
        ...ref
            .watch(historyProvider)
            .when(
              loading: () => const [
                Padding(
                  padding: EdgeInsets.only(top: 24),
                  child: LoadingView(),
                ),
              ],
              error: (e, _) => [
                SizedBox(
                  height: 240,
                  child: ErrorView(
                    e,
                    onRetry: () => ref.invalidate(historyProvider),
                  ),
                ),
              ],
              data: (d) => _content(d, filter, notifier),
            ),
      ],
    );
  }

  List<Widget> _content(
    HistoryData d,
    HistoryFilter filter,
    StateController<HistoryFilter> notifier,
  ) {
    String? last;
    final rows = <Widget>[];
    for (final item in d.items) {
      final key = longDate(item.date);
      if (key != last) {
        rows.add(
          Padding(
            padding: const EdgeInsets.only(top: 14, bottom: 8),
            child: Text(
              key,
              style: const TextStyle(fontWeight: FontWeight.w800, color: hfInk),
            ),
          ),
        );
        last = key;
      }
      rows.add(
        Padding(
          padding: const EdgeInsets.only(bottom: 8),
          child: PCard(
            padding: const EdgeInsets.all(12),
            child: Row(
              children: [
                Container(
                  width: 36,
                  height: 36,
                  decoration: BoxDecoration(
                    color: hfMist,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: const Icon(
                    Icons.check_circle_outline,
                    size: 19,
                    color: hfAction,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    item.habitTitle,
                    style: const TextStyle(
                      fontWeight: FontWeight.w700,
                      color: hfInk,
                    ),
                  ),
                ),
                Text(
                  '${fmt(item.quantity)} ${item.unit}',
                  style: const TextStyle(
                    fontWeight: FontWeight.w700,
                    color: hfAction,
                  ),
                ),
              ],
            ),
          ),
        ),
      );
    }
    return [
      const PTitle('Journées'),
      if (d.days.isEmpty)
        const Text(
          'Aucune journée à afficher.',
          style: TextStyle(color: hfMuted),
        )
      else
        SizedBox(
          height: 74,
          child: ListView(
            scrollDirection: Axis.horizontal,
            children: [for (final day in d.days) _Day(day)],
          ),
        ),
      const SizedBox(height: 8),
      const Row(
        children: [
          Icon(Icons.check, size: 14, color: hfSageInk),
          SizedBox(width: 4),
          Text('Réussie', style: TextStyle(fontSize: 11, color: hfMuted)),
          SizedBox(width: 14),
          Icon(Icons.more_horiz, size: 14, color: hfBrown),
          SizedBox(width: 4),
          Text('Incomplète', style: TextStyle(fontSize: 11, color: hfMuted)),
        ],
      ),
      const PTitle('Réalisations'),
      if (d.items.isEmpty) ...[
        const Text(
          'Aucune réalisation pour ces filtres.',
          style: TextStyle(color: hfMuted),
        ),
        if (!filter.isEmpty)
          TextButton(
            onPressed: () => notifier.state = const HistoryFilter(),
            child: const Text('Effacer les filtres'),
          ),
      ],
      ...rows,
      if (d.items.length < d.totalElements) ...[
        const SizedBox(height: 8),
        OutlinedButton(
          onPressed: () =>
              notifier.state = filter.copyWith(size: filter.size + 30),
          child: const Text('Afficher les réalisations précédentes'),
        ),
      ],
    ];
  }
}

class _Day extends StatelessWidget {
  const _Day(this.day);

  final DayStatus day;

  @override
  Widget build(BuildContext context) {
    final (bg, fg, icon) = switch (day.status) {
      'SUCCESS' => (hfSage, hfSageInk, Icons.check),
      'INCOMPLETE' => (hfSand, hfBrown, Icons.more_horiz),
      _ => (Colors.white, hfMuted, Icons.remove),
    };
    return Semantics(
      label:
          '${longDate(day.date)} : ${switch (day.status) {
            'SUCCESS' => 'réussie',
            'INCOMPLETE' => 'incomplète',
            _ => 'sans objectif',
          }}',
      child: ExcludeSemantics(
        child: Container(
          width: 48,
          margin: const EdgeInsets.only(right: 8),
          child: Column(
            children: [
              Container(
                width: 44,
                height: 44,
                decoration: BoxDecoration(
                  color: bg,
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(color: hfLine),
                ),
                child: Icon(icon, size: 20, color: fg),
              ),
              const SizedBox(height: 4),
              Text(
                '${day.date.day}/${day.date.month}',
                style: const TextStyle(fontSize: 10, color: hfMuted),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
