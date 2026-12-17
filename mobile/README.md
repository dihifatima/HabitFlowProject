# HabitFlow pour Android

Application Flutter pour l’inscription, la connexion, le profil et les notifications HabitFlow. Elle utilise Riverpod, GoRouter, Dio et le stockage sécurisé Android. Les écrans reprennent les couleurs des e-mails HabitFlow en attendant les maquettes validées.

## Démarrer

Utiliser Flutter 3.38.1 et Dart 3.10.0. Exécuter les commandes depuis le dossier `mobile` avec un backend Spring Boot accessible.

| Environnement | Commande |
| --- | --- |
| Émulateur Android, Spring Boot sur le port 8080 de l’ordinateur | `flutter run` |
| Téléphone Android sur le même réseau que le serveur | `flutter run --dart-define=API_BASE_URL=http://192.168.1.20:8080` |
| API déployée | `flutter run --dart-define=API_BASE_URL=https://api.habitflow.example` |

Adapter l’adresse et le port au serveur utilisé. HTTP est réservé aux adresses locales en mode debug. Les builds profile et release exigent une URL HTTPS explicite. `API_BASE_URL` peut inclure le chemin de montage du reverse proxy, par exemple `https://api.habitflow.example/habitflow`.

Configurer PostgreSQL, l’envoi d’e-mails et la signature JWT côté Spring Boot. Les paramètres tels que `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET_KEY`, `APP_ENCRYPTION_SECRET_KEY` et `MAIL_*` restent sur le serveur. Les seules variables de compilation Flutter sont `API_BASE_URL` et `GOOGLE_SERVER_CLIENT_ID`, qui sont publiques.

### Connexion Google

Enregistrer l’application Android `com.habitflow.habitflow` et les empreintes SHA des configurations de signature utilisées dans Google Cloud. Passer l’identifiant public du client OAuth Web à Flutter avec `--dart-define=GOOGLE_SERVER_CLIENT_ID=…`. Utiliser le même identifiant pour `GOOGLE_CLIENT_ID` dans Spring Boot. Le bouton s’affiche quand le client Flutter est configuré. [Configuration officielle du plugin Android](https://pub.dev/packages/google_sign_in_android#integration)

## Contrats HTTP

Swagger est servi sur `/swagger-ui.html` et sa spécification OpenAPI sur `/api-docs` dans le profil Spring local.

| Méthode et chemin | Entrée | Réponse |
| --- | --- | --- |
| `POST /auth/register` | `firstname`, `lastname`, `email`, `password` | HTTP 202 et `message` |
| `POST /auth/login` | `email`, `password` | `accessToken`, `refreshToken`, `roles`, `fullName` |
| `POST /auth/google` | `idToken` Google | Même réponse que la connexion locale |
| `GET /auth/activate-account` | Paramètre de requête `token` | HTTP 200 sans corps |
| `POST /auth/forgot-password` | `email` | `message` générique |
| `POST /auth/reset-password` | `token`, `newPassword` | `message` |
| `GET /auth/me` | Bearer | `id`, `email`, `fullName`, `roles` |
| `POST /auth/refresh` | `refreshToken` | Nouvelle paire de jetons et données utilisateur |
| `POST /auth/logout` | `refreshToken` | `message` |
| `GET /client/profile` | Bearer | `ProfileResponse` |
| `PUT /client/profile` | Bearer, `firstname`, `lastname` | `ProfileResponse` |
| `PUT /client/profile/picture` | Bearer, `profilePicture` | `ProfileResponse` |
| `PUT /client/profile/password` | Bearer, `currentPassword`, `newPassword` | HTTP 200 sans corps |
| `PUT /client/profile/notifications` | Bearer, `notificationsEnabled`, `notificationFrequency` | `ProfileResponse` avec `notificationEnabled` au singulier |
| `DELETE /client/profile` | Bearer, `password` | HTTP 200 sans corps, compte désactivé côté serveur |
| `GET /api/notifications` | Bearer | Tableau de notifications |
| `GET /api/notifications/unread-count` | Bearer | Tableau des notifications non lues, comptées par Flutter |
| `PATCH /api/notifications/{id}/read` | Bearer | Confirmation en texte brut |

Les codes d’activation et de réinitialisation à six chiffres se saisissent depuis les e-mails. Le profil renvoie un seul champ `fullName`, donc la modification demande de resaisir le prénom et le nom. L’action photo accepte l’URL HTTPS d’une image déjà hébergée.

## Sessions et verrouillage

- Une entrée de stockage sécurisé par URL d’API contient la paire de jetons. Au démarrage, `GET /auth/me` valide la session. Le stockage est conservé lors d’une panne passagère pour permettre une nouvelle tentative.
- Un HTTP 401 lié à l’authentification déclenche une seule rotation partagée entre les appels concurrents. Chaque appel concerné est rejoué au maximum une fois. Les appels publics de connexion, de renouvellement et de déconnexion utilisent leurs propres contrats.
- Une paire rejetée de façon définitive est effacée. La déconnexion efface la paire locale et demande la révocation du refresh token au serveur. Si un renouvellement est déjà en cours, la demande de révocation utilise la paire la plus récente.
- Pour la connexion locale, Spring répond HTTP 401 avec le code métier 302 et `retryAfterSeconds` lorsqu’un compte est verrouillé. Flutter affiche le décompte transmis par le serveur. Un HTTP 429 éventuel est aussi pris en charge avec `Retry-After`, en secondes ou en date HTTP.

## Limites actuelles des contrats

- Le verrouillage Spring est disponible. Le HTTP 429 du dépôt vise les webhooks GitHub. Un quota HTTP pour la connexion demanderait une règle serveur sur `/auth/login` et une réponse 429 avec `Retry-After`. Un décompte avant verrouillage demanderait également un champ serveur pour les tentatives restantes, avec un comportement cohérent pour les adresses inconnues.
- Les routes actuelles permettent de lire et marquer les notifications et d’enregistrer les préférences. Pour afficher leurs titres et messages, Spring doit fournir un DTO de notification avec ces champs. Ce DTO devrait également éviter de sérialiser l’entité `client` et ses données d’authentification. La livraison push sur Android demanderait un contrat d’inscription des appareils et la configuration d’un fournisseur compatible Flutter.
- Les routes e-mail actuelles permettent d’entrer les codes reçus. L’ouverture directe des écrans depuis les e-mails demande des liens Android associés à un domaine et des liens adaptés dans les modèles d’e-mail.
- La modification du mot de passe et la suppression exigent le mot de passe local. Un compte créé via Google peut utiliser la réinitialisation par e-mail pour en définir un. Le backend renvoie actuellement HTTP 500 si le mot de passe fourni à ces routes est incorrect. Un code métier distinct permettrait d’indiquer quel champ corriger.
- Pour invalider toutes les sessions après une modification du mot de passe ou une désactivation, Spring doit révoquer aussi les entrées de `refresh_token`. Le filtre JWT, le renouvellement et la connexion Google doivent vérifier que le compte est actif. Flutter demande la révocation de la session courante après ces deux actions.

## Vérifications

```powershell
flutter pub get
dart format .
flutter analyze
flutter test
```

Les tests vérifient les corps des requêtes, la validation et la navigation des formulaires, le verrouillage, la rotation concurrente, la restauration de session, la déconnexion, le profil et les notifications. Les réponses de test sont injectées via l’adaptateur Dio. L’application utilise les réponses du backend configuré.
