# HabitFlow · Remédiation du Quality Gate SonarCloud

## Baseline et livrable

Le travail est local dans `C:\dev\HabitFlowProject`, sur `feature/sara-quality-gate-remediation`, créée depuis `origin/main` au commit `bb518c7`. Après récupération des références distantes, `origin/develop` pointait sur `fdb9a37`. Il est ancêtre de `origin/main`. Les deux arbres étaient identiques et seul le commit de fusion distinguait leur historique.

Les corrections portent sur le backend, son périmètre d’analyse et le job Backend d’Azure. La livraison GHCR/Kubernetes reste désactivée. Les migrations V1 à V6, le frontend, l’infrastructure déclarative, les scripts de smoke test et de rollback restent inchangés. Les essais Docker utilisent le moteur local et des conteneurs de test isolés.

## Avant et après

| Mesure | SonarCloud, export et relevé de `main` | JaCoCo local avant | JaCoCo local après |
| --- | ---: | ---: | ---: |
| Couverture combinée lignes et conditions | 69,15 % | 69,20 % | 81,22 % |
| Couverture des lignes | 91,93 % | 91,93 % | 92,86 % |
| Couverture des branches | Non fournie | 29,52 % | 49,47 % |
| Lignes non couvertes | 123 | 123 / 1 525 | 111 / 1 555 |
| Conditions ou branches non couvertes | 617 | 616 / 874 | 288 / 570 |
| Fiabilité | D · 26 anomalies | Sans objet | Nouvelle analyse Azure requise |
| Sécurité | D · 2 anomalies | Sans objet | Nouvelle analyse Azure requise |
| Maintenabilité | 116 anomalies | Sans objet | Nouvelle analyse Azure requise |
| Duplications | 0 % | Sans objet | Nouvelle analyse Azure requise |

L’estimation locale est `(lignes couvertes + branches couvertes) / (lignes totales + branches totales)` à partir des compteurs XML JaCoCo. Le seuil local de 80 % est dépassé de 1,22 point. La cible indicative de 85 % reste hors de portée de cette mesure. L’écart d’une branche sur la baseline reste inexpliqué en l’absence du journal d’import de `main`.

## Audit de l’analyse CI

- Le POM arme JaCoCo 0.8.12 avant Surefire. Les tests unitaires et les tests PostgreSQL Testcontainers passent par Surefire et alimentent le même fichier d’exécution. La phase `verify` produit `backend/target/site/jacoco/jacoco.xml`. Sonar Maven lit ce chemin explicitement. Le fichier `jacoco.exec` est une entrée pour JaCoCo. La couverture Flutter `mobile/coverage/lcov.info` est publiée par Azure comme artefact distinct et le pipeline ne la transmet pas à cette analyse Maven.
- Le PDF Azure disponible dans les téléchargements concerne la build 18 du 14 décembre sur `feature/sara-habits-categories`. Il confirme l’armement de l’agent JaCoCo et montre un échec de détection Docker par Testcontainers avant le scan. L’import XML pour `bb518c7` reste à vérifier dans le journal de `main`. Le jeton disponible a reçu HTTP 401 en lecture API SonarCloud. Les exports fournis ont permis l’examen du détail des issues de `main`.
- Le checkout Backend utilise `fetchDepth: 0` pour le calcul SCM. Le scanner reçoit le chemin complet des branches normales, y compris leur préfixe `feature/`. Les builds de PR laissent le scanner utiliser le contexte Azure. La règle existante qui attend le Quality Gate sur `main` est conservée.
- Avant le scan, la CI vérifie que l’XML est non vide. Azure peut le publier même si l’analyse Sonar ou l’attente du Gate échoue ensuite. Le périmètre Maven inclut le Java et `src/main/resources/templates` pour indexer les vues Thymeleaf. Les fichiers de configuration locale, secrets et artefacts de compilation sont hors de ce périmètre. Aucune exclusion de couverture ni désactivation de règle n’a été ajoutée.

