import 'dart:convert';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import 'auth_api.dart';

abstract interface class SessionTokenStore {
  Future<SessionTokens?> read();
  Future<void> write(SessionTokens tokens);
  Future<void> clear();
}

class SecureSessionTokenStore implements SessionTokenStore {
  const SecureSessionTokenStore(this._storage, this._key);

  final FlutterSecureStorage _storage;
  final String _key;

  @override
  Future<SessionTokens?> read() async {
    final value = await _storage.read(key: _key);
    if (value == null) return null;
    try {
      final json = jsonDecode(value);
      if (json is! Map<String, dynamic>) {
        throw const FormatException('Session illisible');
      }
      return SessionTokens.fromJson(json);
    } on FormatException {
      await clear();
      return null;
    }
  }

  @override
  Future<void> write(SessionTokens tokens) =>
      _storage.write(key: _key, value: jsonEncode(tokens.toJson()));

  @override
  Future<void> clear() => _storage.delete(key: _key);
}
