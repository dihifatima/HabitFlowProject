import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/authenticated_api.dart';

final progressApiProvider = Provider(
      (ref) => ProgressApi(ref.watch(authenticatedApiProvider)),
);

final progressPeriodProvider = StateProvider<String>((_) => 'week');

final dashboardProvider = FutureProvider.autoDispose<Dashboard>(
      (ref) => ref.watch(progressApiProvider).dashboard(ref.watch(progressPeriodProvider)),
);

final badgesProvider = FutureProvider.autoDispose<BadgesData>(
      (ref) => ref.watch(progressApiProvider).badges(),
);

class HistoryFilter {
  const HistoryFilter({this.habitId, this.range, this.size = 30});

  final String? habitId;
  final DateTimeRange? range;
  final int size;

  HistoryFilter copyWith({
    String? habitId,
    DateTimeRange? range,
    int? size,
    bool clearHabit = false,
    bool clearRange = false,
  }) => HistoryFilter(
    habitId: clearHabit ? null : (habitId ?? this.habitId),
    range: clearRange ? null : (range ?? this.range),
    size: size ?? this.size,
  );

  bool get isEmpty => habitId == null && range == null;
}

final historyFilterProvider = StateProvider.autoDispose<HistoryFilter>(
      (_) => const HistoryFilter(),
);

final historyProvider = FutureProvider.autoDispose<HistoryData>(
      (ref) => ref.watch(progressApiProvider).history(ref.watch(historyFilterProvider)),
);

String _iso(DateTime d) =>
    '${d.year}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

List<T> _list<T>(Object? v, T Function(Map<String, dynamic>) f) =>
    (v as List? ?? const []).map((e) => f(e as Map<String, dynamic>)).toList();

class BarData {
  BarData(Map<String, dynamic> j)
      : label = j['label'] as String,
        rate = j['rate'] as int?,
        successful = j['successful'] as int,
        eligible = j['eligible'] as int,
        from = DateTime.parse(j['from'] as String),
        to = DateTime.parse(j['to'] as String);

  final String label;
  final int? rate;
  final int successful, eligible;
  final DateTime from, to;
}

class HabitProgress {
  HabitProgress(Map<String, dynamic> j)
      : id = j['id'] as String,
        title = j['title'] as String,
        unit = j['unit'] as String? ?? '',
        target = (j['target'] as num).toDouble(),
        sum = (j['sum'] as num).toDouble(),
        percent = j['percent'] as int,
        reached = j['status'] == 'REACHED';

  final String id, title, unit;
  final double target, sum;
  final int percent;
  final bool reached;
}

class StreakData {
  StreakData(Map<String, dynamic> j)
      : habitId = j['habitId'] as String,
        title = j['title'] as String,
        weekly = j['frequency'] == 'WEEKLY',
        current = j['current'] as int,
        best = j['best'] as int;

  final String habitId, title;
  final bool weekly;
  final int current, best;

  String get unitLabel => weekly ? 'semaines' : 'jours';
}

class BadgeData {
  BadgeData(Map<String, dynamic> j)
      : code = j['code'] as String,
        label = j['label'] as String,
        description = j['description'] as String,
        threshold = j['threshold'] as int,
        obtained = j['obtained'] as bool,
        awardedOn = DateTime.tryParse('${j['awardedOn']}');

  final String code, label, description;
  final int threshold;
  final bool obtained;
  final DateTime? awardedOn;
}

class Dashboard {
  Dashboard(Map<String, dynamic> j)
      : from = DateTime.parse(j['from'] as String),
        to = DateTime.parse(j['to'] as String),
        rate = j['rate'] as int?,
        successful = j['successful'] as int,
        eligible = j['eligible'] as int,
        missed = j['missed'] as int,
        totalRecords = j['totalRecords'] as int,
        bars = _list(j['bars'], BarData.new),
        habits = _list(j['habits'], HabitProgress.new),
        streaks = _list(j['streaks'], StreakData.new),
        bestCurrent = j['bestCurrent'] == null
            ? null
            : StreakData(j['bestCurrent'] as Map<String, dynamic>),
        newBadges = _list(j['newBadges'], BadgeData.new);

  final DateTime from, to;
  final int? rate;
  final int successful, eligible, missed, totalRecords;
  final List<BarData> bars;
  final List<HabitProgress> habits;
  final List<StreakData> streaks;
  final StreakData? bestCurrent;
  final List<BadgeData> newBadges;
}

class BadgesData {
  BadgesData(Map<String, dynamic> j)
      : bestStreak = j['bestStreak'] as int,
        badges = _list(j['badges'], BadgeData.new),
        newBadges = _list(j['newBadges'], BadgeData.new);

  final int bestStreak;
  final List<BadgeData> badges, newBadges;
}

class HistoryItem {
  HistoryItem(Map<String, dynamic> j)
      : id = j['id'] as String,
        habitTitle = j['habitTitle'] as String,
        unit = j['unit'] as String? ?? '',
        date = DateTime.parse(j['date'] as String),
        quantity = (j['quantity'] as num).toDouble();

  final String id, habitTitle, unit;
  final DateTime date;
  final double quantity;
}

class DayStatus {
  DayStatus(Map<String, dynamic> j)
      : date = DateTime.parse(j['date'] as String),
        status = j['status'] as String;

  final DateTime date;
  final String status; // SUCCESS, INCOMPLETE, NONE
}

class HistoryData {
  HistoryData(Map<String, dynamic> j)
      : items = _list(j['items'], HistoryItem.new),
        days = _list(j['days'], DayStatus.new),
        totalElements = j['totalElements'] as int;

  final List<HistoryItem> items;
  final List<DayStatus> days;
  final int totalElements;
}

class ProgressApi {
  ProgressApi(this._api);

  final AuthenticatedApi _api;
  static const _base = 'api/client/progress';

  Future<Dashboard> dashboard(String period) => _api.request(
    'GET',
    '$_base/dashboard?period=$period&asOf=${_iso(DateTime.now())}',
    decode: (d) => Dashboard(d as Map<String, dynamic>),
  );

  Future<BadgesData> badges() => _api.request(
    'GET',
    '$_base/badges?asOf=${_iso(DateTime.now())}',
    decode: (d) => BadgesData(d as Map<String, dynamic>),
  );

  Future<HistoryData> history(HistoryFilter f) {
    final q = [
      'size=${f.size}',
      'asOf=${_iso(DateTime.now())}',
      if (f.habitId != null) 'habitId=${Uri.encodeQueryComponent(f.habitId!)}',
      if (f.range != null) 'from=${_iso(f.range!.start)}',
      if (f.range != null) 'to=${_iso(f.range!.end)}',
    ].join('&');
    return _api.request(
      'GET',
      '$_base/history?$q',
      decode: (d) => HistoryData(d as Map<String, dynamic>),
    );
  }
}