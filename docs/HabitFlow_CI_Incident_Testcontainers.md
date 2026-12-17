# HabitFlow — Incident CI Testcontainers et Docker Engine

## Incident du 14 décembre 2026

Le build Azure Pipelines **18** a échoué sur le job Backend Spring Boot. Le job Mobile Flutter a réussi en 8 min 53 s. Selon le journal transmis, le backend tournait sur un agent Microsoft-hosted Ubuntu 26.04 LTS avec Java 21, Testcontainers 1.19.8 et docker-java 3.3.6.

Au démarrage de `HabitsPostgresTest`, le daemon Docker a rejeté la requête du client en API **1.32** avec un HTTP 400 et un message indiquant un minimum de **1.40**. Après cet échec, `UnixSocketClientProviderStrategy` n’a pas pu fournir de connexion Docker à Testcontainers. L’erreur est survenue avant le démarrage du conteneur PostgreSQL, donc avant les assertions d’intégration. Surefire a compté 333 tests, 0 échec d’assertion, 1 erreur d’initialisation et 3 tests ignorés préexistants. Le message `smtp down` était sans lien avec ce rejet de l’API Docker.

## Correctif Maven

Le parent Spring Boot **3.3.3** importe le BOM Testcontainers en utilisant `testcontainers.version`. Le POM du backend surcharge cette propriété avec `<testcontainers.version>1.21.4</testcontainers.version>`. Maven aligne ainsi les dépendances directes et transitives de Testcontainers à partir du BOM existant. La version 1.21.4 tente l’API Docker 1.44 en premier et conserve la 1.32 en repli pour les anciens moteurs. [Publication officielle de Testcontainers 1.21.4](https://github.com/testcontainers/testcontainers-java/releases/tag/1.21.4) · [POM publié sur Maven Central](https://central.sonatype.com/artifact/org.testcontainers/testcontainers/1.21.4)

| Dépendances effectives de portée `test` | Avant | Après |
|---|---|---|
| `org.testcontainers` — `junit-jupiter`, `testcontainers`, `postgresql`, `jdbc`, `database-commons` | 1.19.8 | 1.21.4 |
| `com.github.docker-java` — `docker-java-api`, `docker-java-transport-zerodep`, `docker-java-transport` | 3.3.6 | 3.4.2 |

L’arbre Maven filtré avant et après présente la même structure pour ces modules, avec les versions relevées ci-dessus.

```text
org.emsi:backend
+- org.testcontainers:junit-jupiter
|  \- org.testcontainers:testcontainers
|     +- com.github.docker-java:docker-java-api
|     \- com.github.docker-java:docker-java-transport-zerodep
|        \- com.github.docker-java:docker-java-transport
\- org.testcontainers:postgresql
   \- org.testcontainers:jdbc
      \- org.testcontainers:database-commons
         \- org.testcontainers:testcontainers (doublon omis)
```

## Diagnostic Azure Pipelines

L’étape **Docker Engine Diagnostics** s’exécute après l’installation de Java 21 et avant le build Maven du job `Backend`.

```bash
docker version
docker info --format 'Engine={{.ServerVersion}} OS={{.OSType}}/{{.Architecture}} Storage={{.Driver}} Cgroup={{.CgroupVersion}}'
```

`docker version` donne les versions du client, du serveur et de leurs API, dont le minimum accepté par le daemon. Le format de `docker info` limite la sortie à quatre champs du moteur sans exposer la configuration des proxys. Le build Maven, Sonar et les publications existantes restent en place. Le job Flutter et les triggers conservent leur configuration. [Référence Docker Engine API](https://docs.docker.com/reference/api/engine/) · [Référence `docker info`](https://docs.docker.com/reference/cli/docker/system/info/)

## Portée de la validation

Le poste Windows utilise Docker Desktop 4.49.0 et Docker Engine **28.5.1**, avec une API serveur **1.51** et un minimum de **1.24**. `docker version` et `docker info` ont réussi. Une lecture `docker version` avec `DOCKER_API_VERSION=1.32`, définie uniquement dans le processus de vérification, a aussi réussi. Ce moteur n’a donc pas reproduit le rejet du build 18.

Avec Java 21.0.9 et le wrapper Maven 3.9.9, le test ciblé a démarré Ryuk 0.12.0 puis le conteneur `postgres:15`. Flyway a appliqué V1 à V4 sur un schéma vide. Le scénario de mise à niveau a également appliqué V4 à partir d’un schéma en V3.

| Commande exécutée dans `backend` | Total Surefire | Réussis | Échecs | Erreurs | Ignorés |
|---|---:|---:|---:|---:|---:|
| `mvnw.cmd "-Dtest=HabitsPostgresTest" test` | 19 | 19 | 0 | 0 | 0 |
| `mvnw.cmd test` | 351 | 348 | 0 | 0 | 3 |
| `mvnw.cmd clean verify` | 351 | 348 | 0 | 0 | 3 |

`clean verify` a généré le JAR et les rapports JaCoCo XML et HTML. Les six compteurs agrégés JaCoCo concordent avec ceux relevés avant le hotfix. La couverture des lignes est de **91,15 %**, soit **1 216 lignes couvertes sur 1 334**. Les trois cas ignorés correspondent aux désactivations préexistantes dans `AuthenticationControllerTest`, `AuthTokenServiceTest` et `GlobalExceptionHandlerTest`. Les dépendances Testcontainers et docker-java restent de portée `test` et sont absentes du JAR applicatif.

Le contrôle du YAML confirme que l’ajout du diagnostic Docker est sa seule modification. Le diff local se limite à `backend/pom.xml`, `azure-pipelines.yaml` et ce rapport. Sur `feature/sara-habits-categories`, `HEAD` est à `bd884c0`, l’index est vide et `git diff --check` passe.

La validation distante reste à effectuer après validation du hotfix local. Le prochain build Azure devra confirmer les versions d’API dans le diagnostic, le démarrage de PostgreSQL, les 19 cas de `HabitsPostgresTest` ainsi que la réussite du job Backend et de ses publications.
