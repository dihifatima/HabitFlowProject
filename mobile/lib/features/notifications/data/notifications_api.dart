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
      // AJOUT : titre, contenu et habitude liée (renvoyés par le backend)
      title = json['title'] as String? ?? '',
      body = json['body'] as String? ?? '',
      habitId = json['habitId'] as String?,
      read = json['read'] as bool,
      createdAt = DateTime.tryParse(json['createdAt'] as String? ?? '');

  final int id;
  final String title;
  final String body;
  final String? habitId;
  final bool read;
  final DateTime? createdAt;
}

class NotificationsApi {
  NotificationsApi(this._api);

  final AuthenticatedApi _api;
  static const _path = 'api/notifications';

  Future<List<InboxNotification>> list() =>
      _api.request('GET', _path, decode: _decodeList);

  // MODIFIÉ : utilise le vrai compteur du backend ({ "count": n }) au lieu de
  // télécharger toute la liste des non lues.
  Future<int> unreadCount() => _api.request(
    'GET',
    '$_path/unread/count',
    decode: (data) => (data as Map<String, dynamic>)['count'] as int,
  );

  Future<void> markRead(int id) =>
      _api.request('PATCH', '$_path/$id/read', plainText: true, decode: (_) {});

  // AJOUT : tout marquer comme lu
  Future<void> markAllRead() =>
      _api.request('PATCH', '$_path/read-all', decode: (_) {});

  // AJOUT : suppression d'une notification (204 sans corps)
  Future<void> delete(int id) =>
      _api.request('DELETE', '$_path/$id', decode: (_) {});

  static List<InboxNotification> _decodeList(Object? data) =>
      List.unmodifiable((data as List).map(InboxNotification.fromJson));
}
