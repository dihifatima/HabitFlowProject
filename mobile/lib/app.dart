import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart' show kIsWeb, debugPrint; // CHANGÉ
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:habitflow/features/notifications/presentation/push_service.dart';

import 'core/ui/account_ui.dart';
import 'features/admin/presentation/admin_accounts_page.dart';
import 'features/admin/presentation/admin_categories_page.dart';
import 'features/admin/presentation/admin_profile_page.dart';
import 'features/authentication/application/session_controller.dart';

import 'features/authentication/presentation/auth_pages.dart';
import 'features/categories/presentation/categories_page.dart';
import 'features/habits/presentation/habit_detail_page.dart';
import 'features/habits/presentation/habit_form_page.dart';
import 'features/habits/presentation/habits_page.dart';
import 'features/notifications/presentation/notifications_pages.dart';
import 'features/profile/presentation/profile_pages.dart';
import 'features/reminders/presentation/habit_reminders_page.dart';
import 'features/reminders/presentation/reminder_form_page.dart';
import 'features/reminders/presentation/reminder_habit_picker_page.dart';

final _routerProvider = Provider<GoRouter>((ref) {
  final session = ref.watch(sessionProvider.notifier);
  final router = GoRouter(
    initialLocation: '/profil',
    refreshListenable: session,
    redirect: (context, state) {
      final path = state.uri.path;
      if (session.phase == SessionPhase.checking ||
          session.phase == SessionPhase.unavailable) {
        return path == '/session' ? null : '/session';
      }
      final enteringAccount =
          path == '/connexion' || path.startsWith('/connexion/');
      if (session.phase == SessionPhase.signedOut) {
        return enteringAccount ? null : '/connexion';
      }
      final home = session.isAdmin ? '/admin/comptes' : '/profil';
      if (enteringAccount || path == '/session') return home;
      if (!session.isAdmin && path.startsWith('/admin')) return '/profil';
      if (!session.isClient &&
          (path.startsWith('/notifications') ||
              path == '/rappels' ||
              path == '/habitudes' ||
              path.startsWith('/habitudes/') ||
              path == '/categories' ||
              path == '/profil/photo' ||
              path == '/profil/preferences')) {
        return '/profil';
      }
      return null;
    },
    routes: [
      GoRoute(path: '/session', builder: (_, _) => const SessionPage()),
      GoRoute(
        path: '/connexion',
        builder: (_, _) => const SignInPage(),
        routes: [
          GoRoute(path: 'inscription', builder: (_, _) => const SignUpPage()),
          GoRoute(
            path: 'activation',
            builder: (_, state) =>
                ActivationPage(afterRegistration: state.extra == true),
          ),
          GoRoute(
            path: 'mot-de-passe-oublie',
            builder: (_, _) => const ForgotPasswordPage(),
            routes: [
              GoRoute(
                path: 'reinitialisation',
                builder: (_, state) =>
                    ResetPasswordPage(afterRequest: state.extra == true),
              ),
            ],
          ),
        ],
      ),
      GoRoute(
        path: '/admin/comptes',
        builder: (_, _) => const AdminAccountsPage(),
      ),
      GoRoute(
        path: '/admin/categories',
        builder: (_, _) => const AdminCategoriesPage(),
      ),
      GoRoute(
        path: '/profil',
        builder: (_, _) =>
            session.isAdmin ? const AdminProfilePage() : const ProfilePage(),
        routes: [
          GoRoute(path: 'modifier', builder: (_, _) => const EditProfilePage()),
          GoRoute(path: 'photo', builder: (_, _) => const EditPicturePage()),
          GoRoute(
            path: 'mot-de-passe',
            builder: (_, _) => const ChangePasswordPage(),
          ),
          GoRoute(
            path: 'supprimer',
            builder: (_, _) => const DeleteAccountPage(),
          ),
          GoRoute(
            path: 'preferences',
            builder: (_, _) =>
                const NotificationPreferencesPage(backTo: '/profil'),
          ),
        ],
      ),
      GoRoute(
        path: '/habitudes',
        builder: (_, _) => const HabitsPage(),
        routes: [
          GoRoute(path: 'nouvelle', builder: (_, _) => const HabitFormPage()),
          GoRoute(
            path: ':habitId',
            builder: (_, state) =>
                HabitDetailPage(habitId: state.pathParameters['habitId']!),
            routes: [
              GoRoute(
                path: 'modifier',
                builder: (_, state) =>
                    HabitFormPage(habitId: state.pathParameters['habitId']!),
              ),
              GoRoute(
                path: 'rappels',
                builder: (_, state) => HabitRemindersPage(
                  habitId: state.pathParameters['habitId']!,
                ),
                routes: [
                  GoRoute(
                    path: 'nouveau',
                    builder: (_, state) => ReminderFormPage(
                      habitId: state.pathParameters['habitId']!,
                    ),
                  ),
                  GoRoute(
                    path: ':reminderId/modifier',
                    builder: (_, state) => ReminderFormPage(
                      habitId: state.pathParameters['habitId']!,
                      reminderId: state.pathParameters['reminderId'],
                    ),
                  ),
                ],
              ),
            ],
          ),
        ],
      ),
      GoRoute(
        path: '/rappels',
        builder: (_, _) => const ReminderHabitPickerPage(),
      ),
      GoRoute(path: '/categories', builder: (_, _) => const CategoriesPage()),
      GoRoute(
        path: '/notifications',
        builder: (_, _) => const NotificationsPage(),
        routes: [
          GoRoute(
            path: 'preferences',
            builder: (_, _) =>
                const NotificationPreferencesPage(backTo: '/notifications'),
          ),
        ],
      ),
    ],
    errorBuilder: (context, _) => Scaffold(
      appBar: AppBar(title: const Text('HabitFlow')),
      body: ErrorView(
        const FormatException(),
        onRetry: () => context.go('/profil'),
      ),
    ),
  );

  // CHANGÉ : clic sur une notification -> ouvre les rappels de l'habitude.
  // Non fiable sur web, on ne l'active donc que sur mobile.
  void open(RemoteMessage m) {
    final habitId = m.data['habitId'];
    if (habitId != null) router.go('/habitudes/$habitId/rappels');
  }

  if (!kIsWeb) {
    final openedSub = FirebaseMessaging.onMessageOpenedApp.listen(open);
    ref.onDispose(openedSub.cancel);
    FirebaseMessaging.instance.getInitialMessage().then((m) {
      if (m != null) open(m);
    }).catchError((e) {
      debugPrint('INITIAL MESSAGE ERROR: $e');
    });
  }

  ref.onDispose(router.dispose);
  return router;
});

