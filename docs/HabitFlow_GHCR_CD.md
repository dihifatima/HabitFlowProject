# HabitFlow — GHCR et staging Kubernetes

La CI de `484e413` reste le point de départ. Fatima a introduit GHCR, les manifests de staging, Terraform et le monitoring dans `76bbfe8`. Sara a intégré ce travail et préparé la publication par commit, le déploiement par digest et la recette. Le commit `84cc024` d’Imane est hors périmètre. `azure-pipelines.yaml` et `azure-pipelines.delivery.yml` forment un seul pipeline.

## Chaîne préparée

| Étape | Exécution |
|---|---|
| CI | Agents Microsoft-hosted. Java 21, diagnostic Docker, Maven et tests PostgreSQL, SonarCloud, JUnit, JaCoCo, JAR, Flutter 3.38.1, tests, LCOV et APK. L’analyse sur `main` attend explicitement le Quality Gate pendant au plus 600 secondes. Une CI partiellement réussie ne satisfait pas la condition du build. |
| DockerBuild | Agents Microsoft-hosted. Image Linux amd64 avec bases épinglées, labels OCI source et révision et horodatage dérivé du commit. Le contexte est limité au POM et à `src/main`. Les PR et branches de travail peuvent construire sans identifiants GHCR. |
| DockerPublish | Agents Microsoft-hosted. Inclusion conditionnelle sur `main` via `enableDelivery`, désactivé par défaut. Le script charge l’archive du build, consulte GHCR, publie seulement un tag `sha-<SHA complet>` absent et vérifie les labels de l’image relue par digest. Un tag existant conforme peut être réutilisé. L’artefact `habitflow-release/release.json` contient le commit, l’image, le tag, les digests OCI et l’ID Azure. |
| Deploy et smoke | Agent Windows auto-hébergé. Validation de l’artefact et du contexte, image prête par digest avant application, vérification des Pods réels et passage des smoke tests sous le même verrou. La version devient saine seulement après ces contrôles. |

