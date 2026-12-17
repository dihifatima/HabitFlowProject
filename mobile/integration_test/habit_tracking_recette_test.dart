import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/app.dart';
import 'package:habitflow/core/config/app_config.dart';
import 'package:habitflow/core/network/api_client.dart';
import 'package:habitflow/core/network/api_failure.dart';
import 'package:habitflow/core/network/authenticated_api.dart';
import 'package:habitflow/features/authentication/application/session_controller.dart';
import 'package:habitflow/features/authentication/data/auth_api.dart';
import 'package:habitflow/features/authentication/data/session_token_store.dart';
import 'package:habitflow/features/habits/application/habit_tracking_providers.dart';
import 'package:habitflow/features/habits/data/habit.dart';
import 'package:integration_test/integration_test.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();
  const email = String.fromEnvironment('RECETTE_ACCOUNT_A');
  const password = String.fromEnvironment('RECETTE_PASSWORD');
  const baseUrl = String.fromEnvironment('API_BASE_URL');

  testWidgets('Objectifs et réalisations sur Android et PostgreSQL', (
    tester,
  ) async {
    expect(email, isNotEmpty, reason: 'Configurez RECETTE_ACCOUNT_A.');
    expect(password, isNotEmpty, reason: 'Configurez RECETTE_PASSWORD.');

    expect(baseUrl, isNotEmpty, reason: 'Configurez API_BASE_URL.');
    final container = ProviderContainer(
      overrides: [
        appConfigProvider.overrideWithValue(
          AppConfig.parse(baseUrl, allowLocalHttp: true),
        ),
        sessionTokenStoreProvider.overrideWithValue(_RecetteSessionStore()),
      ],
    );
    addTearDown(container.dispose);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: const HabitFlowApp(),
      ),
    );
    await tester.pumpAndSettle();
    final session = container.read(sessionProvider);
    expect(session.phase, SessionPhase.signedOut);
    await session.signIn(email, password);
    final habitsTab = find.widgetWithText(NavigationDestination, 'Habitudes');
    await _waitFor(tester, habitsTab);

    final api = container.read(authenticatedApiProvider);
    final calendar = await container.read(habitCalendarProvider.future);
    final today = calendar.today;
    final tomorrow = DateTime(today.year, today.month, today.day + 1);
    final date = isoHabitDate(today);
    final boundary = isoHabitDate(tomorrow);
    final categories = await api.request(
      'GET',
      '/api/client/categories',
      decode: (value) => value as List,
    );
    final category = categories.cast<Map<String, Object?>>().firstWhere(
      (row) => row['scope'] == 'COMMON' && row['name'] == 'Lecture',
    );
    final title = 'Recette Android ${DateTime.now().millisecondsSinceEpoch}';
    final habit = await api.request(
      'POST',
      '/api/client/habits',
      body: {
        'title': title,
        'categoryId': category['id'],
        'unit': 'L',
        'frequency': 'DAILY',
        'startDate': date,
        'initialTarget': 2,
      },
      decode: Habit.fromJson,
    );
    final goals = '/api/client/habits/${habit.id}/goals';
    final records = '/api/client/habits/${habit.id}/records';
    Future<List<Map<String, Object?>>> goalHistory() => api.request(
      'GET',
      goals,
      decode: (value) => (value as List).cast<Map<String, Object?>>(),
    );
    Future<List<Map<String, Object?>>> recordHistory() => api.request(
      'GET',
      records,
      decode: (value) => ((value as Map<String, Object?>)['items'] as List)
          .cast<Map<String, Object?>>(),
    );

    await _tap(tester, habitsTab);
    await _tap(tester, find.text(title).last);
    await _waitFor(tester, find.text('0 / 2 L'));
    await _tap(tester, find.text('Objectifs'));
    await _tap(tester, find.text('Programmer une cible'));
    await _enter(tester, find.byKey(const Key('tracking-target')), '3,125');
    await _tap(tester, find.text('Enregistrer la cible'));
    await _waitFor(tester, find.text('3,125 L'));
    final programmed = await goalHistory();
    expect(programmed, hasLength(2));
    expect(programmed.first['target'], 2);
    expect(programmed.first['validUntil'], boundary);
    expect(programmed.last['target'], 3.125);
    expect(programmed.last['validFrom'], boundary);
    debugPrint('RECETTE Objectif 3,125 L programmé pour le $boundary.');

    await _tap(tester, find.text('Annuler la programmation'));
    await _tap(
      tester,
      find.widgetWithText(FilledButton, 'Annuler la programmation'),
    );
    await _waitFor(tester, find.text('Programmer une cible'));
    final restored = await goalHistory();
    expect(restored, hasLength(1));
    expect(restored.single['validUntil'], isNull);
    await _tap(tester, find.text('Clôturer la cible'));
    await _tap(tester, find.widgetWithText(FilledButton, 'Clôturer la cible'));
    await _waitFor(tester, find.textContaining('fin le'));
    expect((await goalHistory()).single['validUntil'], boundary);
    await expectLater(
      api.request(
        'GET',
        '$goals/applicable',
        query: {'date': boundary},
        decode: (value) => value,
      ),
      throwsA(
        isA<ApiFailure>().having(
          (error) => error.errorCode,
          'code API',
          'GOAL_NOT_FOUND',
        ),
      ),
    );
    debugPrint(
      'RECETTE Clôture confirmée au $boundary et cible encore valable le $date.',
    );
    await _tap(tester, find.byType(BackButton));
    await _waitFor(tester, find.text('0 / 2 L'));

    await _tap(tester, find.text('Ajouter une réalisation'));
    await _enter(tester, find.byKey(const Key('record-quantity')), '0,5');
    await _tap(tester, find.text('Enregistrer la réalisation'));
    await _waitFor(tester, find.text('0,5 / 2 L'));
    expect(find.text('25 % · Encore 1,5 L'), findsOneWidget);
    final created = (await recordHistory()).single;
    expect(created['quantity'], 0.5);
    expect(created['recordDate'], date);
    expect(created['clientKey'], isNotEmpty);
    debugPrint('RECETTE Ajout 0,5 / 2 L, progression 25 %.');

    await _tap(tester, find.text('Historique des saisies'));
    await _tap(tester, find.byTooltip('Actions pour cette réalisation'));
    await _tap(tester, find.text('Corriger'));
    await _enter(tester, find.byKey(const Key('record-quantity')), '1,5');
    await _tap(tester, find.text('Enregistrer la correction'));
    await _waitFor(tester, find.text('1,5 L'));
    final corrected = (await recordHistory()).single;
    expect(corrected['quantity'], 1.5);
    expect(corrected['id'], created['id']);
    expect(corrected['clientKey'], created['clientKey']);
    await _tap(tester, find.byType(BackButton));
    await _waitFor(tester, find.text('1,5 / 2 L'));
    expect(find.text('75 % · Encore 0,5 L'), findsOneWidget);
    debugPrint(
      'RECETTE Correction 1,5 / 2 L, progression 75 %, identifiant et clientKey conservés.',
    );

    await _tap(tester, find.text('Historique des saisies'));
    await _tap(tester, find.byTooltip('Actions pour cette réalisation'));
    await _tap(tester, find.text('Supprimer'));
    await _tap(tester, find.widgetWithText(FilledButton, 'Supprimer'));
    await _waitFor(tester, find.text('Aucune réalisation.'));
    expect(await recordHistory(), isEmpty);
    await _tap(tester, find.byType(BackButton));
    await _waitFor(tester, find.text('0 / 2 L'));
    expect(find.text('0 % · Encore 2 L'), findsOneWidget);
    debugPrint(
      'RECETTE Suppression confirmée, historique vide et progression 0 %.',
    );
  });
}

Future<void> _waitFor(WidgetTester tester, Finder target) async {
  final limit = DateTime.now().add(const Duration(seconds: 20));
  do {
    await tester.pump(const Duration(milliseconds: 150));
    if (target.evaluate().isNotEmpty) return;
  } while (DateTime.now().isBefore(limit));
  expect(target, findsWidgets);
}

Future<void> _tap(WidgetTester tester, Finder target) async {
  await _waitFor(tester, target);
  await tester.ensureVisible(target);
  await tester.pumpAndSettle();
  await tester.tap(target);
  await tester.pumpAndSettle();
}

Future<void> _enter(WidgetTester tester, Finder target, String text) async {
  await _waitFor(tester, target);
  await tester.ensureVisible(target);
  await tester.enterText(target, text);
  FocusManager.instance.primaryFocus?.unfocus();
  await tester.pumpAndSettle();
}

class _RecetteSessionStore implements SessionTokenStore {
  SessionTokens? _tokens;

  @override
  Future<SessionTokens?> read() async => _tokens;

  @override
  Future<void> write(SessionTokens tokens) async {
    _tokens = tokens;
  }

  @override
  Future<void> clear() async {
    _tokens = null;
  }
}
