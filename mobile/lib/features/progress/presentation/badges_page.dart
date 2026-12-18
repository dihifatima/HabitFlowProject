import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../core/ui/account_ui.dart';
import '../data/progress_api.dart';
import 'progress_widgets.dart';

class BadgesPage extends ConsumerWidget {
  const BadgesPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    ref.listen(badgesProvider, (_, next) {
      next.whenData((d) {
        if (d.newBadges.isNotEmpty) showBadgeReward(context, d.newBadges);
      });
    });
    return PScaffold(
      title: 'Mes badges',
      subtitle: 'Vos réussites enregistrées',
      backTo: '/bilan',
      onRefresh: () async {
        ref.invalidate(badgesProvider);
        await ref.read(badgesProvider.future);
      },
      children: ref
          .watch(badgesProvider)
          .when(
            loading: () => const [LoadingView()],
            error: (e, _) => [
              SizedBox(
                height: 240,
                child: ErrorView(
                  e,
                  onRetry: () => ref.invalidate(badgesProvider),
                ),
              ),
            ],
            data: (d) {
              final won = d.badges.where((b) => b.obtained).length;
              return [
                PCard(
                  child: Row(
                    children: [
                      Text(
                        '$won / ${d.badges.length}',
                        style: const TextStyle(
                          fontSize: 40,
                          fontFamily: 'serif',
                          color: hfInk,
                        ),
                      ),
                      const SizedBox(width: 16),
                      Expanded(
                        child: Text(
                          'badges obtenus\nMeilleure série : ${d.bestStreak} période(s)',
                          style: const TextStyle(color: hfMuted, height: 1.4),
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 16),
                for (final b in d.badges)
                  Padding(
                    padding: const EdgeInsets.only(bottom: 10),
                    child: PCard(
                      child: Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Medal(badge: b),
                          const SizedBox(width: 14),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  b.label,
                                  style: const TextStyle(
                                    fontWeight: FontWeight.w800,
                                    fontSize: 15,
                                    color: hfInk,
                                  ),
                                ),
                                const SizedBox(height: 2),
                                Text(
                                  b.description,
                                  style: const TextStyle(
                                    fontSize: 12,
                                    color: hfMuted,
                                  ),
                                ),
                                const SizedBox(height: 8),
                                if (b.obtained)
                                  Container(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 10,
                                      vertical: 4,
                                    ),
                                    decoration: BoxDecoration(
                                      color: hfSage,
                                      borderRadius: BorderRadius.circular(12),
                                    ),
                                    child: Text(
                                      'Acquis le ${longDate(b.awardedOn ?? DateTime.now())}',
                                      style: const TextStyle(
                                        fontSize: 11,
                                        fontWeight: FontWeight.w700,
                                        color: hfSageInk,
                                      ),
                                    ),
                                  )
                                else ...[
                                  PBar(d.bestStreak / b.threshold),
                                  const SizedBox(height: 4),
                                  Text(
                                    '${d.bestStreak.clamp(0, b.threshold)} / ${b.threshold}',
                                    style: const TextStyle(
                                      fontSize: 11,
                                      color: hfMuted,
                                    ),
                                  ),
                                ],
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                const SizedBox(height: 10),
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
                  onPressed: () => context.go('/bilan'),
                  child: const Text('Revenir aux statistiques'),
                ),
              ];
            },
          ),
    );
  }
}
