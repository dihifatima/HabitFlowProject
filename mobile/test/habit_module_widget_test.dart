import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:habitflow/app.dart';
import 'package:habitflow/core/network/api_client.dart';
import 'package:habitflow/features/authentication/application/session_controller.dart';
import 'package:habitflow/features/authentication/data/auth_api.dart';
import 'package:habitflow/features/categories/presentation/category_icon_picker.dart';
import 'package:habitflow/features/habits/application/habit_tracking_providers.dart';
import 'package:habitflow/features/habits/data/habit.dart';

import 'support/fixtures.dart';
import 'support/habit_fixtures.dart';

void main() {
  testWidgets(
    'filters on the server, ignores delayed searches and deduplicates pages',
    (tester) async {
      final delayed = Completer<ResponseBody>();
      final (_, adapter) = await _mount(tester, (request) {
        if (request.uri.path == '/api/client/categories') {
          return jsonBody([commonCategory, personalCategory]);
        }
        final query = request.queryParameters;
        if (query['q'] == 'ancienne') return delayed.future;
        final page = query['page'] == 1 ? 1 : 0;
        return jsonBody(
          habitPageJson(
            page == 0
                ? [
                    habitJson(
                      title: query['q'] == 'eau' ? 'Eau du matin' : 'Boire',
                    ),
                  ]
                : [
                    habitJson(title: 'Eau du matin'),
                    habitJson(id: otherHabitId, title: 'Eau du soir'),
                  ],
            page: page,
            totalPages: 2,
            totalElements: 2,
          ),
        );
      });
      await _tap(tester, find.text('Habitudes'));
      expect(find.text('Boire'), findsOneWidget);
      expect(find.text('Un verre au lever'), findsOneWidget);

      final search = find.byKey(const Key('habit-search'));
      await tester.enterText(search, 'ancienne');
      await tester.pump(const Duration(milliseconds: 330));
      expect(
        adapter.seen.any(
          (request) => request.queryParameters['q'] == 'ancienne',
        ),
        isTrue,
      );
      await tester.enterText(search, 'eau');
      await tester.pump(const Duration(milliseconds: 330));
      await tester.pumpAndSettle();
      expect(find.text('Eau du matin'), findsOneWidget);

      delayed.complete(
        jsonBody(habitPageJson([habitJson(title: 'Résultat obsolète')])),
      );
      await tester.pumpAndSettle();
      expect(find.text('Résultat obsolète'), findsNothing);
      await _tap(tester, find.byTooltip('Filtrer par état'));
      await _tap(
        tester,
        find.widgetWithText(CheckedPopupMenuItem<String>, 'Active'),
      );
      await _tap(tester, find.byTooltip('Filtrer par catégorie'));
      await _tap(
        tester,
        find.widgetWithText(CheckedPopupMenuItem<int>, 'Lecture · Commune'),
      );
      await _tap(tester, find.byTooltip('Trier les habitudes'));
      await _tap(
        tester,
        find.widgetWithText(
          CheckedPopupMenuItem<HabitSort>,
          'Début le plus récent',
        ),
      );
      final list = adapter.seen.where(
        (r) => r.uri.path == '/api/client/habits',
      );
      expect(list.last.queryParameters, {
        'q': 'eau',
        'categoryId': 2,
        'state': 'ACTIVE',
        'page': 0,
        'size': 20,
        'sort': 'startDate,desc',
      });

      await _tap(tester, find.text('Charger plus'));
      expect(find.text('Eau du matin'), findsOneWidget);
      expect(find.text('Eau du soir'), findsOneWidget);
      expect(list.last.queryParameters['page'], 1);
    },
  );

  testWidgets('shows loading, empty, filtered-empty and retry states', (
    tester,
  ) async {
    final first = Completer<ResponseBody>();
    var requests = 0;
    await _mount(tester, (request) {
      if (request.uri.path == '/api/client/categories') {
        return jsonBody([commonCategory]);
      }
      if (++requests == 1) return first.future;
      return jsonBody(habitPageJson([], totalPages: 0));
    });
    await tester.tap(find.text('Habitudes'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    first.complete(jsonBody({}, status: 503));
    await tester.pumpAndSettle();
    expect(
      find.text('Le serveur n’a pas pu traiter la demande. Réessayez.'),
      findsOneWidget,
    );
    await _tap(tester, find.text('Réessayer'));
    expect(find.text('Vous n’avez pas encore d’habitude.'), findsOneWidget);
    await tester.enterText(find.byKey(const Key('habit-search')), 'thé');
    await tester.pump(const Duration(milliseconds: 350));
    await tester.pumpAndSettle();
    expect(find.text('Aucun résultat.'), findsOneWidget);
    await _tap(tester, find.text('Effacer les filtres'));
    expect(find.text('Vous n’avez pas encore d’habitude.'), findsOneWidget);
  });

  testWidgets(
    'creates a personal category inline, saves and edits a habit, then confirms deletion',
    (tester) async {
      var categories = [commonCategory];
      Map<String, Object?>? saved;
      final (_, adapter) = await _mount(tester, (request) {
        if (request.uri.path == '/api/client/categories') {
          if (request.method == 'POST') {
            categories = [...categories, personalCategory];
            return jsonBody(personalCategory, status: 201);
          }
          return jsonBody(categories);
        }
        if (request.uri.path.endsWith('/goals/applicable')) {
          return jsonBody(saved?['initialGoal']);
        }
        if (request.uri.path.endsWith('/records')) {
          return jsonBody(habitPageJson([]));
        }
        final data = request.data as Map<String, Object?>?;
        if (request.method == 'POST' || request.method == 'PUT') {
          saved = habitJson(
            title: data!['title'] as String,
            description: data['description'] as String?,
            category: personalCategory,
            target: 0.5,
          );
          return jsonBody(saved, status: request.method == 'POST' ? 201 : 200);
        }
        if (request.method == 'DELETE') {
          saved = null;
          return ResponseBody.fromString('', 204);
        }
        final habit = saved;
        return request.uri.path.endsWith('/$habitId')
            ? jsonBody(habit)
            : jsonBody(habitPageJson([?habit]));
      });

      await _tap(tester, find.text('Habitudes'));
      await _tap(tester, find.text('Nouvelle habitude'));
      await _tap(tester, find.text('Créer mon habitude'));
      expect(find.text('Saisissez un titre.'), findsOneWidget);

      await _enter(tester, 'habit-title', 'Boire de l’eau');
      await _enter(tester, 'habit-description', 'Un verre au lever');
      await _tap(tester, find.text('Créer une catégorie personnelle'));
      await _enter(tester, 'category-name', 'Hydratation');
      await _tap(tester, find.text('Créer la catégorie'));
      expect(find.text('Hydratation · Personnelle'), findsOneWidget);

      await _enter(tester, 'habit-target', '0,5');
      await _chooseUnit(tester, 'litres');
      await _tap(tester, find.text('Créer mon habitude'));
      expect(find.text('0 / 0,5 L'), findsOneWidget);
      expect(find.text('Pourcentage'), findsNothing);

      final created = adapter.seen.singleWhere(
        (request) =>
            request.uri.path == '/api/client/habits' &&
            request.method == 'POST',
      );
      expect(created.data['initialTarget'], 0.5);
      expect(created.data['categoryId'], 10);
      expect(created.data['unit'], 'L');

      await _tap(tester, find.text('Modifier l’habitude'));
      expect(find.byKey(const Key('habit-unit')), findsNothing);
      expect(find.text('Unité · L'), findsOneWidget);
      await _enter(tester, 'habit-title', 'Boire tôt');
      await _tap(tester, find.text('Enregistrer les modifications'));
      expect(find.text('Boire tôt'), findsWidgets);
      final update = adapter.seen.singleWhere(
        (request) => request.method == 'PUT',
      );
      expect(update.data, {
        'title': 'Boire tôt',
        'description': 'Un verre au lever',
        'categoryId': 10,
      });

      await _tap(tester, find.text('Supprimer l’habitude'));
      await _tap(tester, find.text('Annuler'));
      expect(
        adapter.seen.where((request) => request.method == 'DELETE'),
        isEmpty,
      );
      await _tap(tester, find.text('Supprimer l’habitude'));
      await _tap(tester, find.text('Supprimer'));
      expect(
        adapter.seen.where((request) => request.method == 'DELETE'),
        hasLength(1),
      );
      expect(find.text('Mes habitudes'), findsOneWidget);
      expect(find.text('Vous n’avez pas encore d’habitude.'), findsOneWidget);
    },
  );

  testWidgets(
    'protects common categories and surfaces conflict before a successful removal',
    (tester) async {
      var personal = personalCategory;
      var inUse = true;
      var deleted = false;
      final (_, adapter) = await _mount(tester, (request) {
        if (!request.uri.path.startsWith('/api/client/categories')) {
          return jsonBody(habitPageJson([]));
        }
        if (request.method == 'POST') {
          return jsonBody({'error': 'CATEGORY_ALREADY_EXISTS'}, status: 409);
        }
        if (request.method == 'PUT') {
          personal = {...personal, ...request.data as Map<String, Object?>};
          return jsonBody(personal);
        }
        if (request.method == 'DELETE') {
          if (inUse) return jsonBody({'error': 'CATEGORY_IN_USE'}, status: 409);
          deleted = true;
          return ResponseBody.fromString('', 204);
        }
        return jsonBody([commonCategory, if (!deleted) personal]);
      });
      await _tap(tester, find.text('Habitudes'));
      await _tap(tester, find.text('Gérer mes catégories'));
      expect(find.text('Catégories communes'), findsOneWidget);
      expect(find.byTooltip('Actions pour Lecture'), findsNothing);
      await _tap(tester, find.text('Ajouter une catégorie'));
      await _enter(tester, 'category-name', 'Hydratation');
      await _tap(tester, find.text('Créer la catégorie'));
      expect(find.text('Une catégorie porte déjà ce nom.'), findsOneWidget);
      await _tap(tester, find.text('Annuler'));

      await _tap(tester, find.byTooltip('Actions pour Hydratation'));
      await _tap(tester, find.text('Modifier'));
      await _enter(tester, 'category-name', 'Eau');
      await _tap(tester, find.byKey(const Key('category-icon')));
      final current = find.byKey(const Key('category-icon-droplet'));
      expect(tester.widget<ChoiceChip>(current).selected, isTrue);
      await _tap(tester, find.byKey(const Key('category-icon-music')));
      await _tap(tester, find.text('Enregistrer la catégorie'));
      expect(find.text('Eau'), findsOneWidget);
      final edited = adapter.seen.singleWhere((r) => r.method == 'PUT');
      expect(edited.data, {'name': 'Eau', 'icon': 'music'});

      await _tap(tester, find.byTooltip('Actions pour Eau'));
      await _tap(tester, find.text('Supprimer'));
      await _tap(tester, find.text('Supprimer'));
      expect(find.textContaining('utilisée par une habitude'), findsOneWidget);
      expect(find.text('Eau'), findsOneWidget);

      inUse = false;
      await _tap(tester, find.byTooltip('Actions pour Eau'));
      await _tap(tester, find.text('Supprimer'));
      await _tap(tester, find.text('Supprimer'));
      expect(find.text('Eau'), findsNothing);
      expect(
        adapter.seen
            .where((request) => request.method == 'DELETE')
            .map((r) => r.uri.path),
        everyElement('/api/client/categories/10'),
      );
    },
  );

  test('preserves the historical category icon lookups', () {
    expect(categoryIcon('droplet'), Icons.water_drop_outlined);
    expect(categoryIcon('book'), Icons.menu_book_outlined);
    expect(categoryIcon('activity'), Icons.directions_walk_outlined);
    expect(categoryIcon('bell'), Icons.notifications_none_rounded);
    expect(categoryIcon('legacy-star'), Icons.category_outlined);
  });

  testWidgets('picks, previews and saves an icon on a small screen', (
    tester,
  ) async {
    Map<String, Object?>? saved;
    final (_, adapter) = await _mount(tester, (request) {
      if (request.uri.path == '/api/client/categories') {
        if (request.method == 'POST') {
          saved = {
            ...personalCategory,
            ...request.data as Map<String, Object?>,
          };
          return jsonBody(saved, status: 201);
        }
        return jsonBody([commonCategory, ?saved]);
      }
      return jsonBody(habitPageJson([]));
    });
    tester.view.physicalSize = const Size(320, 600);
    await tester.pumpAndSettle();
    await _tap(tester, find.text('Habitudes'));
    await _tap(tester, find.text('Gérer mes catégories'));
    await _tap(tester, find.text('Ajouter une catégorie'));
    final name = find.byKey(const Key('category-name'));
    await tester.enterText(name, 'Jardin');
    tester.view.viewInsets = const FakeViewPadding(bottom: 280);
    addTearDown(tester.view.resetViewInsets);
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);

    final picker = find.byKey(const Key('category-icon'));
    await _tap(tester, picker);
    tester.view.resetViewInsets();
    await tester.pumpAndSettle();
    expect(
      find.ancestor(
        of: find.byKey(const Key('category-icon-nature')),
        matching: find.byType(AlertDialog),
      ),
      findsOneWidget,
    );
    await _tap(tester, find.byKey(const Key('category-icon-nature')));
    expect(
      find.descendant(of: picker, matching: find.text('Nature')),
      findsOneWidget,
    );
    expect(
      find.descendant(of: picker, matching: find.byIcon(Icons.eco_outlined)),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);
    await _tap(tester, find.text('Créer la catégorie'));
    expect(adapter.seen.singleWhere((r) => r.method == 'POST').data, {
      'name': 'Jardin',
      'icon': 'nature',
    });
    expect(find.widgetWithText(ListTile, 'Jardin'), findsOneWidget);
    expect(find.byIcon(Icons.eco_outlined), findsOneWidget);
  });

  testWidgets('keeps an unrecognized saved icon until explicitly removed', (
    tester,
  ) async {
    var saved = {...personalCategory, 'icon': 'legacy-star'};
    final (_, adapter) = await _mount(tester, (request) {
      if (request.uri.path.startsWith('/api/client/categories')) {
        if (request.method == 'PUT') {
          saved = {...saved, ...request.data as Map<String, Object?>};
          return jsonBody(saved);
        }
        return jsonBody([saved]);
      }
      return jsonBody(habitPageJson([]));
    });
    await _tap(tester, find.text('Habitudes'));
    await _tap(tester, find.text('Gérer mes catégories'));
    await _tap(tester, find.byTooltip('Actions pour Hydratation'));
    await _tap(tester, find.text('Modifier'));
    final picker = find.byKey(const Key('category-icon'));
    expect(
      find.descendant(of: picker, matching: find.text('Icône existante')),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: picker,
        matching: find.byIcon(Icons.category_outlined),
      ),
      findsOneWidget,
    );
    await _tap(tester, picker);
    await _tap(tester, find.widgetWithText(TextButton, 'Annuler'));
    await _enter(tester, 'category-name', 'Eau');
    await _tap(tester, find.text('Enregistrer la catégorie'));

    await _tap(tester, find.byTooltip('Actions pour Eau'));
    await _tap(tester, find.text('Modifier'));
    await _tap(tester, find.text('Retirer l’icône'));
    expect(
      find.descendant(of: picker, matching: find.text('Choisir une icône')),
      findsOneWidget,
    );
    await _tap(tester, find.text('Enregistrer la catégorie'));
    expect(adapter.seen.where((r) => r.method == 'PUT').map((r) => r.data), [
      {'name': 'Eau', 'icon': 'legacy-star'},
      {'name': 'Eau', 'icon': null},
    ]);
  });

  testWidgets('selects a grouped unit and sends its stored spelling', (
    tester,
  ) async {
    final adapter = await _openNewHabit(tester);
    await _tap(tester, find.text('Créer mon habitude'));
    expect(find.text('Choisissez une unité.'), findsOneWidget);
    await _tap(tester, find.byKey(const Key('habit-unit')));
    for (final family in [
      'Volume',
      'Durée',
      'Distance et déplacement',
      'Quantité',
      'Masse',
    ]) {
      expect(find.text(family), findsOneWidget);
    }
    await _tap(tester, find.byKey(const Key('habit-unit-minutes')));
    expect(find.text('minutes'), findsOneWidget);
    expect(find.byKey(const Key('habit-custom-unit')), findsNothing);
    await _tap(tester, find.byKey(const Key('habit-unit')));
    expect(
      tester
          .widget<ChoiceChip>(find.byKey(const Key('habit-unit-minutes')))
          .selected,
      isTrue,
    );
    await _tap(tester, find.widgetWithText(TextButton, 'Annuler'));
    await _tap(tester, find.text('Créer mon habitude'));
    expect(
      adapter.seen.singleWhere((r) => r.method == 'POST').data['unit'],
      'minutes',
    );
    expect(find.text('0 / 2 minutes'), findsOneWidget);
  });

  testWidgets('validates and sends custom units only when selected', (
    tester,
  ) async {
    final adapter = await _openNewHabit(tester);
    await _chooseUnit(tester, 'custom');
    await _tap(tester, find.text('Créer mon habitude'));
    expect(find.text('Saisissez une unité personnalisée.'), findsOneWidget);
    await _enter(tester, 'habit-custom-unit', '🎧' * 9);
    await _tap(tester, find.text('Créer mon habitude'));
    expect(find.text('Utilisez au plus 16 caractères.'), findsOneWidget);
    expect(adapter.seen.where((r) => r.method == 'POST'), isEmpty);

    const maximum = 'abcdefghijklmnop';
    await _enter(tester, 'habit-custom-unit', '${maximum}q');
    await _chooseUnit(tester, 'steps');
    expect(find.byKey(const Key('habit-custom-unit')), findsNothing);
    await _chooseUnit(tester, 'custom');
    expect(find.text(maximum), findsOneWidget);
    await _tap(tester, find.text('Créer mon habitude'));
    expect(
      adapter.seen.singleWhere((r) => r.method == 'POST').data['unit'],
      maximum,
    );
    expect(find.text('0 / 2 $maximum'), findsOneWidget);
  });

  testWidgets('shows an existing custom unit verbatim and never updates it', (
    tester,
  ) async {
    const unit = 'Tasses d’antan';
    final category = {...commonCategory, 'icon': 'meditation'};
    final (_, adapter) = await _mount(tester, (request) {
      if (request.uri.path == '/api/client/categories') {
        return jsonBody([category]);
      }
      final data = request.data as Map<String, Object?>?;
      final habit = habitJson(
        title: data?['title'] as String? ?? 'Boire',
        unit: unit,
        category: category,
      );
      if (request.uri.path.endsWith('/goals/applicable')) {
        return jsonBody(habit['initialGoal']);
      }
      if (request.uri.path.endsWith('/records')) {
        return jsonBody(habitPageJson([]));
      }
      return request.uri.path.endsWith(habitId)
          ? jsonBody(habit)
          : jsonBody(habitPageJson([habit]));
    });
    await _tap(tester, find.text('Habitudes'));
    expect(find.textContaining('· $unit'), findsOneWidget);
    expect(find.byIcon(Icons.self_improvement_outlined), findsOneWidget);
    await _tap(tester, find.text('Boire'));
    expect(find.text(unit), findsOneWidget);
    expect(find.text('0 / 2 $unit'), findsOneWidget);
    expect(find.byIcon(Icons.self_improvement_outlined), findsOneWidget);
    await _tap(tester, find.text('Modifier l’habitude'));
    expect(find.text('Unité · $unit'), findsOneWidget);
    expect(find.byKey(const Key('habit-unit')), findsNothing);
    expect(find.byKey(const Key('habit-custom-unit')), findsNothing);
    await _enter(tester, 'habit-title', 'Boire tôt');
    await _tap(tester, find.text('Enregistrer les modifications'));
    expect(adapter.seen.singleWhere((r) => r.method == 'PUT').data, {
      'title': 'Boire tôt',
      'description': 'Un verre au lever',
      'categoryId': 2,
    });
  });

  testWidgets(
    'requires a client session and discards delayed private data at account change',
    (tester) async {
      final oldHabits = Completer<ResponseBody>();
      final oldCategories = Completer<ResponseBody>();
      const next = SessionTokens('client-b-access', 'client-b-refresh');
      final (container, _) = await _mount(tester, (request) {
        final isNew =
            request.headers['Authorization'] == 'Bearer ${next.accessToken}';
        if (request.uri.path == '/api/client/categories') {
          return isNew ? jsonBody([commonCategory]) : oldCategories.future;
        }
        return isNew
            ? jsonBody(habitPageJson([habitJson(title: 'Compte suivant')]))
            : oldHabits.future;
      }, login: authResponse(next));
      final session = container.read(sessionProvider);
      await tester.tap(find.text('Habitudes'));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 450));
      final signOut = session.signOut();
      await tester.pumpAndSettle();
      await signOut;
      final router = GoRouter.of(
        tester.element(find.text('Se connecter').last),
      );
      router.go('/categories');
      await tester.pumpAndSettle();
      expect(find.text('Se connecter'), findsWidgets);
      expect(find.text('Mes catégories personnelles'), findsNothing);

      final signIn = session.signIn('b@example.test', 'valeur-de-test');
      await tester.pumpAndSettle();
      await signIn;
      await _tap(tester, find.text('Habitudes'));
      oldHabits.complete(
        jsonBody(habitPageJson([habitJson(title: 'Donnée privée précédente')])),
      );
      oldCategories.complete(jsonBody([personalCategory]));
      await tester.pumpAndSettle();
      expect(find.text('Compte suivant'), findsOneWidget);
      expect(find.text('Donnée privée précédente'), findsNothing);
      await _tap(tester, find.text('Gérer mes catégories'));
      expect(find.text('Lecture'), findsOneWidget);
      expect(find.text('Hydratation'), findsNothing);
    },
  );

  testWidgets(
    'programs, edits, cancels and closes goals via the S2 endpoints',
    (tester) async {
      const futureId = '32387156-ba29-4e07-999b-ca176e4a8c85';
      final current = {
        'id': goalId,
        'target': 2,
        'validFrom': '2026-11-20',
        'validUntil': null,
      };
      Map<String, Object?>? scheduled;
      final (_, adapter) = await _mount(tester, (request) {
        final path = request.uri.path;
        if (path == '/api/client/habits/$habitId') return jsonBody(habitJson());
        if (path.endsWith('/goals/applicable')) return jsonBody(current);
        if (path.endsWith('/records')) return jsonBody(habitPageJson([]));
        if (path.endsWith('/goals')) {
          if (request.method == 'POST') {
            scheduled = {
              'id': futureId,
              'target': request.data['target'],
              'validFrom': '2026-12-18',
              'validUntil': null,
            };
            return jsonBody(scheduled, status: 201);
          }
          return jsonBody([current, ?scheduled]);
        }
        if (path == '/api/client/goals/$futureId') {
          if (request.method == 'PUT') {
            scheduled = {...scheduled!, 'target': request.data['target']};
            return jsonBody(scheduled);
          }
          scheduled = null;
          return emptyBody();
        }
        if (path == '/api/client/goals/$goalId' && request.method == 'DELETE') {
          current['validUntil'] = '2026-12-18';
          return emptyBody();
        }
        throw StateError('${request.method} $path');
      });
      await _openDetail(tester);
      expect(find.text('0 / 2 L'), findsOneWidget);
      await _tap(tester, find.text('Objectifs'));
      await _tap(tester, find.text('Programmer une cible'));
      await _enter(tester, 'tracking-target', '3,125');
      await _tap(tester, find.text('Enregistrer la cible'));
      expect(find.text('Cible programmée'), findsOneWidget);
      expect(find.text('3,125 L'), findsOneWidget);
      await _tap(tester, find.text('Modifier la cible programmée'));
      await _enter(tester, 'tracking-target', '4');
      await _tap(tester, find.text('Enregistrer la cible'));
      expect(find.text('4 L'), findsOneWidget);
      await _tap(tester, find.text('Annuler la programmation'));
      await _tap(
        tester,
        find.widgetWithText(FilledButton, 'Annuler la programmation'),
      );
      expect(find.text('Cible programmée'), findsNothing);
      await _tap(tester, find.text('Clôturer la cible'));
      await _tap(
        tester,
        find.widgetWithText(FilledButton, 'Clôturer la cible'),
      );

      final writes = adapter.seen
          .where((request) => request.method != 'GET')
          .toList();
      expect(writes.map((r) => '${r.method} ${r.uri.path}'), [
        'POST /api/client/habits/$habitId/goals',
        'PUT /api/client/goals/$futureId',
        'DELETE /api/client/goals/$futureId',
        'DELETE /api/client/goals/$goalId',
      ]);
      expect(writes[0].data, {
        'target': 3.125,
        'timeZone': 'Africa/Casablanca',
      });
      expect(writes[1].data, {'target': 4, 'timeZone': 'Africa/Casablanca'});
      expect(writes[2].queryParameters, {'timeZone': 'Africa/Casablanca'});
      expect(writes[3].queryParameters, {'timeZone': 'Africa/Casablanca'});
    },
  );

  testWidgets(
    'retries a realization with the same key, then corrects and removes it',
    (tester) async {
      const recordId = '32387156-ba29-4e07-999b-ca176e4a8c86';
      final creation = <Map<String, Object?>>[];
      Map<String, Object?>? record;
      final (_, adapter) = await _mount(tester, (request) {
        final path = request.uri.path;
        if (path == '/api/client/habits/$habitId') return jsonBody(habitJson());
        if (path.endsWith('/goals/applicable')) {
          return jsonBody(habitJson()['initialGoal']);
        }
        if (path.endsWith('/records')) {
          if (request.method == 'POST') {
            creation.add(
              Map<String, Object?>.of(request.data as Map<String, Object?>),
            );
            record ??= {'id': recordId, 'habitId': habitId, ...creation.last}
              ..remove('timeZone');
            return creation.length == 1
                ? jsonBody({}, status: 503)
                : jsonBody(record);
          }
          final date = record?['recordDate'] as String?;
          final from = request.queryParameters['from'] as String?;
          final to = request.queryParameters['to'] as String?;
          final inRange =
              date != null &&
              (from == null || date.compareTo(from) >= 0) &&
              (to == null || date.compareTo(to) <= 0);
          return jsonBody(habitPageJson([if (inRange) record!]));
        }
        if (path == '/api/client/records/$recordId') {
          if (request.method == 'PUT') {
            record = {
              ...record!,
              'quantity': request.data['quantity'],
              'recordDate': request.data['recordDate'],
            };
            return jsonBody(record);
          }
          record = null;
          return emptyBody();
        }
        throw StateError('${request.method} $path');
      });
      await _openDetail(tester);
      await _tap(tester, find.text('Ajouter une réalisation'));
      await _enter(tester, 'record-quantity', '1,5');
      expect(find.text('Après cette saisie'), findsOneWidget);
      await _tap(tester, find.text('Enregistrer la réalisation'));
      expect(
        find.text('Le serveur n’a pas pu traiter la demande. Réessayez.'),
        findsOneWidget,
      );
      await _tap(tester, find.text('Enregistrer la réalisation'));
      expect(creation, hasLength(2));
      expect(creation.first, creation.last);
      expect(isHabitUuid(creation.first['clientKey']! as String), isTrue);
      expect(creation.first['recordDate'], '2026-12-17');
      expect(creation.first['timeZone'], 'Africa/Casablanca');
      expect(find.text('1,5 / 2 L'), findsOneWidget);

      await _tap(tester, find.text('Historique des saisies'));
      await _tap(tester, find.byTooltip('Actions pour cette réalisation'));
      await _tap(tester, find.text('Corriger'));
      await _enter(tester, 'record-quantity', '2');
      await _tap(
        tester,
        find.descendant(
          of: find.byKey(const Key('record-date')),
          matching: find.byType(OutlinedButton),
        ),
      );
      await _selectDay(tester, 16);
      await _tap(tester, find.text('Enregistrer la correction'));
      final update = adapter.seen.singleWhere(
        (request) => request.method == 'PUT',
      );
      expect(update.uri.path, '/api/client/records/$recordId');
      expect(update.data, {
        'recordDate': '2026-12-16',
        'quantity': 2,
        'timeZone': 'Africa/Casablanca',
      });
      expect(find.text('2 L'), findsOneWidget);
      await _tap(tester, find.text('Filtrer par date'));
      await _selectDay(tester, 16);
      expect(adapter.seen.last.queryParameters, {
        'from': '2026-12-16',
        'to': '2026-12-16',
        'page': 0,
        'size': 20,
      });
      await _tap(tester, find.byTooltip('Actions pour cette réalisation'));
      await _tap(tester, find.text('Supprimer'));
      await _tap(tester, find.widgetWithText(FilledButton, 'Supprimer'));
      expect(find.text('Aucune réalisation.'), findsOneWidget);
      expect(
        adapter.seen.singleWhere((r) => r.method == 'DELETE').uri.path,
        '/api/client/records/$recordId',
      );
      await _tap(tester, find.byType(BackButton));
      expect(find.text('0 / 2 L'), findsOneWidget);
    },
  );

  testWidgets(
    'sums every page of a partial ISO week with the applicable goal',
    (tester) async {
      final goal = {
        'id': goalId,
        'validFrom': '2026-12-16',
        'validUntil': null,
        'target': 3,
      };
      final (_, adapter) = await _mount(tester, (request) {
        final path = request.uri.path;
        if (path == '/api/client/habits/$habitId') {
          return jsonBody({
            ...habitJson(),
            'frequency': 'WEEKLY',
            'startDate': '2026-12-16',
            'initialGoal': goal,
          });
        }
        if (path.endsWith('/goals/applicable')) return jsonBody(goal);
        if (path.endsWith('/records')) {
          final page = request.queryParameters['page'] as int;
          return jsonBody(
            habitPageJson(
              [
                {
                  'id': page == 0 ? habitId : otherHabitId,
                  'recordDate': page == 0 ? '2026-12-17' : '2026-12-16',
                  'quantity': page == 0 ? 1.125 : 1.875,
                },
              ],
              page: page,
              totalPages: 2,
              totalElements: 2,
            ),
          );
        }
        throw StateError('${request.method} $path');
      });
      await _openDetail(tester);
      expect(find.text('Cible cette semaine'), findsOneWidget);
      expect(find.text('3 / 3 L'), findsOneWidget);
      expect(find.text('100 % · Objectif atteint'), findsOneWidget);
      expect(
        adapter.seen
            .where((r) => r.uri.path.endsWith('/records'))
            .map((r) => r.queryParameters),
        [
          {'from': '2026-12-16', 'to': '2026-12-17', 'page': 0, 'size': 100},
          {'from': '2026-12-16', 'to': '2026-12-17', 'page': 1, 'size': 100},
        ],
      );
    },
  );

  testWidgets('redirects an administrator away from private client routes', (
    tester,
  ) async {
    final (_, adapter) = await _mount(
      tester,
      (_) => throw StateError('A private route reached the network'),
      roles: ['ADMIN'],
    );
    final router = GoRouter.of(tester.element(find.byType(Scaffold).first));
    router.go('/habitudes/$habitId/modifier');
    await tester.pumpAndSettle();
    expect(router.routeInformationProvider.value.uri.path, '/profil');
    router.go('/categories');
    await tester.pumpAndSettle();
    expect(router.routeInformationProvider.value.uri.path, '/profil');
    expect(
      adapter.seen.where(
        (request) => request.uri.path.startsWith('/api/client'),
      ),
      isEmpty,
    );
  });
}

