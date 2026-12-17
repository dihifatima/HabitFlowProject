import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/authenticated_api.dart';

final adminApiProvider = Provider(
      (ref) => AdminApi(ref.watch(authenticatedApiProvider)),
);

final adminSearchProvider = StateProvider.autoDispose<String>((_) => '');
final adminStatusFilterProvider = StateProvider.autoDispose<String?>((_) => null);

final adminAccountsProvider = FutureProvider.autoDispose(
      (ref) => ref.watch(adminApiProvider).clients(
    search: ref.watch(adminSearchProvider),
    status: ref.watch(adminStatusFilterProvider),
  ),
);
final adminAccountProvider = FutureProvider.autoDispose.family<AdminAccount, int>(
      (ref, id) => ref.watch(adminApiProvider).account(id),
);
final adminCategoriesProvider = FutureProvider.autoDispose(
      (ref) => ref.watch(adminApiProvider).categories(),
);
final adminStatsProvider = FutureProvider.autoDispose(
      (ref) => ref.watch(adminApiProvider).stats(),
);
final adminRolesProvider = FutureProvider.autoDispose(
      (ref) => ref.watch(adminApiProvider).roles(),
);

String formatDate(DateTime? d) => d == null
    ? '—'
    : '${d.day.toString().padLeft(2, '0')}/${d.month.toString().padLeft(2, '0')}/${d.year}';

class AdminAccount {
  AdminAccount.fromJson(Map<String, dynamic> json)
      : id = json['id'] as int,
        name = '${json['firstname'] ?? ''} ${json['lastname'] ?? ''}'.trim(),
        email = json['email'] as String,
        status = json['status'] as String,
        enabled = json['enabled'] as bool? ?? false,
        roles = (json['roles'] as List? ?? const []).cast<String>(),
        createdAt = DateTime.tryParse('${json['createdAt']}'),
        lastActiveAt = DateTime.tryParse('${json['lastActiveAt']}'),
        blockReason = json['blockReason'] as String?;

  final int id;
  final String name;
  final String email;
  final String status;
  final bool enabled;
  final List<String> roles;
  final DateTime? createdAt;
  final DateTime? lastActiveAt;
  final String? blockReason;

  bool get isActive => status == 'ACTIVE';
  bool get isArchived => status == 'ARCHIVED';
  String get statusLabel =>
      isActive ? 'Actif' : (isArchived ? 'Archivé' : 'Désactivé');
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

class DailyCount {
  DailyCount(Map<String, dynamic> json)
      : date = DateTime.parse(json['date'] as String),
        count = json['count'] as int;

  final DateTime date;
  final int count;
}

class AdminStats {
  AdminStats.fromJson(Map<String, dynamic> json)
      : totalUsers = json['totalUsers'] as int,
        activeUsers = json['activeUsers'] as int,
        inactiveUsers = json['inactiveUsers'] as int,
        newLast7Days = json['newLast7Days'] as int,
        newLast30Days = json['newLast30Days'] as int,
        commonCategories = json['commonCategories'] as int,
        daily = (json['registrationsLast7Days'] as List)
            .map((e) => DailyCount(e as Map<String, dynamic>))
            .toList();

  final int totalUsers, activeUsers, inactiveUsers;
  final int newLast7Days, newLast30Days, commonCategories;
  final List<DailyCount> daily;
}

class RoleInfo {
  RoleInfo.fromJson(Map<String, dynamic> json)
      : name = json['name'] as String,
        description = json['description'] as String? ?? '',
        permissions = (json['permissions'] as List).cast<String>(),
        userCount = json['userCount'] as int;

  final String name, description;
  final List<String> permissions;
  final int userCount;
}

class AdminApi {
  AdminApi(this._api);

  final AuthenticatedApi _api;
  static const _clients = 'api/admin/clients';
  static const _categories = 'api/admin/categories';

  Future<List<AdminAccount>> clients({String search = '', String? status}) {
    final query = [
      'size=100',
      if (status != null) 'status=$status',
      if (search.trim().isNotEmpty)
        'search=${Uri.encodeQueryComponent(search.trim())}',
    ].join('&');
    return _api.request(
      'GET',
      '$_clients?$query',
      decode: (data) => ((data as Map<String, dynamic>)['content'] as List)
          .map((e) => AdminAccount.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }

  Future<AdminAccount> account(int id) => _api.request(
    'GET',
    '$_clients/$id',
    decode: (data) => AdminAccount.fromJson(data as Map<String, dynamic>),
  );

  Future<void> setBlocked(int id, bool blocked, {String? reason}) =>
      _api.request(
        'PATCH',
        '$_clients/$id/${blocked ? 'block' : 'unblock'}',
        body: blocked && reason != null && reason.isNotEmpty
            ? {'reason': reason}
            : null,
        decode: (_) {},
      );

  Future<void> updateRoles(int id, List<String> roles) => _api.request(
    'PUT',
    '$_clients/$id/roles',
    body: {'roles': roles},
    decode: (_) {},
  );

  Future<List<RoleInfo>> roles() => _api.request(
    'GET',
    'api/admin/roles',
    decode: (data) => (data as List)
        .map((e) => RoleInfo.fromJson(e as Map<String, dynamic>))
        .toList(),
  );

  Future<AdminStats> stats() => _api.request(
    'GET',
    'api/admin/stats',
    decode: (data) => AdminStats.fromJson(data as Map<String, dynamic>),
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