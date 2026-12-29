# HabitFlow — Smart Habit

> **Construire de bonnes habitudes, un jour après l’autre.**
> Application mobile Flutter de suivi des habitudes, connectée à une API Spring Boot et livrée avec une chaîne DevOps complète.

**EMSI · Modules Développement mobile (Flutter) et DevOps · Année 2026–2027**

**Équipe** — Sara Harib, Houda El Amrani, Imane Hachefi et Fatima Dihi

**Encadrement** — Pr. Hanae Sbai (Flutter) et M. Nadiri Abdeljalil (DevOps)

Version de référence : [`fcea73e`](https://github.com/dihifatima/HabitFlowProject/commit/fcea73e639b1acf4aab4bf24987ab4e4ca73f780), issue de la [PR 20](https://github.com/dihifatima/HabitFlowProject/pull/20).

## Le projet

Avec des objectifs, des rappels et des historiques dispersés, il est difficile de rester régulier. HabitFlow les réunit dans un espace personnel sécurisé.

- **Habitudes** quotidiennes ou hebdomadaires, avec catégories, recherche, filtres et tri.
- **Objectifs** chiffrés et datés, saisie des réalisations et historique.
- **Progression** par jour, semaine ou mois, séries et badges.
- **Rappels** programmables et boîte de notifications.
- **Comptes** avec activation par e-mail, session JWT et récupération du mot de passe.
- **Administration** des comptes, des rôles et des catégories communes.

## Aperçu de l’application

| Mes habitudes | Détail d’une habitude | Bilan mensuel | Rappels |
|:---:|:---:|:---:|:---:|
| <img src="docs/images/habitudes.png" width="200" alt="Liste des habitudes"> | <img src="docs/images/detail.png" width="200" alt="Détail d’une habitude"> | <img src="docs/images/bilan.png" width="200" alt="Bilan mensuel"> | <img src="docs/images/rappels.png" width="200" alt="Liste des rappels"> |

*Captures réalisées sur émulateur Android avec des données fictives.*

## Un travail d’équipe

| Membre | Domaines attribués au planning |
|---|---|
| Fatima Dihi | Authentification, profil, rappels et notifications |
| Sara Harib | Habitudes, catégories, qualité et DevOps |
| Houda El Amrani | Objectifs, réalisations et sécurité |
| Imane Hachefi | Progression, badges et administration |

La recette et les livrables ont été menés **collectivement**.

**Notre méthode**

- Un backlog organisé dans **Azure Boards** (fonctionnalités, user stories et tâches).
- Une intégration progressive par **pull requests**, avec contrôles automatiques.
- Une progression par étapes : conception, socle applicatif, compléments, puis consolidation et livraison.

**Les défis relevés ensemble**

| Défi | Notre réponse |
|---|---|
| 22 fichiers en conflit à l’intégration | Résolution puis vérifications locales avant fusion |
| Quality Gate en échec (67,57 % de couverture pour 80 % requis) | 35 tests backend ajoutés, sans abaisser le seuil |
| Redémarrage d’une réplique sur staging | Diagnostic par les logs et correction de la configuration Firebase |
| Cohérence graphique entre les écrans | Harmonisation de la palette, validée par analyse et tests de widgets |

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

```mermaid
flowchart LR
    A[Pull request] --> B[CI : build, tests, qualité]
    B --> C[Image Docker]
    C --> D[Publication GHCR]
    D --> E[Staging Kubernetes]
    E --> F[Prometheus, Grafana, Loki]
```

### Pipeline Azure DevOps

![Pipeline Azure DevOps #20261219.1](docs/images/pipeline.png)

<details>
<summary><b>Voir les captures de supervision</b></summary>

### Prometheus

![Cible habitflow-backend UP](docs/images/prometheus.png)

### Grafana : mémoire heap JVM

![Mémoire heap JVM](docs/images/jvm.png)

### Loki : journaux centralisés

![Journaux du backend dans Grafana Explore](docs/images/loki.png)

</details>
