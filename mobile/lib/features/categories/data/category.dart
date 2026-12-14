enum CategoryScope { common, personal }

class HabitCategory {
  const HabitCategory({
    required this.id,
    required this.name,
    required this.icon,
    required this.scope,
  });

  factory HabitCategory.fromJson(Object? data) {
    final json = data as Map<String, Object?>;
    return HabitCategory(
      id: json['id'] as int,
      name: json['name'] as String,
      icon: json['icon'] as String?,
      scope: switch (json['scope']) {
        'COMMON' => CategoryScope.common,
        'PERSONAL' => CategoryScope.personal,
        _ => throw const FormatException('Périmètre de catégorie invalide'),
      },
    );
  }

  final int id;
  final String name;
  final String? icon;
  final CategoryScope scope;

  bool get isPersonal => scope == CategoryScope.personal;
}

class CategoryDraft {
  const CategoryDraft({required this.name, this.icon});

  final String name;
  final String? icon;

  Map<String, Object?> toJson() => {
    'name': name.trim(),
    'icon': icon == null || icon!.trim().isEmpty ? null : icon!.trim(),
  };
}
