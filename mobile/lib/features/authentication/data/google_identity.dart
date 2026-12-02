import 'package:flutter/services.dart';
import 'package:google_sign_in/google_sign_in.dart';

import '../../../core/network/api_failure.dart';

class GoogleIdentity {
  GoogleIdentity(this._serverClientId);

  final String _serverClientId;
  Future<void>? _initialization;

  Future<String?> signIn() async {
    try {
      await (_initialization ??= GoogleSignIn.instance.initialize(
        serverClientId: _serverClientId,
      ));
      final account = await GoogleSignIn.instance.authenticate();
      final token = account.authentication.idToken;
      if (token == null || token.isEmpty) {
        throw const ApiFailure('Google n’a pas pu confirmer votre identité.');
      }
      return token;
    } on GoogleSignInException catch (error) {
      if (error.code == GoogleSignInExceptionCode.canceled) return null;
      if (error.code == GoogleSignInExceptionCode.clientConfigurationError) {
        throw const ApiFailure(
          'La connexion Google n’est pas configurée pour cette version.',
        );
      }
      throw const ApiFailure('La connexion Google est indisponible.');
    } on PlatformException {
      throw const ApiFailure('La connexion Google est indisponible.');
    }
  }

  Future<void> signOut() async {
    await (_initialization ??= GoogleSignIn.instance.initialize(
      serverClientId: _serverClientId,
    ));
    await GoogleSignIn.instance.signOut();
  }
}
