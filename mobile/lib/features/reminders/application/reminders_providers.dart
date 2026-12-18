import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_timezone/flutter_timezone.dart';

import '../../../core/network/api_failure.dart';
import '../../authentication/application/session_controller.dart';
import '../../habits/application/habits_providers.dart';
import '../../habits/data/habit.dart';
import '../../habits/data/habits_api.dart';
import '../data/reminder.dart';
import '../data/reminders_api.dart';

final habitRemindersProvider = FutureProvider.autoDispose
    .family<List<Reminder>, String>((ref, habitId) {
      if (ref.watch(clientSessionProvider) == null) {
        throw ApiFailure.sessionExpired;
      }
      return ref.watch(remindersApiProvider).list(habitId);
    });

/// Habitudes actives (100 premières) pour l'écran « Sélectionner une habitude ».
final activeHabitsProvider = FutureProvider.autoDispose<List<Habit>>((
  ref,
) async {
  if (ref.watch(clientSessionProvider) == null) {
    throw ApiFailure.sessionExpired;
  }
  ref.watch(habitsRevisionProvider);
  final page = await ref
      .watch(habitsApiProvider)
      .list(
        filters: (
          search: '',
          categoryId: null,
          state: HabitState.active,
          sort: HabitSort.titleAsc,
        ),
        size: 100,
      );
  return page.items;
});

/// Fuseau IANA de l'appareil, avec repli sur Africa/Casablanca.
final deviceTimeZoneProvider = FutureProvider<String>((ref) async {
  try {
    // Selon la version du package : String (<= 4.x) ou objet avec `identifier` (5.x).
    final Object? local = await FlutterTimezone.getLocalTimezone();
    final id = local is String ? local : (local as dynamic).identifier as String;
    if (id.trim().isNotEmpty) return id.trim();
  } on Object {
    // On retombe sur le fuseau par défaut.
  }
  return defaultReminderTimeZone;
});
