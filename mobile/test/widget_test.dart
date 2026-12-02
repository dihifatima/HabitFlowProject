import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/app.dart';
import 'package:habitflow/core/network/api_client.dart';
import 'package:habitflow/features/authentication/application/session_controller.dart';

import 'support/fixtures.dart';

void main() {
  Future<void> launch(
    WidgetTester tester,
    TestAdapter adapter, {
    TestTokenStore? store,
  }) async {
    tester.view.physicalSize = const Size(412, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final client = adapter.createClient();
    addTearDown(client.close);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          apiClientProvider.overrideWithValue(client),
          sessionTokenStoreProvider.overrideWithValue(
            store ?? TestTokenStore(),
          ),
        ],
        child: const HabitFlowApp(),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets(
    'validates login, shows network progress and renders the profile',
    (tester) async {
      final login = Completer<ResponseBody>();
      final adapter = TestAdapter(
        (r) => switch (r.uri.path) {
          '/auth/login' => login.future,
          '/client/profile' => jsonBody(profileJson),
          '/api/notifications/unread-count' => jsonBody([]),
          _ => throw StateError('Unexpected route'),
        },
      );
      final store = TestTokenStore();
      await launch(tester, adapter, store: store);
      await tap(tester, 'Se connecter');
      expect(find.text('Saisissez une adresse e-mail valide.'), findsOneWidget);
      expect(find.text('Saisissez le mot de passe.'), findsOneWidget);
      expect(adapter.seen, isEmpty);

      await enter(tester, 'Adresse e-mail', 'sara@example.test');
      await enter(tester, 'Mot de passe', 'test-password');
      await tester.tap(find.widgetWithText(FilledButton, 'Se connecter'));
      await tester.pump();
      expect(find.byType(LinearProgressIndicator), findsOneWidget);
      login.complete(authResponse(accessPair));
      await tester.pumpAndSettle();

      expect(find.text('Sara Exemple'), findsOneWidget);
      expect(find.text('sara@example.test'), findsOneWidget);
      expect(store.tokens?.refreshToken, accessPair.refreshToken);
      expect(adapter.seen.first.data, {
        'email': 'sara@example.test',
        'password': 'test-password',
      });
    },
  );

  testWidgets(
    'registration submits names and opens activation without creating a session',
    (tester) async {
      final adapter = TestAdapter(
        (r) => r.uri.path == '/auth/register'
            ? jsonBody({'message': 'check mail'}, status: 202)
            : emptyBody(),
      );
      final store = TestTokenStore();
      await launch(tester, adapter, store: store);
      await tap(tester, 'Créer un compte');
      await enter(tester, 'Prénom', 'Sara');
      await enter(tester, 'Nom', 'Exemple');
      await enter(tester, 'Adresse e-mail', 'sara@example.test');
      await enter(tester, 'Mot de passe', 'test-password');
      await tap(tester, 'S’inscrire');
      expect(find.text('Activer votre compte'), findsOneWidget);
      expect(
        find.text('Inscription reçue. Consultez votre boîte e-mail.'),
        findsOneWidget,
      );
      expect(store.tokens, isNull);
      expect(adapter.seen.first.data, {
        'firstname': 'Sara',
        'lastname': 'Exemple',
        'email': 'sara@example.test',
        'password': 'test-password',
      });

      await enter(tester, 'Code à six chiffres', '001523');
      await tap(tester, 'Activer le compte');
      expect(adapter.seen.last.uri.queryParameters, {'token': '001523'});
      expect(find.text('Connexion'), findsOneWidget);
    },
  );

  testWidgets(
    'forgot password message is generic and reset validates matching passwords',
    (tester) async {
      final adapter = TestAdapter((_) => jsonBody({'message': 'sent'}));
      await launch(tester, adapter);
      await tap(tester, 'Mot de passe oublié ?');
      await enter(tester, 'Adresse e-mail', 'sara@example.test');
      await tap(tester, 'Demander un code');
      expect(find.textContaining('Si un compte correspond'), findsOneWidget);
      await enter(tester, 'Code à six chiffres', '050123');
      await enter(tester, 'Nouveau mot de passe', 'new-test-password');
      await enter(tester, 'Confirmer le mot de passe', 'not-the-same-password');
      final submit = find.widgetWithText(
        FilledButton,
        'Réinitialiser le mot de passe',
      );
      await tester.ensureVisible(submit);
      await tester.tap(submit);
      await tester.pumpAndSettle();
      expect(
        find.text('Les mots de passe doivent correspondre.'),
        findsOneWidget,
      );
      expect(adapter.seen, hasLength(1));

      await enter(tester, 'Confirmer le mot de passe', 'new-test-password');
      await tester.ensureVisible(submit);
      await tester.tap(submit);
      await tester.pumpAndSettle();
      expect(adapter.seen.last.data, {
        'token': '050123',
        'newPassword': 'new-test-password',
      });
      expect(find.text('Connexion'), findsOneWidget);
    },
  );

  testWidgets(
    'shows invalid credentials and mirrors the backend account lock',
    (tester) async {
      var attempts = 0;
      final adapter = TestAdapter((_) {
        if (++attempts == 1) {
          return jsonBody({'businessErrorCode': 304}, status: 401);
        }
        return jsonBody({
          'businessErrorCode': 302,
          'retryAfterSeconds': 120,
        }, status: 401);
      });
      await launch(tester, adapter);
      await enter(tester, 'Adresse e-mail', 'sara@example.test');
      await enter(tester, 'Mot de passe', 'test-password');
      await tap(tester, 'Se connecter');
      expect(
        find.text('Adresse e-mail ou mot de passe incorrect.'),
        findsOneWidget,
      );
      await tap(tester, 'Se connecter');
      expect(
        find.textContaining('Compte temporairement verrouillé. Réessayez dans'),
        findsOneWidget,
      );

      final login = find.widgetWithText(FilledButton, 'Se connecter');
      expect(tester.widget<FilledButton>(login).onPressed, isNull);
      await enter(tester, 'Adresse e-mail', 'another@example.test');
      expect(tester.widget<FilledButton>(login).onPressed, isNotNull);
      expect(adapter.seen, hasLength(2));
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );

  testWidgets('honours a Retry-After from a login HTTP 429', (tester) async {
    final adapter = TestAdapter(
      (_) => jsonBody(
        {},
        status: 429,
        headers: {
          'retry-after': ['30'],
        },
      ),
    );
    await launch(tester, adapter);
    await enter(tester, 'Adresse e-mail', 'sara@example.test');
    await enter(tester, 'Mot de passe', 'test-password');
    await tap(tester, 'Se connecter');
    expect(
      find.textContaining('Trop de requêtes. Réessayez dans'),
      findsOneWidget,
    );
    final login = find.widgetWithText(FilledButton, 'Se connecter');
    expect(tester.widget<FilledButton>(login).onPressed, isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets(
    'edits the profile, marks notifications read, saves settings and logs out',
    (tester) async {
      var name = 'Sara Exemple';
      var isRead = false;
      var enabled = false;
      final adapter = TestAdapter((r) {
        if (r.method == 'PATCH' && r.uri.path == '/api/notifications/9/read') {
          isRead = true;
          return ResponseBody.fromString('OK', 200);
        }
        return switch ((r.method, r.uri.path)) {
          ('GET', '/auth/me') => jsonBody(profileJson),
          ('GET', '/client/profile') => jsonBody({
            ...profileJson,
            'fullName': name,
            'notificationEnabled': enabled,
          }),
          ('PUT', '/client/profile') => jsonBody({
            ...profileJson,
            'fullName': name = 'Sara Marie Exemple',
          }),
          ('GET', '/api/notifications') => jsonBody([
            {'id': 9, 'read': isRead, 'createdAt': '2026-12-02T14:30:00'},
          ]),
          ('GET', '/api/notifications/unread-count') => jsonBody(
            isRead
                ? []
                : [
                    {
                      'id': 9,
                      'read': false,
                      'createdAt': '2026-12-02T14:30:00',
                    },
                  ],
          ),
          ('PUT', '/client/profile/notifications') => jsonBody({
            ...profileJson,
            'fullName': name,
            'notificationEnabled': enabled = true,
          }),
          ('POST', '/auth/logout') => jsonBody({'message': 'signed out'}),
          _ => throw StateError('Unexpected route'),
        };
      });
      final store = TestTokenStore(accessPair);
      await launch(tester, adapter, store: store);
      await tap(tester, 'Modifier le profil');
      await enter(tester, 'Prénom', 'Sara Marie');
      await enter(tester, 'Nom', 'Exemple');
      await tap(tester, 'Enregistrer');
      expect(find.text('Sara Marie Exemple'), findsOneWidget);

      await tap(tester, 'Notifications');
      expect(find.text('Notification non lue'), findsOneWidget);
      await tester.tap(find.byTooltip('Marquer comme lue'));
      await tester.pumpAndSettle();
      expect(find.text('Notification lue'), findsOneWidget);
      await tester.tap(find.byTooltip('Préférences de notifications'));
      await tester.pumpAndSettle();
      await tester.tap(find.byType(SwitchListTile));
      await tester.pumpAndSettle();
      await tap(tester, 'Enregistrer les préférences');
      final settings = adapter.seen.singleWhere(
        (r) => r.uri.path == '/client/profile/notifications',
      );
      expect(settings.data, {
        'notificationsEnabled': true,
        'notificationFrequency': 'REALTIME',
      });
      await tester.tap(find.byType(BackButton));
      await tester.pumpAndSettle();
      await tap(tester, 'Profil', last: true);
      await tap(tester, 'Se déconnecter');
      expect(find.text('Connexion'), findsOneWidget);
      expect(store.tokens, isNull);
      expect(adapter.seen.last.uri.path, '/auth/logout');
    },
  );
}

Future<void> enter(WidgetTester tester, String label, String value) async {
  final field = find.widgetWithText(TextFormField, label);
  await tester.ensureVisible(field);
  await tester.enterText(field, value);
  await tester.pump();
}

Future<void> tap(WidgetTester tester, String label, {bool last = false}) async {
  final text = last ? find.text(label).last : find.text(label);
  await tester.ensureVisible(text);
  await tester.tap(text);
  await tester.pumpAndSettle();
}
