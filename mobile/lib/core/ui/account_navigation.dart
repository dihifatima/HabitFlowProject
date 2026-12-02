import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../features/notifications/data/notifications_api.dart';

class AccountNavigation extends ConsumerWidget {
  const AccountNavigation({super.key, required this.selectedIndex});

  final int selectedIndex;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final unread = ref.watch(unreadNotificationsProvider).valueOrNull ?? 0;
    const icon = Icon(Icons.notifications_none_rounded);
    const selected = Icon(Icons.notifications_rounded);
    return NavigationBar(
      selectedIndex: selectedIndex,
      onDestinationSelected: (index) =>
          context.go(index == 0 ? '/profil' : '/notifications'),
      destinations: [
        const NavigationDestination(
          icon: Icon(Icons.person_outline_rounded),
          selectedIcon: Icon(Icons.person_rounded),
          label: 'Profil',
        ),
        NavigationDestination(
          icon: unread == 0 ? icon : Badge.count(count: unread, child: icon),
          selectedIcon: unread == 0
              ? selected
              : Badge.count(count: unread, child: selected),
          label: 'Notifications',
          tooltip: unread == 0
              ? 'Notifications'
              : 'Notifications non lues · $unread',
        ),
      ],
    );
  }
}
