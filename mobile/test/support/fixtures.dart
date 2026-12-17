import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:habitflow/core/config/app_config.dart';
import 'package:habitflow/core/network/api_client.dart';
import 'package:habitflow/features/authentication/data/auth_api.dart';
import 'package:habitflow/features/authentication/data/session_token_store.dart';

class TestAdapter implements HttpClientAdapter {
  TestAdapter(this.respond);

  final FutureOr<ResponseBody> Function(RequestOptions) respond;
  final seen = <RequestOptions>[];

  ApiClient createClient() =>
      ApiClient(AppConfig.parse('https://habitflow.example'), adapter: this);

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    seen.add(options);
    return respond(options);
  }

  @override
  void close({bool force = false}) {}
}

class TestTokenStore implements SessionTokenStore {
  TestTokenStore([this.tokens]);

  SessionTokens? tokens;

  @override
  Future<void> clear() async => tokens = null;

  @override
  Future<SessionTokens?> read() async => tokens;

  @override
  Future<void> write(SessionTokens tokens) async => this.tokens = tokens;
}

ResponseBody jsonBody(
  Object? data, {
  int status = 200,
  Map<String, List<String>> headers = const {},
}) => ResponseBody.fromString(
  jsonEncode(data),
  status,
  headers: {
    Headers.contentTypeHeader: [Headers.jsonContentType],
    ...headers,
  },
);

ResponseBody emptyBody() => ResponseBody.fromString('', 200);

ResponseBody authResponse(SessionTokens pair) => jsonBody({
  ...pair.toJson(),
  'roles': ['CLIENT'],
  'fullName': 'Sara Exemple',
});

ResponseBody unauthorized() => jsonBody({'error': 'Unauthorized'}, status: 401);

const accessPair = SessionTokens('test-access', 'test-refresh');
const rotatedPair = SessionTokens('rotated-access', 'rotated-refresh');
const profileJson = <String, Object?>{
  'id': 42,
  'email': 'sara@example.test',
  'fullName': 'Sara Exemple',
  'roles': ['CLIENT'],
  'profilePicture': null,
  'notificationEnabled': false,
  'notificationFrequency': 'REALTIME',
  'onboardingCompleted': false,
  'createdAt': '2026-11-30T09:20:15.123456',
};
