import 'package:flutter/foundation.dart';

class AppConfig {
  const AppConfig._(this.apiBaseUrl, this.googleServerClientId);

  factory AppConfig.fromEnvironment() {
    return AppConfig.parse(
      const String.fromEnvironment('API_BASE_URL'),
      googleServerClientId: const String.fromEnvironment(
        'GOOGLE_SERVER_CLIENT_ID',
      ),
      allowLocalHttp: kDebugMode,
    );
  }

  factory AppConfig.parse(
    String value, {
    String googleServerClientId = '',
    bool allowLocalHttp = false,
  }) {
    final url = Uri.tryParse(
      value.isEmpty && allowLocalHttp ? 'http://10.0.2.2:8080' : value,
    );
    if (url == null ||
        url.host.isEmpty ||
        url.userInfo.isNotEmpty ||
        url.hasQuery ||
        url.hasFragment ||
        (url.scheme != 'https' &&
            !(allowLocalHttp && url.scheme == 'http' && _isLocal(url.host)))) {
      throw const FormatException(
        'Configurez API_BASE_URL avec une URL HTTPS.',
      );
    }
    return AppConfig._(
      url.path.endsWith('/') ? url : url.replace(path: '${url.path}/'),
      googleServerClientId.trim(),
    );
  }

  final Uri apiBaseUrl;
  final String googleServerClientId;

  static bool _isLocal(String host) {
    if (host == 'localhost' || host == '::1') return true;
    final parts = host.split('.').map(int.tryParse).toList();
    if (parts.length != 4 ||
        parts.any((part) => part == null || part < 0 || part > 255)) {
      return false;
    }
    return parts[0] == 10 ||
        parts[0] == 127 ||
        (parts[0] == 192 && parts[1] == 168) ||
        (parts[0] == 172 && parts[1]! >= 16 && parts[1]! <= 31);
  }
}
