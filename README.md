## Aperçu de l’application

| Mes habitudes | Détail d’une habitude | Bilan mensuel | Rappels |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/habitudes.png" width="200" alt="Liste des habitudes"> | <img src="docs/images/detail.png" width="200" alt="Détail d’une habitude"> | <img src="docs/images/bilan.png" width="200" alt="Bilan mensuel"> | <img src="docs/images/rappels.png" width="200" alt="Liste des rappels"> |

*Captures réalisées sur émulateur Android avec des données fictives.*

## Résultats de la version finale

| Indicateur | Résultat au 19/12/2026 |
|---|---|
| Contrat API | OpenAPI 3.0.1 : 49 chemins, 70 opérations |
| Tests Flutter | 46 réussis |
| Tests backend | 514 réussis, 3 ignorés, 0 échec |
| Qualité | Quality Gate SonarCloud passé |
| Base de données | 12 migrations Flyway validées |
| Livraison | Pipeline #20261219.1 réussi, 2 répliques backend prêtes sur staging |

## CI/CD et observabilité

### Pipeline Azure DevOps

Quatre étapes : CI, DockerBuild, DockerPublish et Deploy.

![Pipeline Azure DevOps #20261219.1](docs/images/pipeline.png)

### Prometheus

![Cible habitflow-backend UP](docs/images/prometheus.png)

### Grafana : mémoire heap JVM

![Mémoire heap JVM](docs/images/jvm.png)

### Loki : journaux centralisés

![Journaux du backend dans Grafana Explore](docs/images/loki.png)
