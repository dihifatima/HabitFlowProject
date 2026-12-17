import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../../../core/network/api_client.dart';
import '../../../core/network/api_failure.dart';
import '../data/auth_api.dart';
import '../data/google_identity.dart';
import '../data/session_token_store.dart';

final authApiProvider = Provider(
  (ref) => AuthApi(ref.watch(apiClientProvider)),
);

final sessionTokenStoreProvider = Provider<SessionTokenStore>((ref) {
  final config = ref.watch(appConfigProvider);
  return SecureSessionTokenStore(
    const FlutterSecureStorage(),
    'habitflow.session.${config.apiBaseUrl}',
  );
});

final googleIdentityProvider = Provider<GoogleIdentity?>((ref) {
  final clientId = ref.watch(appConfigProvider).googleServerClientId;
  if (clientId.isEmpty ||
      kIsWeb ||
      defaultTargetPlatform != TargetPlatform.android) {
    return null;
  }
  return GoogleIdentity(clientId);
});

final sessionProvider = ChangeNotifierProvider<SessionController>((ref) {
  final session = SessionController(
    ref.watch(authApiProvider),
    ref.watch(sessionTokenStoreProvider),
    ref.watch(googleIdentityProvider),
  );
  unawaited(Future.microtask(session.restore));
  return session;
});

enum SessionPhase { checking, signedOut, signedIn, unavailable }

final clientSessionProvider = Provider((ref) {
  return ref.watch(
    sessionProvider.select(
      (session) => session.phase == SessionPhase.signedIn && session.isClient
          ? (session, session._generation)
          : null,
    ),
  );
});

class SessionController extends ChangeNotifier {
  SessionController(this._auth, this._store, [this._google]);

  final AuthApi _auth;
  final SessionTokenStore _store;
  final GoogleIdentity? _google;

  SessionPhase phase = SessionPhase.checking;
  ApiFailure? restoreError;
  String? notice;
  List<String> _roles = const [];
  bool get isClient => _roles.contains('CLIENT');
  bool get isAdmin => _roles.contains('ADMIN');

  SessionTokens? _tokens;
  Future<SessionTokens>? _refreshing;
  Future<void> _storageQueue = Future.value();
  int _generation = 0;
  bool _restoring = false;
  bool _authenticating = false;
  bool _clearOnRetry = false;
  bool _disposed = false;

  Future<void> restore() async {
    if (_disposed || _restoring || phase == SessionPhase.signedIn) return;
    _restoring = true;
    final generation = _generation;
    try {
      if (_clearOnRetry) {
        await _clearLocalSession();
        return;
      }
      _setPhase(SessionPhase.checking);
      final tokens = _tokens ?? await _inStorage(_store.read);
      _requireGeneration(generation);
      _tokens = tokens;
      if (tokens == null) {
        _setPhase(SessionPhase.signedOut);
        return;
      }
      final user = await withAccessToken(_auth.me);
      _requireGeneration(generation);
      _roles = user.roles;
      _setPhase(SessionPhase.signedIn);
    } on ApiFailure catch (error) {
      if (generation == _generation) {
        _setPhase(SessionPhase.unavailable, error: error);
      }
    } finally {
      _restoring = false;
    }
  }

  Future<void> signIn(String email, String password) =>
      _signIn(() => _auth.login(email, password));

  Future<void> signInWithGoogle() => _signIn(() async {
    final idToken = await _google?.signIn();
    return idToken == null ? null : _auth.google(idToken);
  });

  Future<void> _signIn(
    Future<AuthenticationResponse?> Function() authenticate,
  ) async {
    if (_disposed || _authenticating || phase != SessionPhase.signedOut) return;
    _authenticating = true;
    final generation = ++_generation;
    notice = null;
    try {
      final response = await authenticate();
      if (response == null) return;
      if (generation != _generation) {
        unawaited(_revoke(response.tokens));
        return;
      }
      try {
        await _inStorage(() => _store.write(response.tokens));
      } on ApiFailure {
        unawaited(_revoke(response.tokens));
        if (generation == _generation) await _clearLocalSession();
        rethrow;
      }
      _requireGeneration(generation);
      _tokens = response.tokens;
      _roles = response.roles;
      _setPhase(SessionPhase.signedIn);
    } finally {
      _authenticating = false;
    }
  }