Future<(ProviderContainer, TestAdapter)> _mount(
  WidgetTester tester,
  FutureOr<ResponseBody> Function(RequestOptions) reply, {
  ResponseBody? login,
  List<String> roles = const ['CLIENT'],
}) async {
  tester.view.physicalSize = const Size(900, 1000);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  final account = {...profileJson, 'roles': roles};
  final adapter = TestAdapter(
    (request) => switch (request.uri.path) {
      '/auth/me' || '/client/profile' => jsonBody(account),
      '/auth/logout' => emptyBody(),
      '/auth/login' => login ?? authResponse(accessPair),
      '/api/notifications/unread/count' => jsonBody({'count': 0}),
      '/api/notifications' => jsonBody([]),
      _ => reply(request),
    },
  );
  final client = adapter.createClient();
  final container = ProviderContainer(
    overrides: [
      apiClientProvider.overrideWithValue(client),
      habitCalendarProvider.overrideWith(
        (_) => HabitCalendar(
          'Africa/Casablanca',
          () => DateTime(2026, 12, 17, 12),
        ),
      ),
      sessionTokenStoreProvider.overrideWithValue(TestTokenStore(accessPair)),
    ],
  );
  addTearDown(() {
    container.dispose();
    client.close();
  });
  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: const HabitFlowApp(),
    ),
  );
  await tester.pumpAndSettle();
  return (container, adapter);
}

