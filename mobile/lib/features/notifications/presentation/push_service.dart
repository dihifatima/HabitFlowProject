import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart' show debugPrint, kIsWeb;
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/network/authenticated_api.dart';
import '../data/notifications_api.dart';

final pushServiceProvider = Provider<PushService>((ref) {
  final service = PushService(ref);
  ref.onDispose(service.dispose);
  return service;
});

class PushService {
  PushService(this._ref);

  final Ref _ref;

  static const _vapidKey = String.fromEnvironment('FCM_VAPID_KEY');
  static const _path = 'api/notifications/tokens';

  StreamSubscription<RemoteMessage>? _foreground;
  StreamSubscription<String>? _refresh;
  String? _token;

  /// Notification reçue app ouverte : on rafraîchit le badge et la liste.
  void listenForeground() {
    _foreground ??= FirebaseMessaging.onMessage.listen((message) {
      debugPrint('PUSH foreground: ${message.notification?.title}');
      _ref.invalidate(unreadNotificationsProvider);
      _ref.invalidate(notificationsProvider);
    });
  }

  Future<void> register() async {
    final messaging = FirebaseMessaging.instance;
    final settings = await messaging.requestPermission();
    if (settings.authorizationStatus == AuthorizationStatus.denied) {
      debugPrint('PUSH: permission refusée');
      return;
    }
    final token = await messaging.getToken(
      vapidKey: kIsWeb && _vapidKey.isNotEmpty ? _vapidKey : null,
    );
    if (token == null) return;

    await _send('POST', token);
    _token = token;

    _refresh ??= messaging.onTokenRefresh.listen((fresh) async {
      try {
        await _send('POST', fresh);
        _token = fresh;
      } on Object catch (e) {
        debugPrint('PUSH TOKEN REFRESH ERROR: $e');
      }
    });
  }

  /// À appeler AVANT signOut (l'appel DELETE nécessite encore le JWT).
  Future<void> unregister() async {
    final token = _token;
    _token = null;
    await _foreground?.cancel();
    _foreground = null;
    await _refresh?.cancel();
    _refresh = null;
    if (token != null) {
      try {
        await _send('DELETE', token);
      } on Object catch (e) {
        debugPrint('PUSH UNREGISTER ERROR: $e');
      }
    }
    if (Firebase.apps.isNotEmpty) {
      try {
        await FirebaseMessaging.instance.deleteToken();
      } on Object catch (e) {
        debugPrint('PUSH DELETE TOKEN ERROR: $e');
      }
    }
  }

  void dispose() {
    _foreground?.cancel();
    _refresh?.cancel();
  }

  Future<void> _send(String method, String token) => _ref
      .read(authenticatedApiProvider)
      .request<void>(method, _path, body: {'token': token}, decode: (_) {});
}
