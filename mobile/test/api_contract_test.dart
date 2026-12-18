import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/core/config/app_config.dart';
import 'package:habitflow/core/network/api_failure.dart';
import 'package:habitflow/core/network/authenticated_api.dart';
import 'package:habitflow/features/authentication/application/session_controller.dart';
import 'package:habitflow/features/authentication/data/auth_api.dart';
import 'package:habitflow/features/notifications/data/notifications_api.dart';
import 'package:habitflow/features/profile/data/profile_api.dart';

import 'support/fixtures.dart';

void main() {
  test('auth API uses the Spring bodies, query and empty response', () async {
    final adapter = TestAdapter((request) {
      return switch (request.uri.path) {
        '/auth/login' || '/auth/google' => authResponse(accessPair),
        '/auth/register' => jsonBody({'message': 'registered'}, status: 202),
        '/auth/activate-account' => emptyBody(),
        '/auth/forgot-password' ||
        '/auth/reset-password' => jsonBody({'message': 'ok'}),
        _ => throw StateError('Unexpected route'),
      };
    });
    final api = adapter.createClient();
    addTearDown(api.close);
    final auth = AuthApi(api);

    await auth.register(
      firstname: 'Sara',
      lastname: 'Exemple',
      email: 'sara@example.test',
      password: 'test-password',
    );
    await auth.activate('002413');
    await auth.forgotPassword('sara@example.test');
    await auth.resetPassword('008123', 'new-test-password');
    expect((await auth.login('sara@example.test', 'test-password')).roles, [
      'CLIENT',
    ]);
    await auth.google('fake-google-id');
    expect(adapter.seen.map((r) => '${r.method} ${r.uri.path}'), [
      'POST /auth/register',
      'GET /auth/activate-account',
      'POST /auth/forgot-password',
      'POST /auth/reset-password',
      'POST /auth/login',
      'POST /auth/google',
    ]);
    expect(adapter.seen[0].data, {
      'firstname': 'Sara',
      'lastname': 'Exemple',
      'email': 'sara@example.test',
      'password': 'test-password',
    });
    expect(adapter.seen[1].uri.queryParameters, {'token': '002413'});
    expect(adapter.seen[2].data, {'email': 'sara@example.test'});
    expect(adapter.seen[3].data, {
      'token': '008123',
      'newPassword': 'new-test-password',
    });
    expect(adapter.seen[5].data, {'idToken': 'fake-google-id'});
    expect(
      adapter.seen.every((r) => r.headers['Authorization'] == null),
      isTrue,
    );
  });

  test(
    'profile and notifications use their own routes and response shapes',
    () async {
      final adapter = TestAdapter((request) {
        return switch ((request.method, request.uri.path)) {
          ('POST', '/auth/login') => authResponse(accessPair),
          ('GET' || 'PUT', '/client/profile') ||
          (
            'PUT',
            '/client/profile/picture' || '/client/profile/notifications',
          ) => jsonBody(profileJson),
          ('PUT', '/client/profile/password') ||
          ('DELETE', '/client/profile') => emptyBody(),
          ('GET', '/api/notifications/unread/count') => jsonBody({'count': 1}),
          ('GET', '/api/notifications') => jsonBody([
            {
              'id': 11,
              'read': false,
              'createdAt': '2026-11-30T11:08:01',
              'client': {'nested': 'ignored'},
            },
          ]),
          ('PATCH', '/api/notifications/11/read') => ResponseBody.fromString(
            'Notification marquée comme lue',
            200,
            headers: {
              Headers.contentTypeHeader: [Headers.jsonContentType],
            },
          ),
          _ => throw StateError('Unexpected route'),
        };
      });
      final client = adapter.createClient();
      final session = SessionController(AuthApi(client), TestTokenStore());
      addTearDown(client.close);
      addTearDown(session.dispose);
      await session.restore();
      await session.signIn('sara@example.test', 'test-password');

      final protectedApi = AuthenticatedApi(client, session);
      final profile = ProfileApi(protectedApi);
      final notifications = NotificationsApi(protectedApi);
      expect(
        (await profile.getProfile()).notificationFrequency,
        NotificationFrequency.realtime,
      );
      await profile.updateProfile('Sara Marie', 'Exemple');
      await profile.updatePicture('https://images.example.test/photo.jpg');
      await profile.updatePassword('test-password', 'new-test-password');
      await profile.updateNotifications(true, NotificationFrequency.weekly);
      await profile.deleteAccount('new-test-password');
      final list = await notifications.list();
      expect(list.single.id, 11);
      expect(list.single.read, isFalse);
      expect(list.single.createdAt, DateTime(2026, 11, 30, 11, 8, 1));
      expect(await notifications.unreadCount(), 1);
      await notifications.markRead(11);
      expect(adapter.seen.last.headers['Accept'], startsWith('text/plain'));
      expect(adapter.seen.last.responseType, ResponseType.plain);

      expect(
        adapter.seen
            .skip(1)
            .every((r) => r.headers['Authorization'] == 'Bearer test-access'),
        isTrue,
      );
      expect(adapter.seen[2].data, {
        'firstname': 'Sara Marie',
        'lastname': 'Exemple',
      });
      expect(adapter.seen[3].data, {
        'profilePicture': 'https://images.example.test/photo.jpg',
      });
      expect(adapter.seen[4].data, {
        'currentPassword': 'test-password',
        'newPassword': 'new-test-password',
      });
      expect(adapter.seen[5].data, {
        'notificationsEnabled': true,
        'notificationFrequency': 'WEEKLY_SUMMARY',
      });
      expect(adapter.seen[6].data, {'password': 'new-test-password'});
    },
  );

  test('validates deployment and local API base URLs', () {
    expect(
      AppConfig.parse('https://habitflow.example/proxy').apiBaseUrl.path,
      '/proxy/',
    );
    expect(
      AppConfig.parse(
        'http://192.168.1.7:8080',
        allowLocalHttp: true,
      ).apiBaseUrl.host,
      '192.168.1.7',
    );
    for (final url in [
      '',
      'http://127.0.0.1:8080',
      'https://user@habitflow.example',
      'https://habitflow.example?unsafe=true',
      'https://habitflow.example#anchor',
    ]) {
      expect(() => AppConfig.parse(url), throwsFormatException);
    }
    expect(
      () => AppConfig.parse('http://habitflow.example', allowLocalHttp: true),
      throwsFormatException,
    );
  });

  test('decodes Spring lock and numeric and HTTP-date Retry-After values', () {
    expect(
      failure(401, {
        'businessErrorCode': 302,
        'lockedUntil': '2026-12-02T16:20:00',
        'retryAfterSeconds': 137,
      }).retryAfter,
      const Duration(seconds: 137),
    );
    expect(
      failure(
        429,
        {},
        headers: {
          'retry-after': ['60'],
        },
      ).retryAfter,
      const Duration(minutes: 1),
    );
    expect(
      failure(
        429,
        {},
        headers: {
          'retry-after': ['Wed, 02 Dec 2026 14:30:18 GMT'],
          'date': ['Wed, 02 Dec 2026 14:30:00 GMT'],
        },
      ).retryAfter,
      const Duration(seconds: 18),
    );
    expect(
      failure(
        429,
        {},
        headers: {
          'retry-after': ['inconnu'],
        },
      ).retryAfter,
      isNull,
    );
    expect(
      failure(401, {'businessErrorCode': 304}).requiresAccessRefresh,
      isFalse,
    );
    expect(failure(401, {}).requiresAccessRefresh, isTrue);
    expect(
      failure(500, {'error': 'Detailed private server response'}).message,
      'Le serveur n’a pas pu traiter la demande. Réessayez.',
    );
  });

  test('surfaces request timeouts and rejects unreadable payloads', () async {
    final adapter = TestAdapter((options) {
      if (options.uri.path == '/auth/register') {
        throw DioException(
          requestOptions: options,
          type: DioExceptionType.receiveTimeout,
        );
      }
      return jsonBody({'wrong': 'shape'});
    });
    final client = adapter.createClient();
    addTearDown(client.close);
    final auth = AuthApi(client);
    await expectLater(
      auth.register(
        firstname: 'Sara',
        lastname: 'Exemple',
        email: 'sara@example.test',
        password: 'test-password',
      ),
      throwsA(
        isA<ApiFailure>().having(
          (failure) => failure.message,
          'message',
          contains('temps'),
        ),
      ),
    );
    await expectLater(
      auth.login('sara@example.test', 'test-password'),
      throwsA(same(ApiFailure.unexpectedResponse)),
    );
  });
}

ApiFailure failure(
  int status,
  Map<String, Object?> body, {
  Map<String, List<String>> headers = const {},
}) {
  final request = RequestOptions(path: '/auth/login');
  return ApiFailure.fromDio(
    DioException.badResponse(
      statusCode: status,
      requestOptions: request,
      response: Response(
        requestOptions: request,
        statusCode: status,
        data: body,
        headers: Headers.fromMap(headers),
      ),
    ),
  );
}
