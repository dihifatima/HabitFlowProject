import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/api_failure.dart';
import '../../../core/network/authenticated_api.dart';
import 'habit.dart';

final habitsApiProvider = Provider(
  (ref) => HabitsApi(ref.watch(authenticatedApiProvider)),
);

class HabitsApi {
  const HabitsApi(this._api);

  static const _path = '/api/client/habits';
  final AuthenticatedApi _api;

  Future<HabitPage> list({
    HabitFilters filters = defaultHabitFilters,
    int page = 0,
    int size = 20,
  }) => _api.request(
    'GET',
    _path,
    query: {
      if (filters.search.trim().isNotEmpty) 'q': filters.search.trim(),
      if (filters.categoryId != null) 'categoryId': filters.categoryId,
      if (filters.state != null) 'state': filters.state!.apiValue,
      'page': page,
      'size': size,
      'sort': filters.sort.apiValue,
    },
    decode: HabitPage.fromJson,
  );

  Future<Habit> detail(String id) async =>
      _api.request('GET', _habitPath(id), decode: Habit.fromJson);

  Future<Habit> create(NewHabit draft) =>
      _api.request('POST', _path, body: draft.toJson(), decode: Habit.fromJson);

  Future<Habit> update(String id, HabitDetails details) async => _api.request(
    'PUT',
    _habitPath(id),
    body: details.toJson(),
    decode: Habit.fromJson,
  );

  Future<void> delete(String id) async =>
      _api.request('DELETE', _habitPath(id), decode: (_) {});

  String _habitPath(String id) {
    if (!isHabitUuid(id)) {
      throw const ApiFailure(
        'Identifiant d’habitude invalide.',
        statusCode: 400,
      );
    }
    return '$_path/$id';
  }
}
