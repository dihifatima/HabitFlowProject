import 'dart:convert';
import 'dart:io';

import 'package:dio/dio.dart';

class ApiFailure implements Exception {
  const ApiFailure(
    this.message, {
    this.statusCode,
    this.businessCode,
    this.errorCode,
    this.retryAfter,
  });

  static const sessionExpired = ApiFailure(
    'Votre session a expiré. Reconnectez-vous.',
  );
  static const storageUnavailable = ApiFailure(
    'Le stockage sécurisé est indisponible. Réessayez.',
  );
  static const unexpectedResponse = ApiFailure(
    'La réponse du serveur est illisible. Réessayez.',
  );

  final String message;
  final int? statusCode;
  final int? businessCode;
  final String? errorCode;
  final Duration? retryAfter;

  @override
  String toString() =>
      statusCode == null ? message : 'HTTP $statusCode · $message';

  bool get requiresAccessRefresh =>
      statusCode == 401 && (businessCode == null || businessCode == 310);

  bool get rejectsRefreshToken =>
      statusCode == 401 ||
      statusCode == 403 ||
      statusCode == 410 ||
      (statusCode == 400 && (businessCode == 306 || businessCode == 308));

  bool get isLoginThrottled => businessCode == 302 || statusCode == 429;

  factory ApiFailure.fromDio(DioException exception, {DateTime? now}) {
    switch (exception.type) {
      case DioExceptionType.connectionTimeout:
      case DioExceptionType.sendTimeout:
      case DioExceptionType.receiveTimeout:
      case DioExceptionType.transformTimeout:
        return const ApiFailure('Le serveur met trop de temps à répondre.');
      case DioExceptionType.connectionError:
        return const ApiFailure('Connexion impossible. Vérifiez votre réseau.');
      case DioExceptionType.badCertificate:
        return const ApiFailure(
          'Le certificat du serveur ne peut pas être vérifié.',
        );
      case DioExceptionType.cancel:
        return const ApiFailure('La requête a été annulée.');
      case DioExceptionType.unknown:
        if (exception.error is SocketException) {
          return const ApiFailure(
            'Connexion impossible. Vérifiez votre réseau.',
          );
        }
        return unexpectedResponse;
      case DioExceptionType.badResponse:
        break;
    }

    final response = exception.response;
    final status = response?.statusCode;
    final body = _errorBody(response?.data);
    final code = body['businessErrorCode'];
    final businessCode = code is int ? code : null;
    final errorCode = body['error'] is String ? body['error'] as String : null;
    final retryAfter = businessCode == 302 || status == 429
        ? _retryDelay(response?.headers, body['retryAfterSeconds'], now)
        : null;

    final message = switch (businessCode) {
      300 => 'Le mot de passe actuel est incorrect.',
      301 => 'Les nouveaux mots de passe doivent correspondre.',
      302 => 'Ce compte est temporairement verrouillé.',
      303 => 'Ce compte est désactivé. Vérifiez si vous devez l’activer.',
      304 => 'Adresse e-mail ou mot de passe incorrect.',
      305 => 'Cette adresse e-mail est déjà utilisée.',
      306 => 'Ce code est invalide.',
      307 => 'Ce code a expiré.',
      308 => 'Ce code a déjà été utilisé.',
      310 => sessionExpired.message,
      311 => 'La connexion Google est momentanément indisponible.',
      _ => switch ((status, errorCode)) {
        (409, 'CATEGORY_ALREADY_EXISTS') => 'Une catégorie porte déjà ce nom.',
        (409, 'CATEGORY_IN_USE') =>
          'Cette catégorie est utilisée par une habitude. Modifiez ou supprimez l’habitude avant de réessayer.',
        (404, 'CATEGORY_NOT_FOUND') => 'Cette catégorie n’est plus disponible.',
        (404, 'HABIT_NOT_FOUND') => 'Cette habitude n’est plus disponible.',
        (404, 'GOAL_NOT_FOUND') => 'Cette cible n’est plus disponible.',
        (404, 'RECORD_NOT_FOUND') => 'Cette réalisation n’est plus disponible.',
        (409, 'GOAL_ALREADY_SCHEDULED') => 'Une cible est déjà programmée.',
        (409, 'GOAL_NOT_FUTURE') =>
          'Seule une cible programmée peut être modifiée.',
        (409, 'GOAL_HISTORICAL') => 'Cette cible est déjà clôturée.',
        (409, 'HABIT_ARCHIVED') => 'Cette habitude est archivée.',
        (409, 'RECORD_REPLAY_CONFLICT') =>
          'Cette saisie a déjà été enregistrée avec d’autres valeurs. Consultez l’historique.',
        (400, _) =>
          _validationMessage(body['validationErrors']) ??
              'Vérifiez les informations saisies puis réessayez.',
        (401, _) => sessionExpired.message,
        (403, _) => 'Vous n’avez pas accès à cette action.',
        (404, _) => 'La ressource demandée est introuvable.',
        (409, _) =>
          'Cette modification est en conflit avec les données du serveur.',
        (429, _) => 'Trop de requêtes. Réessayez dans un moment.',
        (int code, _) when code >= 500 =>
          'Le serveur n’a pas pu traiter la demande. Réessayez.',
        _ => 'La demande n’a pas abouti. Réessayez.',
      },
    };
    return ApiFailure(
      message,
      statusCode: status,
      businessCode: businessCode,
      errorCode: errorCode,
      retryAfter: retryAfter,
    );
  }

  static Map<String, dynamic> _errorBody(Object? data) {
    if (data is Map<String, dynamic>) return data;
    if (data is String && data.trimLeft().startsWith('{')) {
      try {
        final decoded = jsonDecode(data);
        if (decoded is Map<String, dynamic>) return decoded;
      } on FormatException {
        // Keep the HTTP status when the body is plain text.
      }
    }
    return const {};
  }

  static String? _validationMessage(Object? data) {
    if (data is! List) return null;
    final messages = data
        .whereType<String>()
        .map(
          (error) => switch (error) {
            'Email is not well formatted' ||
            'Email is mandatory' => 'Saisissez une adresse e-mail valide.',
            'Firstname is mandatory' => 'Le prénom est obligatoire.',
            'Lastname is mandatory' => 'Le nom est obligatoire.',
            'Password is mandatory' ||
            'Current password is mandatory' ||
            'New password is mandatory' => 'Le mot de passe est obligatoire.',
            'Password should be at least 8 characters long' ||
            'Password should be 8 characters long minimum' =>
              'Utilisez au moins 8 caractères pour le mot de passe.',
            'Token is mandatory' => 'Le code est obligatoire.',
            _ => null,
          },
        )
        .nonNulls
        .toSet();
    return messages.isEmpty ? null : messages.join(' ');
  }

  static Duration? _retryDelay(
    Headers? headers,
    Object? secondsInBody,
    DateTime? now,
  ) {
    if (secondsInBody is int && secondsInBody >= 0) {
      return Duration(seconds: secondsInBody);
    }
    final header = headers?['retry-after']?.firstOrNull?.trim();
    if (header == null) return null;
    final seconds = int.tryParse(header);
    if (seconds != null && seconds >= 0) return Duration(seconds: seconds);
    try {
      final date = headers?['date']?.firstOrNull;
      final reference = date == null
          ? now ?? DateTime.now()
          : HttpDate.parse(date);
      final remaining = HttpDate.parse(header).difference(reference);
      return remaining.isNegative ? Duration.zero : remaining;
    } on FormatException {
      return null;
    } on HttpException {
      return null;
    }
  }
}
