import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/authenticated_api.dart';
import 'category.dart';

final categoriesApiProvider = Provider(
  (ref) => CategoriesApi(ref.watch(authenticatedApiProvider)),
);

class CategoriesApi {
  const CategoriesApi(this._api);

  static const _path = '/api/client/categories';
  final AuthenticatedApi _api;

  Future<List<HabitCategory>> list() => _api.request(
    'GET',
    _path,
    decode: (data) =>
        List.unmodifiable((data as List).map(HabitCategory.fromJson)),
  );

  Future<HabitCategory> create(CategoryDraft draft) => _api.request(
    'POST',
    _path,
    body: draft.toJson(),
    decode: HabitCategory.fromJson,
  );

  Future<HabitCategory> update(int id, CategoryDraft draft) => _api.request(
    'PUT',
    '$_path/$id',
    body: draft.toJson(),
    decode: HabitCategory.fromJson,
  );

  Future<void> delete(int id) =>
      _api.request('DELETE', '$_path/$id', decode: (_) {});
}
