import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/ui/account_ui.dart';
import '../data/progress_api.dart';
import 'progress_widgets.dart';

class StatsPage extends ConsumerWidget {
  const StatsPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    ref.listen(dashboardProvider, (_, next) {
      next.whenData((d) {
        if (d.newBadges.isNotEmpty) showBadgeReward(context, d.newBadges);
      });
    });
    final period = ref.watch(progressPeriodProvider);
    return PScaffold(
      title: 'Statistiques',
      subtitle: 'Périodes réussies sur périodes éligibles.',
      onRefresh: () async {
        ref.invalidate(dashboardProvider);
        await ref.read(dashboardProvider.future);
      },
      children: [
        _Toggle(
          period,
          (v) => ref.read(progressPeriodProvider.notifier).state = v,
        ),
        const SizedBox(height: 16),
        ...ref
            .watch(dashboardProvider)
            .when(
              loading: () => const [LoadingView()],
              error: (e, _) => [
                SizedBox(
                  height: 240,
                  child: ErrorView(
                    e,
                    onRetry: () => ref.invalidate(dashboardProvider),
                  ),
                ),
              ],
              data: (d) => _content(context, d),
            ),
      ],
    );
  }

  List<Widget> _content(BuildContext context, Dashboard d) {
    final current = d.bestCurrent;
    return [
      PCard(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              rangeLabel(d.from, d.to).toUpperCase(),
              style: const TextStyle(
                fontSize: 11,
                letterSpacing: 1.1,
                fontWeight: FontWeight.w700,
                color: hfMuted,
              ),
            ),
            const SizedBox(height: 6),
            Text(
              d.rate == null ? '—' : '${d.rate} %',
              style: const TextStyle(
                fontSize: 48,
                fontFamily: 'serif',
                color: hfInk,
              ),
            ),
            Text(
              d.eligible == 0
                  ? 'Aucune cible applicable sur cette période.'
                  : '${d.successful} / ${d.eligible} périodes réussies',
              style: const TextStyle(fontSize: 12, color: hfMuted),
            ),
            const SizedBox(height: 18),
            RateChart(d.bars),
          ],
        ),
      ),
      const SizedBox(height: 12),
      PTile(
        Icons.local_fire_department_outlined,
        current == null
            ? 'Série actuelle'
            : 'Série actuelle · ${current.title}',
        current == null ? '—' : '${current.current} ${current.unitLabel}',
      ),
      PTile(Icons.event_busy_outlined, 'Périodes manquées', '${d.missed}'),
      PTile(Icons.edit_note, 'Réalisations enregistrées', '${d.totalRecords}'),
      const PTitle('Progression des objectifs'),
      if (d.habits.isEmpty)
        const Text(
          'Aucun objectif actif pour le moment.',
          style: TextStyle(color: hfMuted),
        ),
      for (final h in d.habits)
        Padding(
          padding: const EdgeInsets.only(bottom: 10),
          child: PCard(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Text(
                        h.title,
                        style: const TextStyle(
                          fontWeight: FontWeight.w800,
                          color: hfInk,
                        ),
                      ),
                    ),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: h.reached ? hfSage : hfMist,
                        borderRadius: BorderRadius.circular(12),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          if (h.reached)
                            const Icon(Icons.check, size: 14, color: hfSageInk),
                          if (h.reached) const SizedBox(width: 4),
                          Text(
                            h.reached ? 'Atteint' : 'À poursuivre',
                            style: TextStyle(
                              fontSize: 11,
                              fontWeight: FontWeight.w700,
                              color: h.reached ? hfSageInk : hfAction,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 4),
                Text(
                  '${fmt(h.sum)} / ${fmt(h.target)} ${h.unit} · ${h.percent} %',
                  style: const TextStyle(fontSize: 12, color: hfMuted),
                ),
                const SizedBox(height: 10),
                PBar(h.percent / 100, color: h.reached ? hfSageInk : hfAction),
              ],
            ),
          ),
        ),
      const PTitle('Séries'),
      if (d.streaks.isEmpty)
        const Text(
          'Aucune série pour le moment.',
          style: TextStyle(color: hfMuted),
        ),
      for (final s in d.streaks)
        PTile(
          Icons.bolt_outlined,
          s.title,
          'Actuelle ${s.current} · Meilleure ${s.best} ${s.unitLabel}',
        ),
      const SizedBox(height: 20),
      FilledButton(
        style: FilledButton.styleFrom(
          backgroundColor: hfAction,
          minimumSize: const Size(0, 52),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
        onPressed: () => context.go('/bilan/badges'),
        child: const Text('Mes badges'),
      ),
      const SizedBox(height: 8),
      OutlinedButton(
        style: OutlinedButton.styleFrom(
          foregroundColor: hfAction,
          backgroundColor: Colors.white,
          side: const BorderSide(color: hfLine),
          minimumSize: const Size(0, 52),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
        onPressed: () => context.go('/bilan/historique'),
        child: const Text('Historique des saisies'),
      ),
    ];
  }
}

class _Toggle extends StatelessWidget {
  const _Toggle(this.value, this.onChanged);

  final String value;
  final ValueChanged<String> onChanged;

  @override
  Widget build(BuildContext context) {
    Widget pill(String key, String label) {
      final selected = key == value;
      return Expanded(
        child: GestureDetector(
          onTap: () => onChanged(key),
          child: AnimatedContainer(
            duration: const Duration(milliseconds: 200),
            height: 44,
            alignment: Alignment.center,
            margin: const EdgeInsets.symmetric(horizontal: 3),
            decoration: BoxDecoration(
              color: selected ? hfAction : Colors.white,
              borderRadius: BorderRadius.circular(22),
              border: Border.all(color: selected ? hfAction : hfLine),
            ),
            child: Text(
              label,
              style: TextStyle(
                fontWeight: FontWeight.w700,
                color: selected ? Colors.white : hfAction,
              ),
            ),
          ),
        ),
      );
    }

    return Row(
      children: [
        pill('day', 'Jour'),
        pill('week', 'Semaine'),
        pill('month', 'Mois'),
      ],
    );
  }
}