Références officielles : [import JaCoCo XML](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/test-coverage/java-test-coverage) · [analyse Java et Thymeleaf](https://docs.sonarsource.com/sonarqube-cloud/advanced-setup/languages/java) · [paramètres d’analyse de PR](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/pull-request-analysis/setting-up-the-pull-request-analysis).

## Remédiation des constats ouverts

L’export contient 170 entrées, dont 120 ouvertes et 50 fermées. Les totaux 26 / 2 / 116 sont les impacts fiabilité, sécurité et maintenabilité. Une issue peut contribuer à plusieurs qualités. L’export dédié aux hotspots séparés est vide. Les deux constats de sécurité ci-dessous figurent dans l’export des issues.

| Règle et nombre d’impacts ouverts | Traitement et preuve attendue |
| --- | --- |
| `S2119` · 1 | `EmailService` réutilise un `SecureRandom` pour les codes numériques d’activation et de réinitialisation. Les longueurs et le format existants sont conservés. |
| `S8700` · 1 | Le délai de verrouillage est calculé entre deux `Instant`. Les fractions de seconde positives sont arrondies à la seconde supérieure. Le JSON et le statut HTTP restent compatibles. |
| `S8688` · 21 | Fuseau serveur explicite dans AuthTokenService, AuthenticateService, EmailService, Category, Habit, Notification, GlobalExceptionHandler, BruteForceProtectionService, AdminClientServiceImpl et RefreshToken. Les dates civiles des habitudes gardent leur fuseau IANA fourni par le client. |
| `S8989` · 3 | Inscription, demande de réinitialisation et envoi d’un code d’activation ont un rollback explicite en cas de `MessagingException`. Un renvoi après expiration est conservé lorsque le service renvoie le statut d’expiration. Le test PostgreSQL vérifie aussi qu’une panne SMTP lors d’un renvoi préserve le compte déjà créé. |
| `S5122` · 1 | Une seule configuration CORS. Origines de développement limitées à `localhost` et `127.0.0.1` sur HTTP. Pour un client Flutter Web distant, définir des origines exactes, séparées par des virgules, via `APP_CORS_ALLOWED_ORIGINS`. Les cookies ne sont pas autorisés par CORS. Les en-têtes du JWT, les méthodes utilisées dont PATCH et la lecture de `Retry-After` restent disponibles. |
| `S4502` · 1 | CSRF reste active par défaut. Les exceptions visent les routes reconnues sans authentification automatique par cookie. Les appels utilisent un Bearer explicite, un refresh token dans le JSON ou un code ponctuel. Les tests refusent un JWT placé dans un cookie, un refresh token en Bearer, une origine étrangère et une écriture hors périmètre sans jeton CSRF. |

[Protection CSRF dans Spring Security](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) · [Intégration CORS](https://docs.spring.io/spring-security/reference/servlet/integrations/cors.html)

## Fiabilité et tests complémentaires

- Les classes les plus contributrices au déficit de branches de la baseline sont `User` (108), `Client` (76), `ProfileResponse` (70), `Token` (62), `Role` (40), `NotificationPushToken` (38), `UserResponse` (38) et `Notification` (34). Les branches des DTO de valeur restent comptées. Les entités corrigées comparent leur identité persistée et gardent un hash stable. Cela évite les comparaisons récursives des relations JPA, les changements de hash lors d’une mise à jour et les représentations textuelles générées qui incluaient les champs sensibles. Un test PostgreSQL couvre un proxy et un changement de profil.
- Le vérificateur Google est injecté et réutilisé. Les tests Mockito couvrent la création d’un compte à partir d’une adresse confirmée, le rejet d’une identité invalide, le transport indisponible et les comptes bloqués, archivés, verrouillés ou désactivés. La vérification Google en conditions réelles exige un compte de test et la configuration OAuth de l’environnement de recette.
- MockMvc et PostgreSQL vérifient la chaîne inscription, activation, connexion, rotation, rejet du rejeu et réinitialisation. La révocation de session liée au rejeu est persistée malgré la réponse d’erreur. Un sujet JWT supprimé reste non authentifié. Les anciens profils avec préférence de notification nulle récupèrent la valeur par défaut sans retoucher les données.

## Validations et risques résiduels

- Backend Java 21.0.9 : `clean verify` réussit avec 387 tests passés, dont 53 sur PostgreSQL 15.20 avec Testcontainers, et 3 tests déjà ignorés. La baseline comptait 376 tests passés dont 47 sur PostgreSQL. Les tests Flyway ont confirmé une installation de V1 à V6 et le chemin de mise à niveau avec conservation des données.
- Flutter 3.38.1 : formatage des 51 fichiers Dart versionnés, analyse sans problème, 44 tests réussis avec couverture et APK debug compilé.
- Docker Engine 28.5.1 : image locale `habitflow-backend:quality-gate-local` construite avec le Dockerfile de la CI. Le conteneur démarre sur Temurin Java 21 et renvoie `UP` sur Actuator. Le smoke test a aussi confirmé les six migrations dans PostgreSQL et la présence du contrat OpenAPI des réalisations. Le réseau et les conteneurs de test jetables ont été retirés après l’essai.
- Azure local : YAML lisible et script Bash vérifié avec `bash -n`. Le POM effectif confirme le chemin XML JaCoCo et les sources Java et Thymeleaf.
- Git : `git diff --check` réussi. Le diff ciblé sur Flutter, V1 à V6, Terraform, Kubernetes, le fichier Azure de livraison, le monitoring et les scripts de publication, de smoke test et de rollback est vide.
- Les dates historiques `locked_until` restent stockées sans offset. Il faut conserver un fuseau serveur cohérent entre instances. Un stockage futur en instant permettrait de supprimer l’ambiguïté de la répétition d’une heure locale.
- Les constats historiques de maintenabilité ne sont pas tous corrigés. Les principales branches résiduelles concernent les égalités générées de `ProfileResponse` (70), `UserResponse` (38) et plusieurs DTO de mise à jour. Le statut réel des constats fiabilité et sécurité, du périmètre indexé et du Quality Gate sera fourni par la prochaine analyse Azure réussie. La configuration OAuth, les règles SonarCloud et les accès staging restent inchangés.

## Commandes de livraison après validation de Sara

Depuis le checkout existant :

```powershell
Set-Location 'C:\dev\HabitFlowProject'
git fetch --no-tags origin
git branch --show-current
git status --short --branch
git diff --check
git diff --stat HEAD
git add -- azure-pipelines.yaml backend/pom.xml backend/src/main/java backend/src/test/java docs/HabitFlow_Quality_Gate_Remediation.md
git diff --cached --check
git diff --cached --stat
git commit -m "Corrige le Quality Gate SonarCloud avant le CD"
git push -u origin feature/sara-quality-gate-remediation
```

Ouvrir la [PR de remédiation vers develop](https://github.com/dihifatima/HabitFlowProject/compare/develop...feature/sara-quality-gate-remediation?expand=1). Contrôler les changements de base et la CI Azure. Dans le journal Backend, vérifier la présence du capteur JaCoCo, l’import du bon XML, l’indexation des templates et l’absence de l’avertissement de checkout superficiel. Contrôler le Gate et les taux sur la branche analysée.

Après fusion de cette PR, contrôler les références de promotion.

```powershell
git fetch --no-tags origin
git log --oneline origin/main..origin/develop
git diff --stat origin/main origin/develop
```

Ouvrir la [PR de promotion de develop vers main](https://github.com/dihifatima/HabitFlowProject/compare/main...develop?expand=1). Garder `enableDelivery=false` pendant la vérification sur `main`. Vérifier que l’analyse Azure du commit promu termine avec le Quality Gate vert avant toute décision d’activer la livraison.
