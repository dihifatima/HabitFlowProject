import '../../categories/data/category.dart';

enum HabitFrequency {
  daily('DAILY', 'Quotidienne'),
  weekly('WEEKLY', 'Hebdomadaire');

  const HabitFrequency(this.apiValue, this.label);

  final String apiValue;
  final String label;

  static HabitFrequency fromJson(Object? value) => switch (value) {
    'DAILY' => daily,
    'WEEKLY' => weekly,
    _ => throw const FormatException('Fréquence invalide'),
  };
}

enum HabitState {
  active('ACTIVE', 'Active'),
  archived('ARCHIVED', 'Archivée');

  const HabitState(this.apiValue, this.label);

  final String apiValue;
  final String label;

  static HabitState fromJson(Object? value) => switch (value) {
    'ACTIVE' => active,
    'ARCHIVED' => archived,
    _ => throw const FormatException('État invalide'),
  };
}

enum HabitSort {
  titleAsc('title,asc', 'Titre (A–Z)'),
  titleDesc('title,desc', 'Titre (Z–A)'),
  recent('startDate,desc', 'Début le plus récent'),
  oldest('startDate,asc', 'Début le plus ancien');

  const HabitSort(this.apiValue, this.label);

  final String apiValue;
  final String label;
}

typedef HabitFilters = ({
  String search,
  int? categoryId,
  HabitState? state,
  HabitSort sort,
});

const HabitFilters defaultHabitFilters = (
  search: '',
  categoryId: null,
  state: null,
  sort: HabitSort.titleAsc,
);

class HabitGoal {
  const HabitGoal({
    required this.id,
    required this.target,
    required this.validFrom,
    required this.validUntil,
  });

  factory HabitGoal.fromJson(Object? data) {
    final json = data as Map<String, Object?>;
    return HabitGoal(
      id: _readUuid(json['id']),
      target: json['target'] as num,
      validFrom: _readDate(json['validFrom']),
      validUntil: _readOptionalDate(json['validUntil']),
    );
  }

  final String id;
  final num target;
  final DateTime validFrom;
  final DateTime? validUntil;
}

class HabitRecord {
  const HabitRecord({
    required this.id,
    required this.recordDate,
    required this.quantity,
  });

  factory HabitRecord.fromJson(Object? data) {
    final json = data as Map<String, Object?>;
    return HabitRecord(
      id: _readUuid(json['id']),
      recordDate: _readDate(json['recordDate']),
      quantity: json['quantity'] as num,
    );
  }

  final String id;
  final DateTime recordDate;
  final num quantity;
}

class HabitRecordPage {
  const HabitRecordPage({
    required this.items,
    required this.page,
    required this.totalPages,
  });

  factory HabitRecordPage.fromJson(Object? data) {
    final json = data as Map<String, Object?>;
    return HabitRecordPage(
      items: List.unmodifiable(
        (json['items'] as List).map(HabitRecord.fromJson),
      ),
      page: json['page'] as int,
      totalPages: json['totalPages'] as int,
    );
  }

  final List<HabitRecord> items;
  final int page;
  final int totalPages;

  bool get hasMore => page + 1 < totalPages;
}

class Habit {
  const Habit({
    required this.id,
    required this.title,
    required this.description,
    required this.category,
    required this.unit,
    required this.frequency,
    required this.startDate,
    required this.archivedOn,
    required this.state,
    required this.initialGoal,
  });

  factory Habit.fromJson(Object? data) {
    final json = data as Map<String, Object?>;
    final goal = json['initialGoal'];
    return Habit(
      id: _readUuid(json['id']),
      title: json['title'] as String,
      description: json['description'] as String?,
      category: HabitCategory.fromJson(json['category']),
      unit: json['unit'] as String,
      frequency: HabitFrequency.fromJson(json['frequency']),
      startDate: _readDate(json['startDate']),
      archivedOn: _readOptionalDate(json['archivedOn']),
      state: HabitState.fromJson(json['state']),
      initialGoal: goal == null ? null : HabitGoal.fromJson(goal),
    );
  }

  final String id;
  final String title;
  final String? description;
  final HabitCategory category;
  final String unit;
  final HabitFrequency frequency;
  final DateTime startDate;
  final DateTime? archivedOn;
  final HabitState state;
  final HabitGoal? initialGoal;
}

class HabitPage {
  const HabitPage({
    required this.items,
    required this.page,
    required this.size,
    required this.totalElements,
    required this.totalPages,
  });

  factory HabitPage.fromJson(Object? data) {
    final json = data as Map<String, Object?>;
    return HabitPage(
      items: List.unmodifiable((json['items'] as List).map(Habit.fromJson)),
      page: json['page'] as int,
      size: json['size'] as int,
      totalElements: json['totalElements'] as int,
      totalPages: json['totalPages'] as int,
    );
  }

  final List<Habit> items;
  final int page;
  final int size;
  final int totalElements;
  final int totalPages;
}

class HabitDetails {
  const HabitDetails({
    required this.title,
    required this.description,
    required this.categoryId,
  });

  final String title;
  final String description;
  final int categoryId;

  Map<String, Object?> toJson() => {
    'title': title.trim(),
    'description': description.trim().isEmpty ? null : description.trim(),
    'categoryId': categoryId,
  };
}

class NewHabit {
  const NewHabit({
    required this.details,
    required this.unit,
    required this.frequency,
    required this.startDate,
    required this.initialTarget,
  });

  final HabitDetails details;
  final String unit;
  final HabitFrequency frequency;
  final DateTime startDate;
  final num initialTarget;

  Map<String, Object?> toJson() => {
    ...details.toJson(),
    'unit': unit.trim(),
    'frequency': frequency.apiValue,
    'startDate': isoHabitDate(startDate),
    'initialTarget': initialTarget,
  };
}

String isoHabitDate(DateTime date) =>
    '${date.year.toString().padLeft(4, '0')}-'
    '${date.month.toString().padLeft(2, '0')}-'
    '${date.day.toString().padLeft(2, '0')}';

final _decimalInput = RegExp(r'^[0-9]+(?:[,.][0-9]{1,3})?$');

num? parseInitialTarget(String value) {
  final parsed = parseHabitQuantity(value);
  return parsed == 0 ? null : parsed;
}

num? parseHabitQuantity(String value) {
  final text = value.trim();
  if (!_decimalInput.hasMatch(text)) return null;
  final parsed = num.tryParse(text.replaceFirst(',', '.'));
  if (parsed == null || parsed > 999999999.999) return null;
  return parsed;
}

String formatHabitQuantity(num value) => value
    .toStringAsFixed(3)
    .replaceFirst(RegExp(r'\.?0+$'), '')
    .replaceFirst('.', ',');

final _uuid = RegExp(
  r'^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$',
  caseSensitive: false,
);

bool isHabitUuid(String value) => _uuid.hasMatch(value);

String _readUuid(Object? value) {
  if (value is! String || !isHabitUuid(value)) {
    throw const FormatException('Identifiant d’habitude ou de cible invalide');
  }
  return value;
}

DateTime _readDate(Object? value) {
  final source = value as String;
  final date = DateTime.tryParse(source);
  if (date == null || isoHabitDate(date) != source) {
    throw const FormatException('Date civile invalide');
  }
  return date;
}

DateTime? _readOptionalDate(Object? value) =>
    value == null ? null : _readDate(value);
