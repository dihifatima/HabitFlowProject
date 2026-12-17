const habitId = 'e05b9504-81ec-4156-a6a0-ef7854c8c298';
const otherHabitId = '7df6870a-e05b-4300-8beb-34345d958944';
const goalId = '32387156-ba29-4e07-999b-ca176e4a8c84';

const commonCategory = <String, Object?>{
  'id': 2,
  'name': 'Lecture',
  'icon': 'book',
  'scope': 'COMMON',
};

const personalCategory = <String, Object?>{
  'id': 10,
  'name': 'Hydratation',
  'icon': 'droplet',
  'scope': 'PERSONAL',
};

Map<String, Object?> habitJson({
  String id = habitId,
  String title = 'Boire de l’eau',
  String? description = 'Un verre au lever',
  Map<String, Object?> category = commonCategory,
  num target = 2,
  String unit = 'L',
}) => {
  'id': id,
  'title': title,
  'description': description,
  'category': category,
  'unit': unit,
  'frequency': 'DAILY',
  'startDate': '2026-11-20',
  'archivedOn': null,
  'state': 'ACTIVE',
  'createdAt': '2026-12-13T15:05:40.380446',
  'updatedAt': '2026-12-13T15:05:40.380446',
  'initialGoal': {
    'id': goalId,
    'target': target,
    'validFrom': '2026-11-20',
    'validUntil': null,
  },
};

Map<String, Object?> habitPageJson(
  List<Map<String, Object?>> items, {
  int page = 0,
  int totalPages = 1,
  int? totalElements,
}) => {
  'items': items,
  'page': page,
  'size': 20,
  'totalElements': totalElements ?? items.length,
  'totalPages': totalPages,
};
