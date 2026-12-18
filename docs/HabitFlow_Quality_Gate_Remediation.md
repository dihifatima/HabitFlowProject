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
- Le checkout Backend utilise `fetchDepth: 0` pour le calcul SCM. La phase 5.3.1 ci-dessous remplace la sélection historique du contexte Sonar.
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

## Phase 5.3.1 · Contexte d’analyse SonarCloud Free

La vérification distante en lecture seule donne `main=bb518c7`, `develop=fdb9a37` et `feature/sara-quality-gate-remediation=31bfbd0`, également en tête de la PR #9. Le dernier relevé SonarCloud attribue `31bfbd0` à `main`. L’ancien YAML appelait le scanner dans tous les cas, transmettait un nom de branche pour les pushes hors `main` et laissait l’autodétection fournir le contexte pour les PR. Le journal Azure de cette analyse est nécessaire pour retracer l’attribution exacte.

| Contexte Azure | Backend, Mobile et DockerBuild | Analyse SonarCloud |
| --- | --- | --- |
| Build de `refs/heads/main` hors PR | CI habituelle | Branche principale, Gate bloquant |
| PR vers `main` | CI habituelle | Analyse de PR avec numéro GitHub, branche source et base `main`, Gate bloquant |
| Build de `develop` ou `feature/*` | CI habituelle | Étape ignorée avec message explicite |
| PR vers `develop`, dont la PR #9 | CI habituelle | Étape ignorée avec message explicite |

