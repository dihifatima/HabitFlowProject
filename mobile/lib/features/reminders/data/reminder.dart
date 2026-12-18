import 'package:flutter/material.dart' show TimeOfDay;

const maxRemindersPerHabit = 5;
const defaultReminderTimeZone = 'Africa/Casablanca';

enum ReminderDay {
  monday('MONDAY', 'Lun', 'Lundi'),
  tuesday('TUESDAY', 'Mar', 'Mardi'),
  wednesday('WEDNESDAY', 'Mer', 'Mercredi'),
  thursday('THURSDAY', 'Jeu', 'Jeudi'),
  friday('FRIDAY', 'Ven', 'Vendredi'),
  saturday('SATURDAY', 'Sam', 'Samedi'),
  sunday('SUNDAY', 'Dim', 'Dimanche');

  const ReminderDay(this.apiValue, this.shortLabel, this.label);

  final String apiValue;
  final String shortLabel;
  final String label;

  static ReminderDay fromJson(Object? value) => values.firstWhere(
    (day) => day.apiValue == value,
    orElse: () => throw const FormatException('Jour invalide'),
  );
}

class Reminder {
  const Reminder({
    required this.id,
    required this.habitId,
    required this.time,
    required this.days,
    required this.timeZone,
    required this.enabled,
  });

  factory Reminder.fromJson(Object? data) {
    final json = data as Map<String, Object?>;
    return Reminder(
      id: _readUuid(json['id']),
      habitId: _readUuid(json['habitId']),
      time: parseReminderTime(json['reminderTime']),
      days: List.unmodifiable(
        (json['daysOfWeek'] as List).map(ReminderDay.fromJson),
      ),
      timeZone: json['timeZone'] as String,
      enabled: json['enabled'] as bool,
    );
  }

  final String id;
  final String habitId;
  final TimeOfDay time;
  final List<ReminderDay> days;
  final String timeZone;
  final bool enabled;
}

class ReminderDraft {
  const ReminderDraft({
    required this.time,
    required this.days,
    required this.timeZone,
    required this.enabled,
  });

  final TimeOfDay time;
  final Set<ReminderDay> days;
  final String timeZone;
  final bool enabled;

  Map<String, Object?> toJson() => {
    'reminderTime': formatApiTime(time),
    'daysOfWeek': [
      for (final day in ReminderDay.values)
        if (days.contains(day)) day.apiValue,
    ],
    'timeZone': timeZone,
    'enabled': enabled,
  };
}

// Le serveur renvoie "08:30:00" ; on accepte aussi "08:30".
final _timePattern = RegExp(
  r'^([01]\d|2[0-3]):([0-5]\d)(?::[0-5]\d(?:\.\d+)?)?$',
);

TimeOfDay parseReminderTime(Object? value) {
  final match = value is String ? _timePattern.firstMatch(value) : null;
  if (match == null) throw const FormatException('Heure invalide');
  return TimeOfDay(
    hour: int.parse(match[1]!),
    minute: int.parse(match[2]!),
  );
}

String formatApiTime(TimeOfDay time) =>
    '${time.hour.toString().padLeft(2, '0')}:'
    '${time.minute.toString().padLeft(2, '0')}';

String describeDays(Iterable<ReminderDay> days) {
  final selected = ReminderDay.values.where(days.contains).toList();
  if (selected.length == ReminderDay.values.length) return 'Tous les jours';
  return selected.map((day) => day.shortLabel).join(', ');
}

final _uuid = RegExp(
  r'^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$',
  caseSensitive: false,
);

String _readUuid(Object? value) {
  if (value is! String || !_uuid.hasMatch(value)) {
    throw const FormatException('Identifiant de rappel invalide');
  }
  return value;
}
