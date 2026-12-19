# HabitFlow — Smart Habit

HabitFlow accompagne le suivi d’habitudes quotidiennes et hebdomadaires. L’application permet de gérer ses habitudes et catégories, de définir des objectifs, d’enregistrer des réalisations et de consulter leur historique et leur progression. Elle comporte des rappels, une boîte de notifications et un espace d’administration réservé aux comptes habilités.

**EMSI · Module DevOps · Groupe 4IIR 2DSIG2 · Année 2026–2027**

**Équipe** — Sara Harib, Houda El Amrani, Imane Hachefi et Fatima Dihi

**Encadrant** — M. Nadiri Abdeljalil

La remise Classroom intègre la version de référence [`fcea73e`](https://github.com/dihifatima/HabitFlowProject/commit/fcea73e639b1acf4aab4bf24987ab4e4ca73f780), issue de la [PR 20](https://github.com/dihifatima/HabitFlowProject/pull/20) du dépôt de développement.

## Architecture et structure

Flutter (Dart, Riverpod, GoRouter et Dio) communique avec une API REST Spring Boot 3.3.3 sur Java 21. Spring Security contrôle les accès par session JWT, rôle et appartenance des données. PostgreSQL 15 conserve les données et Flyway applique les migrations versionnées V1 à V12.

| Chemin | Contenu |
|---|---|
| [`backend/`](backend/) | API, règles métier, accès aux données, migrations, tests Maven et [Dockerfile](backend/Dockerfile) multi-étapes |
| [`mobile/`](mobile/) | Application Flutter, tests Dart et recettes sur appareil ou émulateur |
| [`docker-compose.yml`](docker-compose.yml) | Backend, PostgreSQL, MailHog et services d’observabilité pour le développement local |
| [`infra/k8s/`](infra/k8s/) et [`infra/terraform/`](infra/terraform/) | Manifests staging et socle Terraform |
| [`monitoring/`](monitoring/) | Configurations de collecte, sources de données Grafana et tableaux de bord |
| [`scripts/`](scripts/) | Publication GHCR, déploiement staging et smoke tests |
| [`docs/`](docs/) | Conception, intégration et documentation de recette |
| [`azure-pipelines.yaml`](azure-pipelines.yaml) et [`azure-pipelines.delivery.yml`](azure-pipelines.delivery.yml) | Intégration continue et livraison conditionnelle |

## Démarrer en local

### Prérequis

- Git et Docker Desktop avec le moteur Linux et Docker Compose v2.
- Flutter **3.38.1**, Dart **3.10.0**, Android SDK et un émulateur Android pour lancer le mobile.
- JDK **21** pour les commandes Maven locales et la chaîne Android. Maven Wrapper est fourni dans le backend.
- PowerShell pour les exemples ci-dessous. Docker Desktop Kubernetes, `kubectl` et Terraform servent uniquement au parcours staging.

### 1. Configurer le backend et PostgreSQL

Depuis la racine du dépôt, créer un fichier local `.env`, ignoré par Git. Remplacer chaque marqueur entre chevrons par une valeur de développement. Garder le même utilisateur, mot de passe et nom de base dans les deux groupes PostgreSQL et Spring. Si un répertoire `backup/data` contient déjà une base, réutiliser sa configuration ou travailler dans un nouveau clone isolé.

```dotenv
POSTGRES_DB=habitflow
POSTGRES_USER=habitflow
POSTGRES_PASSWORD=<mot_de_passe_local_db>
DB_URL=jdbc:postgresql://postgres-db:5432/habitflow
DB_USERNAME=habitflow
DB_PASSWORD=<meme_mot_de_passe_local_db>

JWT_SECRET_KEY=<64_octets_aleatoires_encodes_en_Base64>
APP_ENCRYPTION_SECRET_KEY=<32_octets_aleatoires_distincts_encodes_en_Base64>
ADMIN_EMAIL=<adresse_admin_de_recette>
ADMIN_PASSWORD=<mot_de_passe_admin_local>
GOOGLE_CLIENT_ID=

MAIL_HOST=mailhog
MAIL_PORT=1025
MAIL_SMTP_AUTH=false
MAIL_STARTTLS=false

FIREBASE_ENABLED=false
GRAFANA_PASSWORD=<mot_de_passe_grafana_local>
```

Les clés JWT et de chiffrement doivent être générées et conservées localement. Garder les clés stables pour la même base de développement. `GOOGLE_CLIENT_ID` peut rester vide pour travailler avec le parcours de connexion par e-mail. Renseigner un client OAuth Web réel et l’identifiant public correspondant côté Flutter si la connexion Google doit être testée. Les identifiants et fichiers privés restent hors Git.

`GRAFANA_PASSWORD` est requis par l’interpolation du fichier Compose, même lorsque la commande cible uniquement les services applicatifs. Pour une démo avec Firebase désactivé, laisser `FIREBASE_ENABLED=false`. Fournir un compte de service privé uniquement pour une recette Firebase autorisée, en suivant la configuration du montage du service `app`.

### 2. Démarrer et vérifier la pile applicative

```powershell
docker compose config --quiet
docker compose up -d --build postgres-db mailhog app
docker compose ps
Invoke-RestMethod 'http://127.0.0.1:8080/actuator/health'
```

Le backend attend que `postgres-db` réponde au contrôle `pg_isready`. Flyway applique les migrations au démarrage. PostgreSQL reste sur le réseau Compose et conserve ses fichiers dans le montage local `./backup/data`. Si le backend n’est pas encore prêt, consulter `docker compose logs --tail 100 app` et réessayer après le démarrage.

| Interface locale | Adresse |
|---|---|
| Swagger UI | [127.0.0.1:8080/swagger-ui.html](http://127.0.0.1:8080/swagger-ui.html) |
| Spécification OpenAPI | [127.0.0.1:8080/api-docs](http://127.0.0.1:8080/api-docs) |
| État du backend | [127.0.0.1:8080/actuator/health](http://127.0.0.1:8080/actuator/health) |
| MailHog, codes d’activation et réinitialisation | [127.0.0.1:8025](http://127.0.0.1:8025) |

### 3. Lancer Flutter

Une fois le backend disponible, démarrer l’émulateur Android et exécuter :

```powershell
Set-Location mobile
flutter pub get
flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080
```

`10.0.2.2` désigne la machine hôte depuis l’émulateur Android. Le port 8080 correspond au Compose versionné dans ce dépôt. Adapter l’URL à l’environnement réellement utilisé. Le client accepte l’HTTP local en mode debug. Les autres builds exigent une URL HTTPS explicite. Voir le [guide mobile](mobile/README.md) pour la configuration OAuth et les contrats d’accès au compte.

## Tests et couverture

Exécuter les commandes backend dans `backend/` et les commandes Flutter dans `mobile/` :

| Périmètre | Commandes | Résultat |
|---|---|---|
| Spring Boot | `./mvnw.cmd clean verify` sous Windows ou `./mvnw clean verify` sous Linux | JAR, tests JUnit/Surefire et rapport JaCoCo. Les tests d’intégration PostgreSQL via Testcontainers exigent un moteur Docker fonctionnel. |
| Flutter | `flutter pub get`, `dart format --output=none --set-exit-if-changed .`, `flutter analyze`, `flutter test --coverage` | Contrôles de formatage, analyse, tests de contrat et widgets, rapport LCOV. |
| APK de recette | `flutter build apk --debug` | `mobile/build/app/outputs/flutter-apk/app-debug.apk`. |

Les rapports Maven se trouvent dans `backend/target/surefire-reports/` et `backend/target/site/jacoco/`. La couverture Dart se trouve dans `mobile/coverage/lcov.info`. Les recettes instrumentées de [`mobile/integration_test/`](mobile/integration_test/) sont un parcours séparé du job `flutter test`. Les rapports de couverture mesurent les lignes ou branches parcourues. L’onglet Tests Azure indique les verdicts des tests publiés. Voir le [retour sur l’incident Testcontainers](docs/HabitFlow_CI_Incident_Testcontainers.md) et les [notes de remédiation qualité](docs/HabitFlow_Quality_Gate_Remediation.md).

## Azure Pipelines et distribution

- **CI.** Les push sur `main`, `develop` et `feature/*` ainsi que les PR GitHub vers `main` et `develop` sont déclarés dans le YAML. Les jobs Backend et Mobile utilisent des agents hébergés Ubuntu. Ils publient le JAR, JaCoCo, LCOV et l’APK debug. Les résultats Surefire sont importés dans Azure. SonarCloud analyse `main` et les PR vers `main`, avec attente du Quality Gate.
- **Image.** Après réussite intégrale de la CI, `DockerBuild` produit l’image Linux amd64 du backend avec un label de révision OCI. Le Dockerfile sépare la compilation Maven et le runtime Java.
- **Livraison.** Le template est inclus sur `main`, hors PR, avec `enableDelivery=true` (désactivé par défaut). `DockerPublish` publie ou vérifie le tag dérivé du SHA sur GHCR et transmet l’artefact `habitflow-release`. L’agent Windows auto-hébergé consomme cet artefact, déploie l’image par digest, vérifie le rollout et exécute le smoke test de staging.

La configuration et les autorisations du pipeline Azure sont attachées au projet Azure DevOps. La présence du YAML dans Classroom documente la chaîne. Le run historique **#20261219.1** correspond à `fcea73e` dans le dépôt de développement et affiche quatre étapes réussies. Voir le [guide GHCR et staging](docs/HabitFlow_GHCR_CD.md).

## Kubernetes et Terraform

Le staging de recette cible Kubernetes Docker Desktop, contexte `docker-desktop`, dans le namespace `habitflow`. Le Deployment `hf-backend` déclare deux réplicas. Son Service expose l’API sur le port interne 80 et la gestion Actuator sur 8081. PostgreSQL 15 utilise un réplica et un PVC `hostpath` de 1 Gio. Les sondes Kubernetes vérifient le démarrage et la disponibilité. La readiness Spring de staging inclut la base.

[Terraform](infra/terraform/main.tf) déclare le namespace et le Secret `hf-db`. Le [lock Terraform](infra/terraform/.terraform.lock.hcl) fixe la version du provider Kubernetes à 2.38.0. Les manifests gèrent les workloads et Services. L’état Terraform, les identifiants GHCR et les autres secrets sont préparés par l’opérateur habilité. Voir le [bootstrap staging](docs/HabitFlow_Staging_Bootstrap.md).

Contrôles depuis la racine sur un poste autorisé, avec le staging déjà disponible :

```powershell
terraform -chdir=infra/terraform fmt -check -no-color
kubectl --context docker-desktop -n habitflow get deployments,services,pvc
kubectl --context docker-desktop -n habitflow get pods -l app=hf-backend
```

## Prometheus, Grafana, Loki et Alloy

Pour compléter la pile locale après sa configuration :

```powershell
docker compose up -d prometheus grafana loki promtail
```

- **Métriques** — Actuator expose les métriques Micrometer sur `/actuator/prometheus`. [Prometheus](http://127.0.0.1:9090/targets) scrute le backend toutes les 15 secondes. [Grafana](http://127.0.0.1:3000) affiche notamment les tableaux HTTP et JVM. Les sources et dashboards sont provisionnés depuis [`monitoring/grafana/`](monitoring/grafana/).
- **Journaux** — Promtail collecte les logs du conteneur backend sous Compose. Sur Kubernetes, [Grafana Alloy](infra/k8s/alloy.yml) collecte les logs des Pods du backend et les transmet à Loki. Dans Grafana Explore sur staging, le sélecteur LogQL `{app="hf-backend", namespace="habitflow"}` cible ces journaux.

## Liens projet

- [Dépôt officiel GitHub Classroom](https://github.com/iir26-S1/devops-2026-g2-projet-group-3) et [dépôt de développement](https://github.com/dihifatima/HabitFlowProject)
- [Azure DevOps — projet HabitFlowProject et Boards](https://dev.azure.com/FatimaDihi/HabitFlowProject) · [Azure Pipelines — historique des exécutions](https://dev.azure.com/FatimaDihi/HabitFlowProject/_build)
- [Figma — maquettes HabitFlow](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU)
- [SonarCloud — analyse du projet](https://sonarcloud.io/project/overview?id=dihifatima_HabitFlowProject)

Les espaces privés nécessitent les droits de consultation de l’équipe ou du correcteur.

## Limites connues

- La remise Android est une version debug destinée à la recette, qui nécessite un backend accessible. Le dépôt ne contient pas de déploiement mobile de production.
- La réception de notifications Firebase sur appareil reste à valider dans l’environnement de recette. Le transport était désactivé sur le staging documenté. Un message générique lors d’une saisie de réalisation est signalé dans la recette de remise.
- Le staging Docker Desktop est mono-poste et la base utilise un stockage local. Prometheus suit le Service backend en staging, ce qui limite l’interprétation des métriques par réplique.
- Les déclencheurs push ne couvrent que les motifs déclarés. SonarCloud et la livraison suivent leurs propres conditions. Les rapports et le digest à présenter doivent provenir de l’exécution et du commit examinés.
