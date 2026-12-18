import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../features/notifications/data/notifications_api.dart';

enum AccountDestination { habits, profile, notifications, progress }

class AccountNavigation extends ConsumerWidget {
  const AccountNavigation({super.key, required this.selected});

  final AccountDestination selected;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final unread = ref.watch(unreadNotificationsProvider).valueOrNull ?? 0;
    const icon = Icon(Icons.notifications_none_rounded);
    const selectedBell = Icon(Icons.notifications_rounded);
    return NavigationBar(
      selectedIndex: selected.index,
      onDestinationSelected: (index) =>
          context.go(switch (AccountDestination.values[index]) {
            AccountDestination.habits => '/habitudes',
            AccountDestination.profile => '/profil',
            AccountDestination.notifications => '/notifications',
            AccountDestination.progress => '/bilan',
          }),
      destinations: [
        const NavigationDestination(
          icon: Icon(Icons.checklist_outlined),
          selectedIcon: Icon(Icons.checklist_rounded),
          label: 'Habitudes',
        ),
        const NavigationDestination(
          icon: Icon(Icons.person_outline_rounded),
          selectedIcon: Icon(Icons.person_rounded),
          label: 'Profil',
        ),
        NavigationDestination(
          icon: unread == 0 ? icon : Badge.count(count: unread, child: icon),
          selectedIcon: unread == 0
              ? selectedBell
              : Badge.count(count: unread, child: selectedBell),
          label: 'Notifications',
          tooltip: unread == 0
              ? 'Notifications'
              : 'Notifications non lues · $unread',
        ),
        const NavigationDestination(
          icon: Icon(Icons.insights_outlined),
          selectedIcon: Icon(Icons.insights),
          label: 'Bilan',
        ),
      ],
    );
  }
}