Future<void> _tap(WidgetTester tester, Finder finder) async {
  await tester.ensureVisible(finder);
  await tester.pumpAndSettle();
  await tester.tap(finder);
  await tester.pumpAndSettle();
}

Future<void> _openDetail(WidgetTester tester) async {
  GoRouter.of(
    tester.element(find.byType(Scaffold).first),
  ).go('/habitudes/$habitId');
  await tester.pumpAndSettle();
}

Future<void> _selectDay(WidgetTester tester, int day) async {
  final dialog = find.byType(DatePickerDialog);
  await _tap(tester, find.descendant(of: dialog, matching: find.text('$day')));
  final locale = MaterialLocalizations.of(tester.element(dialog));
  await _tap(tester, find.text(locale.okButtonLabel));
}

Future<void> _chooseUnit(WidgetTester tester, String name) async {
  await _tap(tester, find.byKey(const Key('habit-unit')));
  await _tap(tester, find.byKey(Key('habit-unit-$name')));
}

Future<TestAdapter> _openNewHabit(WidgetTester tester) async {
  Map<String, Object?>? saved;
  final (_, adapter) = await _mount(tester, (request) {
    if (request.uri.path == '/api/client/categories') {
      return jsonBody([commonCategory]);
    }
    if (request.method == 'POST') {
      saved = habitJson(unit: request.data['unit'] as String);
      return jsonBody(saved, status: 201);
    }
    if (request.uri.path.endsWith('/goals/applicable')) {
      return jsonBody(saved?['initialGoal']);
    }
    if (request.uri.path.endsWith('/records')) {
      return jsonBody(habitPageJson([]));
    }
    return request.uri.path.endsWith(habitId)
        ? jsonBody(saved)
        : jsonBody(habitPageJson([?saved]));
  });
  await _tap(tester, find.text('Habitudes'));
  await _tap(tester, find.text('Nouvelle habitude'));
  await _enter(tester, 'habit-title', 'Boire de l’eau');
  await _tap(tester, find.byType(DropdownButtonFormField<int>));
  await _tap(tester, find.text('Lecture · Commune').last);
  await _enter(tester, 'habit-target', '2');
  return adapter;
}

Future<void> _enter(WidgetTester tester, String key, String value) async {
  final field = find.byKey(Key(key));
  await tester.ensureVisible(field);
  await tester.pumpAndSettle();
  await tester.enterText(field, value);
  tester.testTextInput.hide();
  await tester.pumpAndSettle();
}