  Future<T> withAccessToken<T>(Future<T> Function(String) send) async {
    final generation = _generation;
    final snapshot = _tokens;
    if (snapshot == null) throw ApiFailure.sessionExpired;
    final tokens = await (_refreshing ?? Future.value(snapshot));

    Future<T> sendWith(SessionTokens tokens) async {
      _requireGeneration(generation);
      final result = await send(tokens.accessToken);
      _requireGeneration(generation);
      return result;
    }

    try {
      return await sendWith(tokens);
    } on ApiFailure catch (error) {
      _requireGeneration(generation);
      if (!error.requiresAccessRefresh) rethrow;
    }

    final renewed = await _refresh(generation, tokens);
    try {
      return await sendWith(renewed);
    } on ApiFailure catch (error) {
      if (generation == _generation &&
          identical(renewed, _tokens) &&
          error.requiresAccessRefresh) {
        notice = ApiFailure.sessionExpired.message;
        unawaited(_revoke(renewed));
        await _clearLocalSession();
      }
      rethrow;
    }
  }

  Future<SessionTokens> _refresh(int generation, SessionTokens rejected) async {
    _requireGeneration(generation);
    final inProgress = _refreshing;
    if (inProgress != null) return inProgress;

    final current = _tokens!;
    if (!identical(current, rejected)) return current;

    final refresh = _rotate(generation, current);
    _refreshing = refresh;
    try {
      return await refresh;
    } finally {
      if (identical(_refreshing, refresh)) _refreshing = null;
    }
  }

  Future<SessionTokens> _rotate(int generation, SessionTokens current) async {
    final SessionTokens renewed;
    try {
      renewed = (await _auth.refresh(current.refreshToken)).tokens;
    } on ApiFailure catch (error) {
      if (generation == _generation && error.rejectsRefreshToken) {
        notice = ApiFailure.sessionExpired.message;
        await _clearLocalSession();
      }
      rethrow;
    }

    // A concurrent logout can revoke this pair even after it clears local state.
    if (generation != _generation) return renewed;
    try {
      await _inStorage(() => _store.write(renewed));
    } on ApiFailure {
      unawaited(_revoke(renewed));
      if (generation == _generation) await _clearLocalSession();
      rethrow;
    }
    if (generation == _generation) _tokens = renewed;
    return renewed;
  }

  Future<void> signOut({String? confirmation}) async {
    final credentials = _tokens;
    final rotating = _refreshing;
    notice = confirmation;
    final clearing = _clearLocalSession(signOutOfGoogle: true);
    final generation = _generation;
    await clearing;
    if (credentials == null) return;

    var toRevoke = credentials;
    if (rotating != null) {
      try {
        toRevoke = await rotating;
      } on ApiFailure {
        // Try revoking the previous refresh token if rotation did not succeed.
      }
    }
    if (!await _revoke(toRevoke) && generation == _generation) {
      const warning = 'Le serveur n’a pas pu confirmer la déconnexion.';
      notice = confirmation == null ? warning : '$confirmation $warning';
      _notify();
    }
  }

  Future<bool> _revoke(SessionTokens tokens) async {
    try {
      await _auth.logout(tokens.refreshToken);
      return true;
    } on ApiFailure {
      return false;
    }
  }

  Future<void> _clearLocalSession({bool signOutOfGoogle = false}) async {
    final generation = ++_generation;
    _tokens = null;
    _refreshing = null;
    _roles = const [];
    _clearOnRetry = true;
    _setPhase(SessionPhase.checking);
    try {
      await _inStorage(_store.clear);
      if (signOutOfGoogle && _google != null) {
        try {
          await _google.signOut().timeout(const Duration(seconds: 3));
        } on Object {
          // Local and server revocation still apply if Google is unavailable.
        }
      }
      if (generation == _generation) {
        _clearOnRetry = false;
        _setPhase(SessionPhase.signedOut);
      }
    } on ApiFailure catch (error) {
      if (generation == _generation) {
        _setPhase(SessionPhase.unavailable, error: error);
      }
    }
  }

  Future<T> _inStorage<T>(Future<T> Function() operation) {
    final pending = _storageQueue.then((_) async {
      try {
        return await operation();
      } on Object {
        throw ApiFailure.storageUnavailable;
      }
    });
    _storageQueue = pending.then<void>(
      (_) {},
      onError: (Object _, StackTrace _) {},
    );
    return pending;
  }

  void _requireGeneration(int expected) {
    if (expected != _generation || _disposed) throw ApiFailure.sessionExpired;
  }

  void _setPhase(SessionPhase value, {ApiFailure? error}) {
    if (phase == value && restoreError == error) return;
    phase = value;
    restoreError = error;
    _notify();
  }

  void _notify() {
    if (!_disposed) notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    _generation++;
    super.dispose();
  }
}
