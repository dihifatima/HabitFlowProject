import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/authenticated_api.dart';

final notificationsApiProvider = Provider(
  (ref) => NotificationsApi(ref.watch(authenticatedApiProvider)),
);

final notificationsProvider =
    FutureProvider.autoDispose<List<InboxNotification>>(
      (ref) => ref.watch(notificationsApiProvider).list(),
    );

final unreadNotificationsProvider = FutureProvider.autoDispose<int>(
  (ref) => ref.watch(notificationsApiProvider).unreadCount(),
);

class InboxNotification {
  InboxNotification.fromJson(Object? data)
    : this._(data as Map<String, dynamic>);

  InboxNotification._(Map<String, dynamic> json)
    : id = json['id'] as int,
      read = json['read'] as bool,
      createdAt = DateTime.tryParse(json['createdAt'] as String? ?? '');

  final int id;
  final bool read;
  final DateTime? createdAt;
}

class NotificationsApi {
  NotificationsApi(this._api);

  final AuthenticatedApi _api;
  static const _path = 'api/notifications';

  Future<List<InboxNotification>> list() =>
      _api.request('GET', _path, decode: _decodeList);

  Future<int> unreadCount() => _api.request(
    'GET',
    '$_path/unread-count',
    decode: (data) => (data as List).length,
  );

  Future<void> markRead(int id) =>
      _api.request('PATCH', '$_path/$id/read', plainText: true, decode: (_) {});

  static List<InboxNotification> _decodeList(Object? data) =>
      List.unmodifiable((data as List).map(InboxNotification.fromJson));
}
