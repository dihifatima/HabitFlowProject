import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:habitflow/main.dart' as app;
import 'package:integration_test/integration_test.dart';

void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();
  const capture = bool.fromEnvironment('RECETTE_CAPTURE');
  const accountA = String.fromEnvironment('RECETTE_ACCOUNT_A');
  const accountB = String.fromEnvironment('RECETTE_ACCOUNT_B');
  const password = String.fromEnvironment('RECETTE_PASSWORD');

  testWidgets('Android, PostgreSQL et deux comptes isolés', (tester) async {
    expect(accountA, isNotEmpty, reason: 'Configurez RECETTE_ACCOUNT_A.');
    expect(
      accountB,
      isNot(accountA),
      reason: 'Utilisez deux comptes de recette.',
    );
    expect(password, isNotEmpty, reason: 'Configurez RECETTE_PASSWORD.');

    app.main();
    await tester.pumpAndSettle();
    if (capture) {
      await binding.convertFlutterSurfaceToImage();
      await tester.pumpAndSettle();
    }

    final suffix = DateTime.now().millisecondsSinceEpoch.toString();
    final category = 'Hydratation ${suffix.substring(suffix.length - 6)}';
    const title = 'Boire de l’eau';
    const modified = 'Boire de l’eau le matin';
    final habitsTab = find.widgetWithText(NavigationDestination, 'Habitudes');
    final profileTab = find.widgetWithText(NavigationDestination, 'Profil');
    final notificationsTab = find.widgetWithText(
      NavigationDestination,
      'Notifications',
    );

    Future<void> photo(String name) async {
      if (!capture) return;
      await tester.pumpAndSettle();
      await binding.takeScreenshot(name);
    }

    Future<void> login(String email) async {
      await _enter(
        tester,
        find.widgetWithText(TextFormField, 'Adresse e-mail'),
        email,
      );
      await _enter(
        tester,
        find.widgetWithText(TextFormField, 'Mot de passe'),
        password,
      );
      await _tap(tester, find.text('Se connecter').last);
      expect(
        habitsTab,
        findsOneWidget,
        reason: 'La navigation CLIENT est disponible.',
      );
    }

    Future<void> logout() async {
      await _tap(tester, profileTab);
      await _tap(tester, find.text('Se déconnecter').last);
      expect(find.text('Se connecter'), findsWidgets);
    }

    Future<void> openCategories() async {
      await _tap(tester, find.text('Gérer mes catégories'));
      expect(find.text('Catégories communes'), findsOneWidget);
      expect(find.text('Lecture'), findsOneWidget);
      expect(find.byTooltip('Actions pour Lecture'), findsNothing);
    }

    Future<void> deleteCategory() async {
      await _tap(tester, find.byTooltip('Actions pour $category'));
      await _tap(tester, find.text('Supprimer'));
      await _tap(tester, find.text('Supprimer'));
    }

    await login(accountA);
    await _tap(tester, habitsTab);
    await openCategories();
    await _tap(tester, find.text('Ajouter une catégorie'));
    await _enter(tester, find.byKey(const Key('category-name')), category);
    await _tap(tester, find.byKey(const Key('category-icon')));
    await _tap(tester, find.byKey(const Key('category-icon-droplet')));
    await _tap(tester, find.text('Créer la catégorie'));
    expect(find.text(category), findsOneWidget);
    await photo('04-categories');
    await _tap(tester, habitsTab);
    await _tap(tester, find.text('Nouvelle habitude'));
    await _enter(tester, find.byKey(const Key('habit-title')), title);
    await _enter(
      tester,
      find.byKey(const Key('habit-description')),
      'Un verre au lever',
    );
    await _tap(tester, find.byType(DropdownButtonFormField<int>));
    await _tap(tester, find.text('$category · Personnelle').last);
    await _enter(tester, find.byKey(const Key('habit-target')), '2');
    await _tap(tester, find.byKey(const Key('habit-unit')));
    await _tap(tester, find.byKey(const Key('habit-unit-litres')));
    await _tap(tester, find.byKey(const Key('habit-start-date')));
    await _tap(tester, find.text('OK'));
    final scroll = find.byType(Scrollable).first;
    await tester.scrollUntilVisible(
      find.byKey(const Key('habit-title')),
      -200,
      scrollable: scroll,
    );
    await photo('02-creation');
    await _tap(tester, find.text('Créer mon habitude'));
    expect(find.text('2 L'), findsOneWidget);
    expect(find.textContaining('%'), findsNothing);
    await photo('03-detail');

    await _tap(tester, habitsTab);
    await _enter(tester, find.byKey(const Key('habit-search')), 'boire');
    await tester.pump(const Duration(milliseconds: 350));
    await tester.pumpAndSettle();
    await _tap(tester, find.byTooltip('Filtrer par catégorie'));
    await _tap(tester, find.text('$category · Personnelle').last);
    expect(find.text(title), findsOneWidget);
    await photo('01-mes-habitudes');

    await _tap(tester, find.text(title));
    await _tap(tester, find.text('Modifier l’habitude'));
    await _enter(tester, find.byKey(const Key('habit-title')), modified);
    await _tap(tester, find.text('Enregistrer les modifications'));
    expect(find.text(modified), findsWidgets);

    await _tap(tester, habitsTab);
    await openCategories();
    await deleteCategory();
    expect(find.textContaining('utilisée par une habitude'), findsOneWidget);
    expect(find.text(category), findsOneWidget);
    await logout();

    await login(accountB);
    await _tap(tester, notificationsTab);
    expect(find.text('Notifications'), findsWidgets);
    await _tap(tester, habitsTab);
    expect(find.text(modified), findsNothing);
    await openCategories();
    expect(find.text(category), findsNothing);
    await logout();

    await login(accountA);
    await _tap(tester, habitsTab);
    expect(find.text(modified), findsOneWidget);
    await _tap(tester, find.text(modified));
    await _tap(tester, find.text('Supprimer l’habitude'));
    await _tap(tester, find.text('Supprimer'));
    expect(find.text(modified), findsNothing);
    await openCategories();
    await deleteCategory();
    expect(find.text(category), findsNothing);
    expect(find.text('Lecture'), findsOneWidget);
    await logout();
  });
}

Future<void> _tap(WidgetTester tester, Finder target) async {
  await tester.ensureVisible(target);
  await tester.pumpAndSettle();
  await tester.tap(target);
  await tester.pumpAndSettle();
}

Future<void> _enter(WidgetTester tester, Finder target, String value) async {
  await tester.ensureVisible(target);
  await tester.enterText(target, value);
  FocusManager.instance.primaryFocus?.unfocus();
  await tester.pumpAndSettle();
}
