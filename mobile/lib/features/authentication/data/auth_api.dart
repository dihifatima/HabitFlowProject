import '../../../core/network/api_client.dart';

class SessionTokens {
  const SessionTokens(this.accessToken, this.refreshToken);

  factory SessionTokens.fromJson(Map<String, dynamic> json) {
    final access = json['accessToken'];
    final refresh = json['refreshToken'];
    if (access is! String ||
        access.isEmpty ||
        refresh is! String ||
        refresh.isEmpty) {
      throw const FormatException('Jetons de session manquants');
    }
    return SessionTokens(access, refresh);
  }

  final String accessToken;
  final String refreshToken;

  Map<String, String> toJson() => {
    'accessToken': accessToken,
    'refreshToken': refreshToken,
  };
}

class AuthenticationResponse {
  AuthenticationResponse.fromJson(Object? data)
    : this._(data as Map<String, dynamic>);

  AuthenticationResponse._(Map<String, dynamic> json)
    : tokens = SessionTokens.fromJson(json),
      roles = List<String>.unmodifiable(json['roles'] as List),
      fullName = json['fullName'] as String;

  final SessionTokens tokens;
  final List<String> roles;
  final String fullName;
}

class CurrentUser {
  CurrentUser.fromJson(Object? data) : this._(data as Map<String, dynamic>);

  CurrentUser._(Map<String, dynamic> json)
    : id = json['id'] as int,
      email = json['email'] as String,
      fullName = json['fullName'] as String,
      roles = List<String>.unmodifiable(json['roles'] as List);

  final int id;
  final String email;
  final String fullName;
  final List<String> roles;
}

class AuthApi {
  AuthApi(this._api);

  final ApiClient _api;

  Future<AuthenticationResponse> login(String email, String password) =>
      _api.request(
        'POST',
        'auth/login',
        body: {'email': email, 'password': password},
        decode: AuthenticationResponse.fromJson,
      );

  Future<AuthenticationResponse> google(String idToken) => _api.request(
    'POST',
    'auth/google',
    body: {'idToken': idToken},
    decode: AuthenticationResponse.fromJson,
  );

  Future<AuthenticationResponse> refresh(String refreshToken) => _api.request(
    'POST',
    'auth/refresh',
    body: {'refreshToken': refreshToken},
    decode: AuthenticationResponse.fromJson,
  );

  Future<CurrentUser> me(String accessToken) => _api.request(
    'GET',
    'auth/me',
    accessToken: accessToken,
    decode: CurrentUser.fromJson,
  );

  Future<String> register({
    required String firstname,
    required String lastname,
    required String email,
    required String password,
  }) => _message('auth/register', {
    'firstname': firstname,
    'lastname': lastname,
    'email': email,
    'password': password,
  });

  Future<void> activate(String token) => _api.request(
    'GET',
    'auth/activate-account',
    query: {'token': token},
    decode: (_) {},
  );

  Future<String> forgotPassword(String email) =>
      _message('auth/forgot-password', {'email': email});

  Future<String> resetPassword(String token, String newPassword) => _message(
    'auth/reset-password',
    {'token': token, 'newPassword': newPassword},
  );

  Future<String> logout(String refreshToken) =>
      _message('auth/logout', {'refreshToken': refreshToken});

  Future<String> _message(String path, Map<String, Object?> body) =>
      _api.request(
        'POST',
        path,
        body: body,
        decode: (data) => (data as Map<String, dynamic>)['message'] as String,
      );
}