class HabitFlowApp extends ConsumerWidget {
  const HabitFlowApp({super.key, this.configurationError});

  final String? configurationError;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final theme = _habitFlowTheme();
    final error = configurationError;
    if (error != null) {
      return MaterialApp(
        title: 'HabitFlow',
        theme: theme,
        debugShowCheckedModeBanner: false,
        home: AccountFormPage(
          title: 'Configuration HabitFlow',
          child: FeedbackBanner(error, isError: true),
        ),
      );
    }

    // CHANGÉ : un seul listener (il y en avait deux) + l'erreur est affichée
    ref.listen(clientSessionProvider, (previous, next) {
      if (next != null) {
        final push = ref.read(pushServiceProvider);
        push.listenForeground();
        push.register().catchError((e, st) {
          debugPrint('PUSH REGISTER ERROR: $e\n$st');
        });
      }
    });

    return MaterialApp.router(
      title: 'HabitFlow',
      theme: theme,
      debugShowCheckedModeBanner: false,
      locale: const Locale('fr'),
      supportedLocales: const [Locale('fr')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      routerConfig: ref.watch(_routerProvider),
    );
  }
}

ThemeData _habitFlowTheme() {
  final colors = ColorScheme.fromSeed(
    seedColor: const Color(0xFF254E91),
    primary: const Color(0xFF254E91),
    surface: const Color(0xFFF8FAFC),
    onSurface: const Color(0xFF1E293B),
  );
  final theme = ThemeData(colorScheme: colors, useMaterial3: true);
  final border = OutlineInputBorder(borderRadius: BorderRadius.circular(14));
  return theme.copyWith(
    textTheme: theme.textTheme.copyWith(
      headlineMedium: theme.textTheme.headlineMedium?.copyWith(
        fontWeight: FontWeight.w700,
      ),
      headlineSmall: theme.textTheme.headlineSmall?.copyWith(
        fontWeight: FontWeight.w700,
      ),
      titleLarge: theme.textTheme.titleLarge?.copyWith(
        fontWeight: FontWeight.w600,
      ),
    ),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: Colors.white,
      border: border,
      enabledBorder: border.copyWith(
        borderSide: BorderSide(color: colors.outlineVariant),
      ),
    ),
    cardTheme: CardThemeData(
      color: Colors.white,
      elevation: 0,
      margin: EdgeInsets.zero,
      shape: RoundedRectangleBorder(
        side: BorderSide(color: colors.outlineVariant),
        borderRadius: BorderRadius.circular(18),
      ),
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(minimumSize: const Size(0, 52)),
    ),
    outlinedButtonTheme: OutlinedButtonThemeData(
      style: OutlinedButton.styleFrom(minimumSize: const Size(0, 52)),
    ),
  );
}