Le pipeline vérifie le XML JaCoCo et le publie quel que soit le contexte Sonar. Sur une PR vers `main`, le script recoupe le numéro fourni par Azure avec `refs/pull/<numéro>/merge` lorsqu’ils sont tous deux disponibles. Une cible manquante ou un contexte invalide fait échouer l’étape sans soumission. Treize scénarios locaux ont exercé le Bash issu du YAML avec un Maven simulé, y compris la propagation de l’échec du scanner sur `main` et sur une PR vers `main`. La limite d’attente du Gate est de 600 secondes. [Offre SonarCloud Free](https://docs.sonarsource.com/sonarqube-cloud/administering-sonarcloud/managing-subscription/subscription-plans) · [Variables Azure Pipelines](https://learn.microsoft.com/en-us/azure/devops/pipelines/build/variables) · [Paramètres du scanner](https://docs.sonarsource.com/sonarqube-cloud/analyzing-source-code/analysis-parameters/parameters-not-settable-in-ui)

### Fiabilité et revue CSRF

- La revue des 12 entités a identifié dix méthodes `equals` et `hashCode` finales dans `Notification`, `NotificationPushToken`, `Role`, `Token` et `User`. Elles sont désormais surchargeables. L’égalité compare l’identifiant persistant et le hash reste stable sur la famille d’entité. Le test PostgreSQL exerce l’égalité symétrique et le hash avec des proxies Hibernate rattachés à une session, ainsi que les entités transitoires et les identifiants distincts. Hibernate peut initialiser le proxy lors de l’appel d’une méthode virtuelle. La session doit être disponible si le proxy est encore non initialisé.
- `JwtFilter` prend le jeton d’accès dans l’en-tête `Authorization: Bearer`. Flutter transmet explicitement les jetons, le refresh et le logout lisent le jeton dans leur corps JSON, et le flux Google envoie un jeton d’identité dans le JSON. L’activation GET utilise un code ponctuel explicite selon le contrat existant. L’API ne se sert ni d’un cookie d’authentification ni d’une session pour identifier l’appelant. CORS applique la liste des origines autorisées sans partage d’identifiants automatiques.
- Spring Security continue d’exiger un jeton CSRF par défaut pour les méthodes d’écriture. Les exceptions sont limitées aux écritures Bearer réellement exposées et aux sept POST publics d’authentification avec un type JSON explicite. Les exemptions génériques d’API ainsi que celle du chemin webhook sans contrôleur ont été retirées. Les tests MockMvc couvrent le rejet des cookies seuls, du refresh employé comme Bearer, des origines étrangères, des écritures hors liste et des corps publics non JSON. Ils vérifient aussi la compatibilité avec `application/json` paramétré et les types `+json`. [Protection CSRF dans Spring Security](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)
- Les exports fournis précèdent `31bfbd0`. Les dix méthodes correspondent au nombre d’anomalies de fiabilité du dernier relevé, mais le détail exhaustif et leur résolution restent à confirmer au prochain export. Si `S4502` est encore signalée, examiner le point de contrôle avec la justification et les preuves de test ci-dessus. Si une future route utilise des identifiants transmis automatiquement par le navigateur, elle doit rester protégée par CSRF.
- La fixture des notifications respecte le schéma historique V1 en créant une ligne de dépôt suivi et la notification associée. La colonne obligatoire `notification.tracked_repo_id` existe toujours et l’entité actuelle ne la mappe pas. Cela concerne une éventuelle recréation du flux d’insertion via JPA. La lecture et la mise à jour d’une notification existante utilisent son identité persistée.

### Reproduire les mesures locales

```powershell
Set-Location 'C:\dev\HabitFlowProject\backend'
# Java 21 et Docker Desktop démarré
.\mvnw.cmd clean verify
Set-Location ..
python scripts/measure-jacoco-coverage.py --base origin/main
```

Le calcul sur le diff retient les lignes Java ajoutées ou modifiées présentes dans le XML JaCoCo, ainsi que leurs branches. La référence Git est `origin/main` à `bb518c7`. Git et JaCoCo fixent ce périmètre local. La mesure affichée par SonarCloud dépend de la définition distante du New Code et de l’analyse effective du projet.

### Validation de la phase 5.3.1

| Périmètre Java mesuré avec JaCoCo XML | Avant, `31bfbd0` | Après, corrections locales |
| --- | --- | --- |
| Global | 81,22 % · 1 444/1 555 lignes et 282/570 branches | **85,02 %** · 1 518/1 592 lignes et 327/578 branches |
| Lignes modifiées et branches associées, diff contre `origin/main` | 67,06 % · 74/92 lignes et 40/78 branches | **96,28 %** · 125/129 lignes et 82/86 branches |

Le dernier relevé SonarCloud affichait 66,27 % sur le New Code, avec 18 lignes et 39 conditions non couvertes. Le calcul local initial retrouve les 18 lignes et compte 38 branches non couvertes. Après correction, le diff local conserve quatre lignes et quatre branches non couvertes. Ces branches concernent le traitement de certaines réponses Google, l’évaluation CORS et la validation JWT. Les mesures locales dépassent 85 % sur les deux périmètres.

- Backend Java 21.0.9, `clean verify` réussi. Sur 404 tests recensés, 401 ont réussi, dont 62 sous PostgreSQL 15.20 avec Testcontainers. Les trois tests déjà ignorés restent ignorés. Les tests couvrent aussi l’accès à une notification par son propriétaire, le refus des cookies seuls et d’un autre compte, le format JSON des envois Expo et la gestion d’un échec Expo simulé localement.
- Flutter a formaté 51 fichiers sans changement. L’analyse statique et les 44 tests avec couverture ont réussi. L’APK debug a été construit.
- Docker Engine 28.5.1 a construit l’image locale `habitflow-backend:quality-531-local`. Le test de démarrage sur un réseau jetable avec PostgreSQL 15 en mémoire a vérifié Actuator `UP`, Flyway V1 à V6 et la présence des réalisations dans OpenAPI. Les conteneurs et le réseau de test ont été retirés.
- Le diff Git confirme la préservation de Flutter, des migrations, de la configuration Maven d’import JaCoCo et des templates, de Terraform, de Kubernetes, de GHCR, du monitoring et des scripts de livraison, de smoke test et de rollback. Le paramètre `enableDelivery` reste à `false`. La CI distante, les notes de fiabilité et de sécurité ainsi que le Quality Gate restent à confirmer par une analyse Azure éligible.

## Commandes de livraison après validation de Sara

Exécuter ces commandes depuis le checkout existant après validation.

```powershell
Set-Location 'C:\dev\HabitFlowProject'
git fetch --no-tags origin
git branch --show-current
git status --short --branch
git diff --check
git diff --stat HEAD
git add -- azure-pipelines.yaml backend/src/main/java backend/src/test/java scripts/measure-jacoco-coverage.py docs/HabitFlow_Quality_Gate_Remediation.md
git diff --cached --check
git diff --cached --stat
git commit -m "Fiabilise la CI SonarCloud Free et les contrôles du backend"
git push origin feature/sara-quality-gate-remediation
```

La [PR #9 vers develop](https://github.com/dihifatima/HabitFlowProject/pull/9) se met à jour avec le push. Contrôler les changements de base, les jobs Azure et le rapport JaCoCo publié. Le journal doit expliquer que SonarCloud Free ignore cette PR.

Après fusion de cette PR, contrôler les références de promotion.

```powershell
git fetch --no-tags origin
git log --oneline origin/main..origin/develop
git diff --stat origin/main origin/develop
```

Ouvrir la [PR de promotion de develop vers main](https://github.com/dihifatima/HabitFlowProject/compare/main...develop?expand=1). Avant fusion, vérifier que la CI Azure publie une analyse de cette PR, que le scanner importe JaCoCo, que les templates sont indexés et que le Gate réussit. Vérifier également que la protection de `main` exige le contrôle Azure qui attend ce Gate. Après fusion, attendre l’analyse Azure sur `main`, rapprocher la révision analysée du nouveau commit GitHub et contrôler les taux et les anomalies résiduelles. Garder `enableDelivery=false` sur ces deux exécutions.