La condition d’inclusion est évaluée avant la résolution de `staging`, des groupes et du pool dédié. Un run par défaut ne référence aucune de ces ressources. [Expressions Azure](https://learn.microsoft.com/en-us/azure/devops/pipelines/process/template-expressions?view=azure-devops) · [Contrôles de ressources Azure](https://learn.microsoft.com/en-us/azure/devops/pipelines/process/approvals?view=azure-devops)

## Autorisations et configuration externe

**Fatima** confirme l’adresse du package. `ghcr.io/dihifatima/habitflow-backend` est le défaut proposé, à confirmer dans GitHub Packages. Elle valide l’accès privé, associe le package au dépôt et réserve son droit de publication à l’identité du pipeline. Le groupe Azure existant `habitflow-ghcr-publish` est la seule méthode d’authentification retenue. Il doit exposer au job `GHCR_USERNAME` et `GHCR_TOKEN`, ce dernier stocké comme secret, avec `write:packages` et accès en lecture au package. Le script réutilise ces mêmes identifiants pour le contrôle Registry V2 et Docker. Une connexion Azure de registre supplémentaire est inutile. L’identité de pull du cluster a uniquement besoin de `read:packages` et de l’accès au package. [Authentification GHCR](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry) · [API du registre](https://docs.docker.com/reference/api/registry/auth/)

**Fatima et Sara** font protéger `main` dans GitHub, avec PR approuvée et CI obligatoire, puis autorisent uniquement ce pipeline à accéder aux ressources Azure ci-dessous. Ajouter *Branch control* sur `refs/heads/main` avec branche protégée requise, et un *Exclusive lock* sur les deux environnements. Restreindre aux identités de confiance les connexions, groupes et pools. Les protections Azure restent nécessaires même si les conditions YAML excluent les PR du parcours normal. Ne pas autoriser la mise à disposition des secrets aux exécutions de forks. Vérifier `SONAR_TOKEN` dans la configuration existante.

| Ressource | Paramètres |
|---|---|
| Environnement Azure `ghcr-publish` | Approbation de première publication. Verrou exclusif avant la consultation du tag GHCR et le push. Le verrou couvre les publications de ce pipeline. Réserver le package à ces publications pour éviter une course avec un autre émetteur. |
| Environnement Azure `staging` | Approbation de première recette, verrou exclusif et accès au pipeline autorisé. |
| Groupe `habitflow-staging-smoke` | `HABITFLOW_SMOKE_EMAIL` et `HABITFLOW_SMOKE_PASSWORD`. Compte de test dédié avec rôle CLIENT, distinct de l’administrateur. |
| Pool `habitflow-staging-windows` | Défaut configurable via `stagingPool`. Installer l’agent Azure Windows sous un compte dédié dans la session ayant accès à Docker Desktop. Installer PowerShell **7.2+** et `kubectl` sur son PATH. Configurer l’accès sortant HTTPS à Azure. Tester l’accès au cluster en lançant les lectures sous cette identité. Les tâches hébergées de CI et publication n’utilisent pas ce pool. |

**Sara et le référent du cluster** préparent un kubeconfig privé pour cette seule identité. Il porte le contexte `docker-desktop` avec l’API HTTPS locale sur `6443`, et des identifiants liés à une identité autorisée uniquement dans `habitflow`. Ne pas copier le kubeconfig administrateur sur l’agent. Protéger `KUBECONFIG` et redémarrer l’agent après modification de son environnement. La limitation des ports et le rôle Kubernetes sont à vérifier séparément. [Agents Azure auto-hébergés](https://learn.microsoft.com/en-us/azure/devops/pipelines/agents/agents?view=azure-devops)

## Préparer le cluster et les secrets lors de l’activation

Les commandes de cette section sont destinées à la phase d’activation, après accord. Le référent infrastructure emploie son compte d’administration pour initialiser le namespace et créer les liaisons. Terraform est propriétaire du namespace et de `hf-db`. Les manifests gèrent les composants applicatifs. Le référent crée les autres secrets directement dans Kubernetes. `monitoring/main.tf` a été retiré pour éviter deux états concurrents. Le plan et l’état Terraform contiennent potentiellement le secret PostgreSQL. Les conserver sur un stockage à accès restreint, chiffré, sauvegardé et hors du dépôt. Fournir `TF_VAR_db_password` via le gestionnaire de secrets de la session, sans l’inscrire dans une commande ou dans Git.

    kubectl config current-context
    kubectl --context docker-desktop get node docker-desktop
    kubectl --context docker-desktop get storageclass hostpath
    terraform -chdir=infra/terraform init
    terraform -chdir=infra/terraform fmt -check
    terraform -chdir=infra/terraform validate
    terraform -chdir=infra/terraform plan -out=staging.tfplan
    # Après revue du plan et autorisation de provisionner
    terraform -chdir=infra/terraform apply staging.tfplan

Le plan initial attendu se limite au namespace `habitflow` et à `hf-db`. Le PVC PostgreSQL de 1 Gio en `hostpath` est dédié à HabitFlow. Le stockage local reste lié au nœud Docker Desktop. Le compte `hf` est créé par l’image PostgreSQL dans cette base de recette. Prévoir un rôle de migration distinct en cas d’ouverture à un usage partagé, et confirmer que `btree_gist` est disponible avant la V4. L’ancien projet `default` et ses volumes MongoDB sont exclus du périmètre.

Préparer des fichiers de bootstrap hors Git, avec des ACL limitées. `hf-backend.env` contient `JWT_SECRET_KEY`, `APP_ENCRYPTION_SECRET_KEY`, `ADMIN_EMAIL`, `ADMIN_PASSWORD` et `GOOGLE_CLIENT_ID`. Inclure les paramètres `MAIL_*` adaptés au staging pour l’inscription et l’activation du compte de recette. Les noms, formats et valeurs sont à renseigner selon la configuration Spring existante. Pour `hf-ghcr`, fournir un fichier Docker config JSON préparé avec une identité de lecture GHCR. Ce fichier contient des identifiants sensibles et doit être transmis par le canal de gestion de secrets.

    kubectl --context docker-desktop -n habitflow create -f infra/k8s/deployer-rbac.yml
    kubectl --context docker-desktop -n habitflow create rolebinding habitflow-agent --role=habitflow-deployer --user=<IDENTITE_KUBERNETES_AGENT>
    kubectl --context docker-desktop -n habitflow create secret generic hf-backend --from-env-file="<CHEMIN_PRIVE_HF_BACKEND_ENV>"
    kubectl --context docker-desktop -n habitflow create secret generic hf-ghcr --type=kubernetes.io/dockerconfigjson --from-file=.dockerconfigjson="<CHEMIN_PRIVE_DOCKER_CONFIG_JSON>"

`hf-release` est initialisé une seule fois. Le rôle ne porte que sur `habitflow` et ne permet ni suppression de ressources, ni accès aux namespaces voisins. Il permet l’exécution de la vérification PostgreSQL et les tunnels de recette dans ce namespace. Ces capacités et la lecture des trois secrets nommés réservent l’identité aux opérateurs de staging. Elles ne doivent pas être accordées à un agent de CI généraliste. Vérifier, en tant qu’identité d’agent, que `kubectl auth can-i get pods -n habitflow` répond oui et que `kubectl auth can-i get secrets -n default` répond non.

## Première publication et premier déploiement

1. Faire relire et valider l’intégration, puis l’intégrer à `main` par PR. La phase de préparation laisse `enableDelivery=false`. Le premier run avec ce réglage doit finir proprement avec CI et build Docker. Une PR ne doit contenir aucun stage consommant les ressources protégées.
2. Une fois les groupes, environnements, permissions et l’agent prêts, démarrer le pipeline manuellement sur `main` avec `enableDelivery=true`. Confirmer `ghcrImage` et `stagingPool`. Le Quality Gate doit réussir avant toute publication. Contrôler le tag SHA et les digests dans l’artefact `habitflow-release` et dans GitHub Packages. Le déploiement lit l’artefact du même run.
3. Le script démarre PostgreSQL si le staging est neuf, attend sa disponibilité et rend `backend.yml` en mémoire avec `image@sha256:…`. L’API et les Actuator restent sur des ports internes séparés. Le test ouvre un tunnel loopback, contrôle le rollout, les identifiants d’images, la disponibilité et la réponse `401` sans jeton. En cas d’autorisation, il vérifie aussi OpenAPI.
4. Pour un staging vierge, activer d’abord le compte de recette. Si le premier run s’arrête à l’authentification faute de compte, le digest est enregistré comme `pending`. Utiliser un tunnel autorisé `kubectl --context docker-desktop -n habitflow port-forward --address 127.0.0.1 service/hf-backend 8082:80` pour inscrire le compte CLIENT et suivre l’activation via le SMTP staging. Relancer avec le même digest. Le script n’enregistre une version saine qu’après l’authentification et la création ou la relecture du marqueur du compte dédié. Les déploiements suivants doivent retrouver le même UUID avant et après la mise à jour.

Pour exercer seulement la recette depuis l’agent, charger les identifiants du compte depuis le gestionnaire approuvé, puis lancer `pwsh -File scripts/Smoke-Staging.ps1 -ExpectedMarker <UUID_CONNU> -RequireOpenApi` si OpenAPI doit être disponible. Les tests standards acceptent son absence sur un profil qui la restreint.

## Rollback applicatif et restauration

`hf-release` conserve les deux dernières versions saines, leur digest, leur marqueur de recette et l’empreinte du schéma et de l’historique Flyway. Un échec ne met pas à jour la version saine. Le rollback est explicite et prend le même verrou local. Il vise la dernière version saine si le déploiement a échoué, ou la version saine précédente depuis un déploiement déjà validé. Si le schéma courant ne correspond plus exactement à l’empreinte enregistrée, le script refuse le rollback. La vérification doit aussi être effectuée après le retour d’image. Cette procédure ne relance que le conteneur backend et conserve les données.

    $env:HABITFLOW_GHCR_IMAGE = "<IMAGE_GHCR_CONFIRMEE>"
    # Injecter les deux variables du compte de recette via le gestionnaire approuvé.
    pwsh -File scripts/Deploy-Staging.ps1 -Rollback

Avant une migration risquée, effectuer une sauvegarde depuis une session d’administration sur le namespace vérifié. Utiliser un client PostgreSQL 15 autorisé en pointant vers le Service staging via un port-forward sur `127.0.0.1`. Conserver le dump chiffré hors Git et tester sa restauration sur une base isolée. Utiliser `pg_dump --format=custom --file=<DUMP_PRIVE> <CONNEXION_STAGING>` et `pg_restore --exit-on-error --dbname=<BASE_ISOLEE> <DUMP_PRIVE>`. Fournir les identifiants depuis le gestionnaire approuvé, sans URL contenant un mot de passe. Un changement incompatible de schéma demande un correctif en avant ou une restauration approuvée explicitement, avec estimation de la perte d’écritures. La restauration de la base n’est pas automatisée.

## Monitoring et diagnostic

Compose conserve les dashboards et la chaîne locale de Fatima. Définir `GRAFANA_PASSWORD` dans le fichier local protégé. Les ports suivis sont liés à la boucle locale et PostgreSQL reste sur le réseau Compose. Si un `compose.local.yaml` préexistant remplace le mapping du backend, garder `127.0.0.1:8081:8080` dans cet override local. Promtail limite sa découverte au conteneur backend et au label du service Compose `app`. Son accès au socket Docker reste réservé à un poste de laboratoire. Son remplacement par Alloy ou un collecteur maintenu relève du lot monitoring. [Fin de support Promtail](https://grafana.com/docs/loki/latest/send-data/promtail/)

Sur Kubernetes, `monitoring.yml` maintient les Services en interne. Prometheus collecte le port de gestion et persiste ses données. Grafana réutilise les fichiers de provisioning et de dashboards, et Loki persiste sur son PVC propre. Créer ces ConfigMaps et le secret Grafana lors de l’activation du monitoring. Cet ensemble est indépendant du premier déploiement API. Les logs Kubernetes nécessitent encore un collecteur maintenu.

    kubectl --context docker-desktop -n habitflow create configmap hf-grafana-datasources --from-file=monitoring/grafana/provisioning/datasources
    kubectl --context docker-desktop -n habitflow create configmap hf-grafana-providers --from-file=monitoring/grafana/provisioning/dashboards
    kubectl --context docker-desktop -n habitflow create configmap hf-grafana-dashboards --from-file=monitoring/grafana/dashboards
    kubectl --context docker-desktop -n habitflow create configmap hf-loki-config --from-file=monitoring/loki/loki-config.yml
    kubectl --context docker-desktop -n habitflow create secret generic hf-grafana --from-env-file="<CHEMIN_PRIVE_GRAFANA_ENV>"
    kubectl --context docker-desktop -n habitflow apply -f infra/k8s/monitoring.yml

| Symptôme | Contrôle |
|---|---|
| `Environment staging could not be found` | Vérifier `enableDelivery`, la branche effective, le nom exact et l’autorisation de l’environnement. |
| Tag visible mais publication arrêtée | Vérifier les permissions GHCR et les labels OCI du tag existant. Conserver le tag et examiner sa provenance. |
| `ImagePullBackOff` | Vérifier le digest et le secret `hf-ghcr` dans `habitflow`. |
| `Pending` PostgreSQL | Contrôler `hostpath`, le PVC staging et les événements dans `habitflow`. |
| Backend indisponible | Contrôler ses logs et les clés Spring de `hf-backend`, Flyway, `btree_gist` et la readiness. Éviter la publication de logs non expurgés. |
| Rollback refusé | Vérifier le schéma et l’historique Flyway avant une restauration ou un correctif en avant. |

## Validation locale de la phase 5.2

| Contrôle | Résultat |
|---|---|
| Backend | `mvnw.cmd clean verify` sous Java 21 a réussi. 348 tests réussis sur 351, 3 ignorés préexistants. Les 19 cas PostgreSQL ont passé avec un vrai conteneur `postgres:15`. JaCoCo couvre 1 215 lignes sur 1 334 (91,08 %), une ligne couverte de moins qu’en phase 5.1. |
| Flutter | Le diff des sources, de la configuration et des tests est vide par rapport à `484e413`. Les preuves de phase 5.1 sont réutilisées, avec 41 tests, 86,88 % de couverture et un APK debug. |
| Docker et Compose | Compose a validé le fichier principal et l’override local en mode silencieux. L’image `habitflow-backend:phase-5-2-local` a été reconstruite en `linux/amd64` avec les bases épinglées. Deux builds ont produit le même manifeste de plateforme. Le digest d’index local incluant l’attestation a varié. Il ne constitue pas une mesure du digest GHCR. |
| YAML, Kubernetes | 13 fichiers YAML lus par le parseur. Graphe et paramètres Azure contrôlés structurellement. Injection du digest et 15 objets Kubernetes validés avec `kubectl create --dry-run=client --validate=strict`. Le namespace `habitflow` reste absent. Les trois charges historiques et les deux PVC de 1 Gio restent présents dans `default`. |
| Scripts | Syntaxes Python et PowerShell vérifiées. Simulations du tag GHCR absent, existant et d’une PR interdite. Simulations d’un refus de rollback avec schéma divergent et d’un rollback compatible avec vérification du digest, de l’accès authentifié et du marqueur. |
| Git et sécurité | `git diff --check` passe, y compris le contrôle des fichiers non suivis. Le scan des chemins et signatures usuelles des changements n’a signalé aucun secret. `HEAD` reste à `484e413` et l’index est vide. |
| Terraform | Binaire absent du PATH. L’initialisation, la validation et le plan restent à exécuter sur le poste de provisionnement. |

Aucun push GHCR, run Azure, déploiement, enregistrement d’agent ni changement sur les ressources Kubernetes ou les volumes n’a été effectué. Les preuves de GHCR, du Quality Gate distant, de l’accès via le pool et de la recette staging sont à produire après configuration. Le mot de passe Grafana doit également être renouvelé dans une instance existante si elle avait déjà initialisé son volume avec l’ancien défaut.

## Fichiers de la phase 5.2

| Action | Fichiers |
|---|---|
| Nouveaux | `backend/.dockerignore`, `backend/src/main/resources/application-staging.properties`, `docs/HabitFlow_GHCR_CD.md`, `infra/k8s/backend-services.yml`, `infra/k8s/deployer-rbac.yml`, `scripts/Deploy-Staging.ps1`, `scripts/Smoke-Staging.ps1`, `scripts/publish-ghcr.py`. |
| Modifiés | `.gitignore`, `azure-pipelines.yaml`, `azure-pipelines.delivery.yml`, `backend/Dockerfile`, `backend/src/main/java/org/emsi/HabitFlowProject/security/SecurityConfig.java`, `docker-compose.yml`, `infra/k8s/backend.yml`, `infra/k8s/monitoring.yml`, `infra/k8s/postgres.yml`, `infra/terraform/main.tf`, `monitoring/promtail/promtail-config.yml`. |
| Retiré de l’arbre local | `monitoring/main.tf`, racine Terraform dupliquée ajoutée lors de la phase 5.1 et encore non suivie. |

## Commit local proposé après revue

    git status --short --untracked-files=all
    git add -- .gitignore azure-pipelines.yaml azure-pipelines.delivery.yml backend/.dockerignore backend/Dockerfile backend/pom.xml backend/src/main/java/org/emsi/HabitFlowProject/security/SecurityConfig.java backend/src/main/resources/application.properties backend/src/main/resources/application-prod.properties backend/src/main/resources/application-staging.properties docker-compose.yml
    git add -- infra/k8s/backend.yml infra/k8s/backend-services.yml infra/k8s/postgres.yml infra/k8s/deployer-rbac.yml infra/k8s/monitoring.yml infra/terraform/main.tf monitoring/grafana monitoring/loki/loki-config.yml monitoring/prometheus/prometheus.yml monitoring/promtail/promtail-config.yml scripts/Deploy-Staging.ps1 scripts/Smoke-Staging.ps1 scripts/publish-ghcr.py docs/HabitFlow_Phase5_1_Integration_DevOps.md docs/HabitFlow_GHCR_CD.md
    git diff --cached --check
    git diff --cached --stat
    git commit -m "Prepare HabitFlow GHCR and Kubernetes staging delivery" -m "Integrate monitoring and infrastructure from Fatima Dihi (76bbfe8)."
