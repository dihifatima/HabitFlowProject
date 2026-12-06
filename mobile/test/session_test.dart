import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/core/network/api_failure.dart';
import 'package:habitflow/features/authentication/application/session_controller.dart';
import 'package:habitflow/features/authentication/data/auth_api.dart';

import 'support/fixtures.dart';

void main() {
  SessionController makeSession(TestAdapter adapter, TestTokenStore store) {
    final client = adapter.createClient();
    final session = SessionController(AuthApi(client), store);
    addTearDown(client.close);
    addTearDown(session.dispose);
    return session;
  }

  test('restores a valid stored session with GET /auth/me', () async {
    final store = TestTokenStore(accessPair);
    final adapter = TestAdapter((_) => jsonBody(profileJson));
    final session = makeSession(adapter, store);
    await session.restore();
    expect(session.phase, SessionPhase.signedIn);
    expect(session.isClient, isTrue);
    expect(adapter.seen.single.uri.path, '/auth/me');
    expect(adapter.seen.single.headers['Authorization'], 'Bearer test-access');
  });

  test(
    'rotates the stored pair when /auth/me rejects the access token',
    () async {
      final store = TestTokenStore(accessPair);
      final adapter = TestAdapter((options) {
        if (options.uri.path == '/auth/refresh') {
          return authResponse(rotatedPair);
        }
        return options.headers['Authorization'] == 'Bearer rotated-access'
            ? jsonBody(profileJson)
            : unauthorized();
      });
      final session = makeSession(adapter, store);
      await session.restore();
      expect(session.phase, SessionPhase.signedIn);
      expect(store.tokens?.refreshToken, rotatedPair.refreshToken);
      expect(adapter.seen.map((r) => r.uri.path), [
        '/auth/me',
        '/auth/refresh',
        '/auth/me',
      ]);
      expect(adapter.seen[1].headers['Authorization'], isNull);
      expect(adapter.seen[1].data, {'refreshToken': accessPair.refreshToken});
    },
  );

  test(
    'concurrent and late 401 responses share a single token rotation',
    () async {
      final adapter = TestAdapter((request) {
        return switch (request.uri.path) {
          '/auth/login' => authResponse(accessPair),
          '/auth/refresh' => authResponse(rotatedPair),
          _ => throw StateError('Unexpected route'),
        };
      });
      final store = TestTokenStore();
      final session = makeSession(adapter, store);
      await session.restore();
      await session.signIn('sara@example.test', 'test-password');
      expect(store.tokens?.accessToken, accessPair.accessToken);
      const expired = ApiFailure('Expired', statusCode: 401);
      final lateResponse = Completer<String>();
      final lateSent = Completer<void>();
      final late = session.withAccessToken((access) async {
        if (access == rotatedPair.accessToken) return access;
        lateSent.complete();
        return lateResponse.future;
      });
      await lateSent.future;

      final firstRequests = Completer<void>();
      var rejected = 0;
      Future<String> check(String access) async {
        if (access == rotatedPair.accessToken) return access;
        if (++rejected == 2) firstRequests.complete();
        await firstRequests.future;
        throw expired;
      }

      expect(
        await Future.wait([
          session.withAccessToken(check),
          session.withAccessToken(check),
        ]),
        [rotatedPair.accessToken, rotatedPair.accessToken],
      );
      lateResponse.completeError(expired);
      expect(await late, rotatedPair.accessToken);
      expect(
        adapter.seen.where((r) => r.uri.path == '/auth/refresh'),
        hasLength(1),
      );
      expect(store.tokens?.refreshToken, rotatedPair.refreshToken);
    },
  );

  for (final (status, businessCode) in [(400, 306), (410, 307), (400, 308)]) {
    test(
      'discard refresh rejected by Spring with code $businessCode',
      () async {
        final store = TestTokenStore(accessPair);
        final adapter = TestAdapter(
          (request) => request.uri.path == '/auth/refresh'
              ? jsonBody({'businessErrorCode': businessCode}, status: status)
              : unauthorized(),
        );
        final session = makeSession(adapter, store);
        await session.restore();
        expect(session.phase, SessionPhase.signedOut);
        expect(store.tokens, isNull);
        expect(session.notice, contains('expiré'));
        expect(
          adapter.seen.where((r) => r.uri.path == '/auth/refresh'),
          hasLength(1),
        );
      },
    );
  }

  test(
    'stops after one replay when the renewed access token is rejected',
    () async {
      final store = TestTokenStore(accessPair);
      final adapter = TestAdapter((request) {
        return switch (request.uri.path) {
          '/auth/refresh' => authResponse(rotatedPair),
          '/auth/logout' => jsonBody({'message': 'signed out'}),
          _ => unauthorized(),
        };
      });
      final session = makeSession(adapter, store);
      await session.restore();
      expect(session.phase, SessionPhase.signedOut);
      expect(store.tokens, isNull);
      expect(adapter.seen.where((r) => r.uri.path == '/auth/me'), hasLength(2));
      expect(
        adapter.seen.where((r) => r.uri.path == '/auth/refresh'),
        hasLength(1),
      );
    },
  );

  test(
    'preserves the session and allows retry after a transient refresh failure',
    () async {
      var available = false;
      final store = TestTokenStore(accessPair);
      final adapter = TestAdapter((request) {
        if (request.uri.path == '/auth/refresh') {
          if (available) return authResponse(rotatedPair);
          return jsonBody({}, status: 503);
        }
        return request.headers['Authorization'] == 'Bearer rotated-access'
            ? jsonBody(profileJson)
            : unauthorized();
      });
      final session = makeSession(adapter, store);
      await session.restore();
      expect(session.phase, SessionPhase.unavailable);
      expect(session.restoreError?.statusCode, 503);
      expect(store.tokens?.refreshToken, accessPair.refreshToken);

      available = true;
      await session.restore();
      expect(session.phase, SessionPhase.signedIn);
      expect(store.tokens?.refreshToken, rotatedPair.refreshToken);
    },
  );

  test(
    'logout during rotation clears local storage and revokes the new refresh token',
    () async {
      final refreshing = Completer<void>();
      final response = Completer<ResponseBody>();
      final store = TestTokenStore(accessPair);
      final adapter = TestAdapter((request) {
        switch (request.uri.path) {
          case '/auth/refresh':
            refreshing.complete();
            return response.future;
          case '/auth/logout':
            return jsonBody({'message': 'signed out'});
          default:
            return jsonBody(profileJson);
        }
      });
      final session = makeSession(adapter, store);
      await session.restore();
      final request = session.withAccessToken<String>(
        (_) async => throw const ApiFailure('expired', statusCode: 401),
      );
      final failure = expectLater(
        request,
        throwsA(same(ApiFailure.sessionExpired)),
      );
      await refreshing.future;
      final logout = session.signOut();
      response.complete(authResponse(rotatedPair));
      await logout;
      await failure;
      expect(session.phase, SessionPhase.signedOut);
      expect(store.tokens, isNull);
      expect(adapter.seen.last.uri.path, '/auth/logout');
      expect(adapter.seen.last.data, {
        'refreshToken': rotatedPair.refreshToken,
      });
    },
  );

  test(
    'local logout still completes when remote revocation is unavailable',
    () async {
      final store = TestTokenStore(accessPair);
      final adapter = TestAdapter((request) {
        if (request.uri.path == '/auth/logout') {
          throw DioException(
            requestOptions: request,
            type: DioExceptionType.connectionError,
          );
        }
        return jsonBody(profileJson);
      });
      final session = makeSession(adapter, store);
      await session.restore();
      await session.signOut();
      expect(store.tokens, isNull);
      expect(session.phase, SessionPhase.signedOut);
      expect(session.notice, contains('serveur'));
    },
  );
}
