import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/core/network/api_failure.dart';
import 'package:habitflow/core/network/authenticated_api.dart';
import 'package:habitflow/features/authentication/application/session_controller.dart';
import 'package:habitflow/features/authentication/data/auth_api.dart';
import 'package:habitflow/features/categories/data/categories_api.dart';
import 'package:habitflow/features/categories/data/category.dart';
import 'package:habitflow/features/habits/data/habit.dart';
import 'package:habitflow/features/habits/data/habits_api.dart';

import 'support/fixtures.dart';
import 'support/habit_fixtures.dart';

void main() {
  test(
    'decodes UUID, numeric category, nullable dates, target and pagination',
    () {
      final result = HabitPage.fromJson(
        habitPageJson(
          [habitJson(category: personalCategory, target: 0.5)],
          page: 1,
          totalPages: 3,
          totalElements: 44,
        ),
      );
      final item = result.items.single;
      expect(
        (result.page, result.size, result.totalPages, result.totalElements),
        (1, 20, 3, 44),
      );
      expect(item.id, habitId);
      expect(item.description, 'Un verre au lever');
      expect(item.category.id, 10);
      expect(item.category.scope, CategoryScope.personal);
      expect(item.category.icon, 'droplet');
      expect(item.initialGoal?.id, goalId);
      expect(item.initialGoal?.target, 0.5);
      expect(item.initialGoal?.validUntil, isNull);
      expect(item.state, HabitState.active);
      expect(isoHabitDate(item.startDate), '2026-11-20');
      expect(item.startDate.isUtc, isFalse);
      expect(() => Habit.fromJson(habitJson(id: '10')), throwsFormatException);
      expect(
        () => Habit.fromJson(habitJson()..['startDate'] = '2026-02-30'),
        throwsFormatException,
      );
    },
  );

  test('supports French decimals without exceeding numeric(12,3)', () {
    expect(parseInitialTarget(' 0,5 '), 0.5);
    expect(parseInitialTarget('0,001'), 0.001);
    expect(parseInitialTarget('999999999,999'), 999999999.999);
    expect(parseInitialTarget('000000010'), 10);
    for (final invalid in [
      '',
      '0',
      '0,000',
      '-1',
      '1,0000',
      '1000000000',
      '1e1',
      'NaN',
    ]) {
      expect(parseInitialTarget(invalid), isNull, reason: invalid);
    }
    expect(isoHabitDate(DateTime(2032, 1, 5, 23)), '2032-01-05');
  });

  test(
    'sends cumulative filter, sort and pagination through AuthenticatedApi',
    () async {
      final (api, adapter) = await _authenticated(
        (request) =>
            jsonBody(habitPageJson([habitJson()], page: 1, totalPages: 3)),
      );
      final page = await HabitsApi(api).list(
        filters: (
          search: '  eau ',
          categoryId: 2,
          state: HabitState.archived,
          sort: HabitSort.recent,
        ),
        page: 1,
        size: 8,
      );

      final request = adapter.seen.last;
      expect(request.uri.path, '/api/client/habits');
      expect(
        request.headers['Authorization'],
        'Bearer ${accessPair.accessToken}',
      );
      expect(request.queryParameters, {
        'q': 'eau',
        'categoryId': 2,
        'state': 'ARCHIVED',
        'page': 1,
        'size': 8,
        'sort': 'startDate,desc',
      });
      expect(page.items.single.title, 'Boire de l’eau');
    },
  );

  test(
    'creates, reads, updates only allowed fields and handles a bodyless DELETE',
    () async {
      final (protected, adapter) = await _authenticated(
        (request) => request.method == 'DELETE'
            ? ResponseBody.fromString('', 204)
            : jsonBody(
                habitJson(),
                status: request.method == 'POST' ? 201 : 200,
              ),
      );
      final api = HabitsApi(protected);
      const details = HabitDetails(
        title: ' Boire ',
        description: ' ',
        categoryId: 2,
      );
      await api.create(
        NewHabit(
          details: details,
          unit: ' L ',
          frequency: HabitFrequency.weekly,
          startDate: DateTime(2028, 2, 29),
          initialTarget: parseInitialTarget('0,125')!,
        ),
      );
      await api.detail(habitId);
      await api.update(habitId, details);
      await api.delete(habitId);
      final entries = adapter.seen.skip(1).toList();

      expect(entries.map((item) => item.method), [
        'POST',
        'GET',
        'PUT',
        'DELETE',
      ]);
      expect(entries.first.data, {
        'title': 'Boire',
        'description': null,
        'categoryId': 2,
        'unit': 'L',
        'frequency': 'WEEKLY',
        'startDate': '2028-02-29',
        'initialTarget': 0.125,
      });
      expect(entries[2].data, {
        'title': 'Boire',
        'description': null,
        'categoryId': 2,
      });
      expect(
        entries.skip(1).map((item) => item.uri.path),
        everyElement('/api/client/habits/$habitId'),
      );
    },
  );

  test('uses personal category payloads and both category scopes', () async {
    final (protected, adapter) = await _authenticated(
      (request) => switch (request.method) {
        'GET' => jsonBody([commonCategory, personalCategory]),
        'DELETE' => ResponseBody.fromString('', 204),
        _ => jsonBody(
          personalCategory,
          status: request.method == 'POST' ? 201 : 200,
        ),
      },
    );
    final api = CategoriesApi(protected);
    final items = await api.list();
    expect(items.map((item) => item.scope), [
      CategoryScope.common,
      CategoryScope.personal,
    ]);
    await api.create(
      const CategoryDraft(name: '  Hydratation ', icon: ' droplet '),
    );
    await api.update(10, const CategoryDraft(name: 'Eau', icon: ' '));
    await api.delete(10);
    final calls = adapter.seen.skip(1).toList();
    expect(calls[1].data, {'name': 'Hydratation', 'icon': 'droplet'});
    expect(calls[2].data, {'name': 'Eau', 'icon': null});
    expect(calls[3].path, '/api/client/categories/10');
  });

  for (final (status, code, message) in [
    (409, 'CATEGORY_ALREADY_EXISTS', 'déjà ce nom'),
    (409, 'CATEGORY_IN_USE', 'utilisée par une habitude'),
    (404, 'CATEGORY_NOT_FOUND', 'plus disponible'),
  ]) {
    test(
      'translates $code without losing the HTTP status or textual code',
      () async {
        final (api, _) = await _authenticated(
          (_) => jsonBody({
            'error': code,
            'message': 'Message du serveur',
          }, status: status),
        );
        await expectLater(
          CategoriesApi(api).delete(10),
          throwsA(
            isA<ApiFailure>()
                .having((error) => error.statusCode, 'status', status)
                .having((error) => error.errorCode, 'code', code)
                .having((error) => error.message, 'message', contains(message)),
          ),
        );
      },
    );
  }
}

Future<(AuthenticatedApi, TestAdapter)> _authenticated(
  ResponseBody Function(RequestOptions) respond,
) async {
  final adapter = TestAdapter(
    (request) => request.uri.path == '/auth/me'
        ? jsonBody(profileJson)
        : respond(request),
  );
  final client = adapter.createClient();
  final controller = SessionController(
    AuthApi(client),
    TestTokenStore(accessPair),
  );
  addTearDown(() {
    controller.dispose();
    client.close();
  });
  await controller.restore();
  expect(controller.phase, SessionPhase.signedIn);
  return (AuthenticatedApi(client, controller), adapter);
}
