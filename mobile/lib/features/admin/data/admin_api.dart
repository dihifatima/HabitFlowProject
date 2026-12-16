import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/authenticated_api.dart';

final adminApiProvider = Provider(
      (ref) => AdminApi(ref.watch(authenticatedApiProvider)),
);

final adminAccountsProvider = FutureProvider.autoDispose((ref) async {
  final api = ref.watch(adminApiProvider);
  final (accounts, active, categories) = await (
  api.clients(),
  api.activeCount(),
  api.categories(),
  ).wait;
  return (accounts: accounts, active: active, categories: categories.length);
});

final adminCategoriesProvider = FutureProvider.autoDispose(
      (ref) => ref.watch(adminApiProvider).categories(),
);

class AdminAccount {
  AdminAccount.fromJson(Map<String, dynamic> json)
      : id = json['id'] as int,
        name = '${json['firstname'] ?? ''} ${json['lastname'] ?? ''}'.trim(),
        email = json['email'] as String,
        status = json['status'] as String;

  final int id;
  final String name;
  final String email;
  final String status;
  bool get isActive => status == 'ACTIVE';
}

class AdminCategory {
  AdminCategory.fromJson(Map<String, dynamic> json)
      : id = json['id'] as int,
        name = json['name'] as String,
        icon = json['icon'] as String?;

  final int id;
  final String name;
  final String? icon;
}

class AdminApi {
  AdminApi(this._api);

  final AuthenticatedApi _api;
  static const _clients = 'api/admin/clients';
  static const _categories = 'api/admin/categories';

  Future<List<AdminAccount>> clients() => _api.request(
    'GET',
    '$_clients?size=100',
    decode: (data) => ((data as Map<String, dynamic>)['content'] as List)
        .map((e) => AdminAccount.fromJson(e as Map<String, dynamic>))
        .toList(),
  );

  Future<int> activeCount() => _api.request(
    'GET',
    '$_clients?status=ACTIVE&size=1',
    decode: (data) => (data as Map<String, dynamic>)['totalElements'] as int,
  );

  Future<void> setBlocked(int id, bool blocked) => _api.request(
    'PATCH',
    '$_clients/$id/${blocked ? 'block' : 'unblock'}',
    decode: (_) {},
  );

  Future<List<AdminCategory>> categories() => _api.request(
    'GET',
    _categories,
    decode: (data) => (data as List)
        .map((e) => AdminCategory.fromJson(e as Map<String, dynamic>))
        .toList(),
  );

  Future<void> saveCategory(String name, {AdminCategory? current}) =>
      _api.request(
        current == null ? 'POST' : 'PUT',
        current == null ? _categories : '$_categories/${current.id}',
        body: {'name': name, 'icon': current?.icon},
        decode: (_) {},
      );

  Future<void> deleteCategory(int id) =>
      _api.request('DELETE', '$_categories/$id', decode: (_) {});
}