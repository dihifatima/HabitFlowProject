import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../features/authentication/application/session_controller.dart';
import 'api_client.dart';

final authenticatedApiProvider = Provider((ref) {
  return AuthenticatedApi(
    ref.watch(apiClientProvider),
    ref.watch(sessionProvider.notifier),
  );
});

class AuthenticatedApi {
  AuthenticatedApi(this._api, this._session);

  final ApiClient _api;
  final SessionController _session;

  Future<T> request<T>(
    String method,
    String path, {
    required T Function(Object?) decode,
    Map<String, Object?>? body,
    Map<String, Object?>? query,
    bool plainText = false,
  }) => _session.withAccessToken(
    (token) => _api.request(
      method,
      path,
      body: body,
      query: query,
      accessToken: token,
      plainText: plainText,
      decode: decode,
    ),
  );
}
