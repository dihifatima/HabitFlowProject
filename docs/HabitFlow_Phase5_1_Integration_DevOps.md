# HabitFlow — Phase 5.1 — Intégration DevOps locale

## Base de reprise

Branche `feature/sara-continuous-deployment`, référence `484e413`. Les changements du commit `76bbfe8` de Fatima ont été repris dans l’arbre de travail par application de leur diff propre. Le commit `84cc024` d’Imane est hors périmètre. Le backend métier, les migrations Flyway V1 à V4 et les sources et tests Flutter restent identiques à `484e413`.

Le diff de Fatima s’appliquait directement aux 17 fichiers hors pipeline. La réconciliation manuelle a porté sur Azure YAML, avec les jobs de la baseline et les stages de livraison de Fatima. Le choix de PostgreSQL 15 modifie uniquement la version de l’image déclarée dans le manifeste staging.

| Fichiers | Résolution |
|---|---|
| `azure-pipelines.yaml` | Les jobs Backend et Mobile de `484e413` sont regroupés dans le stage `CI`. Le diagnostic Docker, Java 21, le pin Flutter 3.38.1, SonarCloud, JUnit, JaCoCo, le JAR et l’APK sont conservés avec les déclencheurs et le pool existants. |
| `azure-pipelines.delivery.yml` | Les stages Docker et Deploy de Fatima sont conservés dans un template indépendant, avec les références de registre et de cluster en paramètres. Le pipeline actif ne référence pas ce template. |
| `backend/pom.xml` | Ajout de Micrometer Prometheus à la baseline qui gère déjà Testcontainers 1.21.4. |
| `SecurityConfig.java`, `application.properties`, `application-prod.properties` | Reprise des paramètres Actuator, des étiquettes et histogrammes Micrometer et de l’autorisation de lecture des métriques introduits par Fatima. |
| `docker-compose.yml`, `monitoring/` | Reprise de Prometheus, Grafana, Loki, Promtail, du provisioning Grafana et de ses deux tableaux de bord. |
| `infra/k8s/backend.yml`, `monitoring.yml`, `postgres.yml` | Reprise des manifests. `postgres.yml` utilise `postgres:15` en cohérence avec Compose et les tests PostgreSQL. Le PVC appartient au namespace prévu `habitflow`. |
| `infra/terraform/main.tf`, `monitoring/main.tf` | Reprise des deux fichiers du commit. Ils décrivent les mêmes ressources et doivent être réconciliés avant toute exécution. |

## Blocage Azure

Le run `#20261214.6`, build 23, échouait avant tout job parce que l’environnement `staging` était absent ou non autorisé. En retirant la référence au template de livraison du pipeline actif, la prévalidation de la CI n’a plus de job `Staging`, de connexion GHCR ou de connexion Kubernetes à résoudre. La publication et le déploiement restent inaccessibles via le YAML actif, y compris lors d’un run sur `main`. La réactivation exigera une modification revue du YAML après validation des ressources et des permissions Azure. [Run de référence](https://dev.azure.com/FatimaDihi/HabitFlowProject/_build/results?buildId=23)

## Périmètre de l’infrastructure

La cible retenue pour une prochaine phase est Kubernetes Docker Desktop, avec un agent Azure auto-hébergé autorisé à joindre le cluster, un namespace `habitflow` et un stockage PostgreSQL 15 distinct. Les Deployments `frontend` et `robo-backend`, le StatefulSet `robo-mongo`, leurs Services et les deux PVC et PV MongoDB de `default` sont hors du périmètre HabitFlow. Les vérifications de cette phase portent sur les fichiers et les builds locaux. Aucun manifeste n’a été appliqué.

## Validations locales

| Vérification | Résultat |
|---|---|
| `mvnw.cmd clean verify` sous Java 21 | Succès. 351 tests comptés, **348 réussis**, 0 échec, 0 erreur, 3 ignorés préexistants. |
| `HabitsPostgresTest` | Conteneur `postgres:15` démarré. **19 scénarios réussis**, 0 échec, 0 erreur et 0 ignoré. |
| JaCoCo | **91,15 %** des lignes couvertes, 1 216 sur 1 334. |
| Flutter 3.38.1 et Dart 3.10.0 | `flutter pub get`, formatage et analyse réussis. **41 tests réussis**, 0 échec, 0 ignoré. Couverture **86,88 %** des lignes, 1 741 sur 2 004. |
| APK debug | `flutter build apk --debug --no-pub` réussi avec Java 21. APK généré dans `mobile/build/app/outputs/flutter-apk/app-debug.apk`. |
| Compose | Validation réussie du fichier principal seul et avec `compose.local.yaml`, sans démarrer les services. |
| Docker Engine 28.5.1 | Construction réussie de `habitflow-backend:phase-5-1-local` pour `linux/amd64`. Identifiant local `sha256:b93c924fd2b0f603f7da8d095c50d0a18f97f84c3af7eeb78449e8247eeba116`. |
| YAML | Les deux fichiers Azure, Compose et les manifests Kubernetes ont été analysés. La comparaison structurelle confirme les jobs, les déclencheurs et le pool de référence et l’absence de référence au template de livraison. |

Les vérifications attestent la CI locale. Une exécution Azure sur le futur commit reste nécessaire pour confirmer la prévalidation et l’usage des ressources du projet.

`git diff --check` passe. La branche reste à `484e413` avec un index vide, six fichiers suivis modifiés et quatorze fichiers ajoutés à l’arbre de travail. Les volumes et les ressources Kubernetes n’ont fait l’objet d’aucune opération d’administration.

## Réserves avant la livraison

- Fatima doit confirmer le nom réel du package et les droits des connexions `ghcr-habitflow` et `k8s-staging`. `OWNER` demeure un emplacement réservé dans le template et le manifeste.
- Le template reprend le passage d’une référence initiale `latest` au tag de commit. La phase suivante devra injecter le digest vérifié avant l’application, prévoir la lecture d’une image privée, puis contrôler le rollout, la santé et les appels de recette. La sérialisation et le retour au digest précédent restent à mettre en place.
- Le namespace, la classe de stockage, les secrets applicatifs, le PVC et les prérequis Flyway dont `btree_gist` sont à vérifier au moment de la recette staging. Le retour d’image dépend de la compatibilité du schéma.
- Le monitoring Compose conserve le comportement de Fatima. Avant de l’exposer en staging, restreindre la lecture des métriques et de Grafana, supprimer le mot de passe de secours et définir le périmètre de collecte Docker. L’observabilité Kubernetes doit encore reprendre le provisioning de Grafana, la collecte de logs et la persistance. [Fin de support de Promtail](https://grafana.com/docs/loki/latest/send-data/promtail/)
- Les deux racines Terraform référencent les mêmes objets et doivent être ramenées à une source de gestion unique. Le statut effectif du Quality Gate SonarCloud reste à vérifier sur Azure.
