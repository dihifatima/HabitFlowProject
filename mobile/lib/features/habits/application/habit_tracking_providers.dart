import 'dart:math';

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_failure.dart';
import '../../authentication/application/session_controller.dart';
import '../data/habit.dart';
import '../data/habit_tracking_api.dart';

final habitCalendarProvider = FutureProvider<HabitCalendar>((ref) async {
  const channel = MethodChannel('habitflow/calendar');
  try {
    final timeZone = await channel.invokeMethod<String>('timeZone');
    if (timeZone != null && (timeZone.contains('/') || timeZone == 'UTC')) {
      return HabitCalendar(timeZone, DateTime.now);
    }
  } on MissingPluginException {
    // Use UTC on platforms without the Android channel.
  } on PlatformException {
    // Keep the civil date aligned with the fallback zone.
  }
  return HabitCalendar('UTC', () => DateTime.now().toUtc());
});

class HabitCalendar {
  const HabitCalendar(this.timeZone, this.now);

  final String timeZone;
  final DateTime Function() now;

  DateTime get today {
    final date = now();
    return DateTime(date.year, date.month, date.day);
  }
}

final habitTrackingRevisionProvider = StateProvider.autoDispose
    .family<int, String>((ref, id) => 0);

final habitGoalsProvider = FutureProvider.autoDispose
    .family<List<HabitGoal>, String>((ref, id) {
      if (ref.watch(clientSessionProvider) == null) {
        throw ApiFailure.sessionExpired;
      }
      ref.watch(habitTrackingRevisionProvider(id));
      return ref.watch(habitTrackingApiProvider).goals(id);
    });

typedef HabitRecordFilter = ({String habitId, DateTime? date, int page});

final habitRecordsProvider = FutureProvider.autoDispose
    .family<HabitRecordPage, HabitRecordFilter>((ref, filter) {
      if (ref.watch(clientSessionProvider) == null) {
        throw ApiFailure.sessionExpired;
      }
      ref.watch(habitTrackingRevisionProvider(filter.habitId));
      return ref
          .watch(habitTrackingApiProvider)
          .records(
            filter.habitId,
            from: filter.date,
            to: filter.date,
            page: filter.page,
          );
    });

typedef HabitProgressRequest = ({Habit habit, DateTime date});
typedef HabitProgress = ({HabitGoal? goal, int quantityInThousandths});

final habitProgressProvider = FutureProvider.autoDispose
    .family<HabitProgress, HabitProgressRequest>((ref, request) async {
      if (ref.watch(clientSessionProvider) == null) {
        throw ApiFailure.sessionExpired;
      }
      final (habit: habit, date: date) = request;
      ref.watch(habitTrackingRevisionProvider(habit.id));
      final api = ref.watch(habitTrackingApiProvider);
      final calendar = await ref.watch(habitCalendarProvider.future);
      final goal = await api.applicableGoal(habit.id, date);
      if (goal == null) return (goal: null, quantityInThousandths: 0);

      var from = periodStart(habit, date);
      if (goal.validFrom.isAfter(from)) from = goal.validFrom;
      final periodEnd = habit.frequency == HabitFrequency.daily
          ? date
          : shiftHabitDate(date, DateTime.sunday - date.weekday);
      var to = periodEnd.isAfter(calendar.today) ? calendar.today : periodEnd;
      for (final end in [goal.validUntil, habit.archivedOn].nonNulls) {
        if (!end.isAfter(to)) to = shiftHabitDate(end, -1);
      }
      var sum = 0;
      if (!from.isAfter(to)) {
        HabitRecordPage result;
        var page = 0;
        do {
          result = await api.records(
            habit.id,
            from: from,
            to: to,
            page: page,
            size: 100,
          );
          sum += result.items.fold(
            0,
            (total, row) => total + (row.quantity * 1000).round(),
          );
          page++;
        } while (result.hasMore);
      }
      return (goal: goal, quantityInThousandths: sum);
    });

DateTime shiftHabitDate(DateTime date, int days) =>
    DateTime(date.year, date.month, date.day + days);

DateTime periodStart(Habit habit, DateTime date) {
  final first = habit.frequency == HabitFrequency.daily
      ? date
      : shiftHabitDate(date, DateTime.monday - date.weekday);
  return first.isBefore(habit.startDate) ? habit.startDate : first;
}

DateTime nextHabitPeriod(Habit habit, DateTime today) => shiftHabitDate(
  today,
  habit.frequency == HabitFrequency.daily ? 1 : 8 - today.weekday,
);

String newRecordClientKey() {
  final random = Random.secure();
  final bytes = List.generate(16, (_) => random.nextInt(256));
  bytes[6] = (bytes[6] & 0x0f) | 0x40;
  bytes[8] = (bytes[8] & 0x3f) | 0x80;
  final hex = bytes
      .map((value) => value.toRadixString(16).padLeft(2, '0'))
      .join();
  return '${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-'
      '${hex.substring(16, 20)}-${hex.substring(20)}';
}
