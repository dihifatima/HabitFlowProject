# HabitFlow — Livraison Flutter de la phase 2

## Références et baseline

Branche `feature/sara-habits-categories`, commit de base `0d7986a`. Les changements backend livrés en phase 1 constituent la baseline de travail. Le contrat consommé est documenté dans [le dossier de phase 1](HabitFlow_Phase1_Contrat_et_tracabilite.md) et a été vérifié sur le vrai endpoint `/api-docs`. Le [cahier des charges](HabitFlow_Cahier_des_charges_Flutter.pdf) et la [conception S2](HabitFlow_Dossier_Conception_S2.pdf) décrivent la recherche serveur, les catégories visibles et la création avec cible.

Les empreintes SHA-256 des 31 fichiers modifiés ou créés en phase 1 concordent avant et après les travaux Flutter. `HEAD` reste à `0d7986a` et l’index reste vide. Les migrations V1 à V4 et les configurations DevOps conservent leur contenu de départ. Le bilan hérité rapporte 348 tests backend réussis et trois ignorés.

Les sept PBI et les liens vers leurs 64 tâches ont été revus dans Azure Boards. Le champ **Acceptance Criteria** reste vide sur les sept fiches. Les vérifications ci-dessous proviennent du cahier, de S2 et des contrats phase 1. Les statuts Azure n’ont pas été modifiés.

## Écrans et navigation

| Écran | Correspondance et comportement |
|---|---|
| Mes habitudes | [E04](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-115). Recherche débouncée, catégories et états cumulables, tri par titre ou début, pagination et actualisation. Affichage séparé de la liste vide, de l’absence de résultats et des erreurs. |
| Nouvelle habitude | [E05](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-149). Saisie des champs du contrat et ajout de la description et de la date de début exigées par S2 et Azure. Une nouvelle catégorie personnelle peut être créée et sélectionnée sans perdre le formulaire. |
| Modification | Formulaire partagé, initialisé avec le détail serveur. Le formulaire conserve le brouillon pendant les actualisations. L’unité, la fréquence et la date restent visibles en lecture seule. |
| Détail | [E06](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-180). Cible réelle et période de début, données métier et actions d’édition et de suppression confirmée. |
| Catégories | [E13](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-413) guide la présentation du catalogue commun. Le parcours client ajoute le CRUD des catégories personnelles et réserve le commun à la consultation. |

La palette bleu profond et bleu brume s’applique au module. La navigation expose **Habitudes**, **Profil** et **Notifications** avec son compteur. La destination après connexion reste le profil. [E03](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-85) dépend des données de suivi et des agrégats des autres lots.

## Architecture et intégration

- `features/habits/data/` contient le décodage de la page, de l’habitude, de la cible, les DTO et l’API. `features/habits/application/` contient le chargement du détail, la liste paginée, le debounce et l’éviction des résultats obsolètes. `features/habits/presentation/` contient la liste, le détail et le formulaire partagé.
- `features/categories/` utilise la même séparation pour les catégories visibles et leur gestion. Les mutations rafraîchissent les catégories ainsi que les habitudes associées.
- `app.dart` ajoute les routes et le garde `CLIENT`. `AuthenticatedApi` transmet le query string à Dio en passant par le renouvellement de session existant. Une nouvelle révision de session invalide les lectures privées. Les messages 404 et 409 s’appuient sur les codes métier du serveur.
- `core/ui/habit_module_ui.dart` applique le thème du module et réutilise les composants d’erreur, de chargement et de formulaire de `account_ui.dart`. Les deux écrans de compte existants utilisent la navigation étendue.

Les fichiers Flutter modifiés sont `lib/app.dart`, `lib/core/network/authenticated_api.dart`, `lib/core/network/api_failure.dart`, `lib/core/ui/account_navigation.dart`, `lib/features/authentication/application/session_controller.dart`, `lib/features/profile/presentation/profile_pages.dart`, `lib/features/notifications/presentation/notifications_pages.dart`, `pubspec.yaml` et `pubspec.lock`. Les nouveaux fichiers sont dans `lib/features/habits/`, `lib/features/categories/`, `lib/core/ui/habit_module_ui.dart`, `integration_test/`, `test/habits_contract_test.dart`, `test/habit_module_widget_test.dart` et `test/support/habit_fixtures.dart`. L’instrumentation Android utilise `integration_test`, fourni par le SDK Flutter.

| API | Utilisation mobile |
|---|---|
| `GET /api/client/habits` | Filtres et page transmis à Dio. Résultats dédupliqués par UUID au chargement d’une page supplémentaire. |
| `POST /api/client/habits` | Titre, description, catégorie, unité, fréquence, date civile et cible. Un nombre saisi comme `0,5` est transmis comme `0.5`. |
| `GET/PUT/DELETE /api/client/habits/{habitId}` | Détail réel, édition limitée et suppression après confirmation. |
| `GET/POST /api/client/categories` et `PUT/DELETE /api/client/categories/{id}` | Catalogue commun et personnel, mutations personnelles et traitement des conflits. |

## Matrice des sept PBI et des 64 tâches

Les tâches backend renvoient aux preuves de la phase 1. Les tâches de test renvoient aux contrats et widgets lorsqu’elles couvrent le côté Flutter, ou aux preuves PostgreSQL lorsque la vérification relève du serveur.

| PBI | Tâche | Rôle | Exigence Azure Boards | Preuve ou dépendance |
|---|---|---|---|---|
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#195](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/195) | Backend | Développer l’API de récupération des habitudes | Contrat et recette PostgreSQL de la phase 1. |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#196](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/196) | Backend | Récupérer les habitudes de l’utilisateur connecté | Contrat et recette PostgreSQL de la phase 1. |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#197](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/197) | Backend | Retourner les informations et catégories associées | Contrat et recette PostgreSQL de la phase 1. |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#198](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/198) | Frontend | Créer l’écran de liste des habitudes | E04 – liste privée, état vide et accès au détail |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#199](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/199) | Frontend | Afficher le nom, la description et la fréquence | E04 – liste privée, état vide et accès au détail |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#200](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/200) | Frontend | Afficher les catégories associées | E04 – liste privée, état vide et accès au détail |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#201](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/201) | Frontend | Gérer l’affichage d’une liste vide | E04 – liste privée, état vide et accès au détail |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#202](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/202) | Tests | Tester la récupération des habitudes | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#194](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | [#203](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/203) | Tests | Tester leur affichage sur mobile | Widget de liste et contrat de collection |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#205](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/205) | Backend | Créer l’entité et la table des habitudes | Contrat et recette PostgreSQL de la phase 1. |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#206](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/206) | Backend | Développer l’API de création | Contrat et recette PostgreSQL de la phase 1. |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#207](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/207) | Backend | Définir les règles de validation | Contrat et recette PostgreSQL de la phase 1. |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#208](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/208) | Backend | Associer l’habitude à son utilisateur et à sa catégorie | Contrat et recette PostgreSQL de la phase 1. |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#209](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/209) | Frontend | Créer le formulaire d’ajout | E05 – création, date et catégorie visible |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#210](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/210) | Frontend | Ajouter les champs nom et description | E05 – création, date et catégorie visible |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#211](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/211) | Frontend | Ajouter le choix de catégorie | E05 – création, date et catégorie visible |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#212](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/212) | Frontend | Ajouter la sélection de fréquence | E05 – création, date et catégorie visible |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#213](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/213) | Frontend | Ajouter la date de début | E05 – création, date et catégorie visible |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#214](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/214) | Frontend | Afficher les messages de validation | E05 – création, date et catégorie visible |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#215](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/215) | Tests | Tester la création avec des données valides et invalides | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#204](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | [#216](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/216) | Tests | Tester le parcours complet d’ajout | Widget de création et payload POST |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#218](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/218) | Backend | Développer l’API de modification | Contrat et recette PostgreSQL de la phase 1. |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#219](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/219) | Backend | Vérifier l’appartenance de l’habitude à l’utilisateur | Contrat et recette PostgreSQL de la phase 1. |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#220](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/220) | Backend | Mettre à jour les informations | Contrat et recette PostgreSQL de la phase 1. |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#221](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/221) | Frontend | Ajouter l’écran de modification | Formulaire partagé, édition depuis E06 |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#222](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/222) | Frontend | Préremplir les informations | Formulaire partagé, édition depuis E06 |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#223](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/223) | Frontend | Permettre la modification des champs | Formulaire partagé, édition depuis E06 |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#224](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/224) | Frontend | Actualiser la liste après modification | Formulaire partagé, édition depuis E06 |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#225](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/225) | Tests | Tester la modification des informations | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#217](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | [#226](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/226) | Tests | Tester le parcours de modification | Widget d’édition et vérification du payload PUT |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#228](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/228) | Backend | Développer l’API de suppression | Contrat et recette PostgreSQL de la phase 1. |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#229](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/229) | Backend | Vérifier les droits de suppression | Contrat et recette PostgreSQL de la phase 1. |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#230](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/230) | Backend | Gérer les données de suivi associées | Partiel. La suppression de la cible est vérifiée en phase 1. Réalisations et rappels attendent leurs lots. |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#231](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/231) | Frontend | Ajouter l’action de suppression | Confirmation et retour à la liste dans E06 |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#232](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/232) | Frontend | Afficher une confirmation | Confirmation et retour à la liste dans E06 |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#233](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/233) | Frontend | Actualiser la liste après suppression | Confirmation et retour à la liste dans E06 |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#234](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/234) | Tests | Tester la suppression | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#227](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | [#235](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/235) | Tests | Vérifier le traitement des données associées | Partiel. La suppression de la cible est vérifiée en phase 1. Réalisations et rappels attendent leurs lots. |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#237](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/237) | Backend | Créer l’entité et la table des catégories | Contrat et recette PostgreSQL de la phase 1. |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#238](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/238) | Backend | Développer les API de création, consultation, modification et suppression | Contrat et recette PostgreSQL de la phase 1. |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#239](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/239) | Backend | Associer les catégories aux habitudes | Contrat et recette PostgreSQL de la phase 1. |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#240](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/240) | Backend | Gérer les catégories utilisées par des habitudes | Contrat et recette PostgreSQL de la phase 1. |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#241](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/241) | Frontend | Créer l’écran des catégories | Gestion personnelle inspirée d’E13 |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#242](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/242) | Frontend | Ajouter le formulaire de création | Gestion personnelle inspirée d’E13 |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#243](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/243) | Frontend | Permettre la modification du nom et de la couleur | Partiel. Le nom et l’icône sont éditables. Le champ couleur reste à arbitrer. |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#244](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/244) | Frontend | Ajouter la suppression d’une catégorie | Gestion personnelle inspirée d’E13 |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#245](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/245) | Tests | Tester les opérations CRUD des catégories | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#236](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | [#246](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/246) | Tests | Tester l’association avec les habitudes | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#248](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/248) | Backend | Développer les critères de recherche | Contrat et recette PostgreSQL de la phase 1. |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#249](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/249) | Backend | Ajouter les filtres par catégorie et état | Contrat et recette PostgreSQL de la phase 1. |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#250](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/250) | Backend | Gérer le tri des résultats | Contrat et recette PostgreSQL de la phase 1. |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#251](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/251) | Frontend | Ajouter une barre de recherche | E04 – recherche, filtres, tri, pagination |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#252](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/252) | Frontend | Ajouter les filtres | E04 – recherche, filtres, tri, pagination |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#253](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/253) | Frontend | Ajouter les options de tri | E04 – recherche, filtres, tri, pagination |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#254](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/254) | Frontend | Afficher les résultats correspondants | E04 – recherche, filtres, tri, pagination |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#255](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/255) | Tests | Tester la recherche et les filtres | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#247](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | [#256](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/256) | Tests | Vérifier les résultats affichés | Widget avec debounce et preuve des paramètres envoyés |
| [#257](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | [#258](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/258) | Backend | Développer l’API de consultation détaillée | Contrat et recette PostgreSQL de la phase 1. |
| [#257](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | [#259](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/259) | Backend | Récupérer les informations de l’habitude et sa catégorie | Contrat et recette PostgreSQL de la phase 1. |
| [#257](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | [#260](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/260) | Frontend | Créer l’écran de détail | E06 – détail privé et cible réelle |
| [#257](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | [#261](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/261) | Frontend | Afficher la description, la fréquence et la date de début | E06 – détail privé et cible réelle |
| [#257](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | [#262](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/262) | Frontend | Ajouter les actions de modification et suppression | E06 – détail privé et cible réelle |
| [#257](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | [#263](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/263) | Tests | Tester la récupération du détail | Recette PostgreSQL phase 1 et contrats Flutter, selon la responsabilité de la tâche. |
| [#257](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | [#264](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/264) | Tests | Vérifier l’affichage des informations | Widget de détail et décodage de la représentation |

## Recette manuelle dans Android Studio

1. Ouvrir `mobile` dans Android Studio, sélectionner Flutter 3.38.1, Dart 3.10.0 et Java 21 pour Gradle. Démarrer un émulateur Android depuis **Device Manager**.
2. Démarrer le backend de recette avec la configuration locale Spring Boot et PostgreSQL. Pour une installation qui utilise déjà l’override local, lancer `docker compose -f docker-compose.yml -f compose.local.yaml up -d app`, puis vérifier le port effectif avec `docker compose -f docker-compose.yml -f compose.local.yaml port app 8080`. Vérifier Flyway jusqu’à V4 et consulter `/api-docs` sur le port affiché. Utiliser deux comptes de recette distincts.
3. Dans **Run > Edit Configurations**, choisir `lib/main.dart` et renseigner `--dart-define=API_BASE_URL=http://10.0.2.2:8081` dans les arguments supplémentaires si le port Windows est 8081. L’équivalent dans le terminal est `flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8081`.
4. Se connecter avec le compte A. Dans **Habitudes**, ouvrir **Gérer mes catégories**, consulter le commun et créer une catégorie personnelle. Créer **Boire de l’eau** avec un début choisi, une fréquence quotidienne et une cible de **2 L**. Vérifier la liste, le détail et la cible relue.
5. Rechercher le titre, filtrer par catégorie et modifier le titre ou la description. Tenter de supprimer la catégorie utilisée. Le message explique pourquoi elle doit être conservée.
6. Se déconnecter depuis **Profil**. Se connecter avec le compte B et vérifier que l’habitude et la catégorie de A sont absentes, que les catégories communes restent visibles et que **Notifications** s’ouvre.
7. Revenir au compte A. Vérifier que la modification a persisté. Supprimer l’habitude après confirmation, puis sa catégorie personnelle. Actualiser et vérifier leur disparition.

La recette automatisée Android se trouve dans [habits_recette_test.dart](../mobile/integration_test/habits_recette_test.dart). Elle prend l’URL et les identifiants de comptes de test via les paramètres de lancement. Les identifiants restent hors du dépôt. `screenshot_driver.dart` peut écrire les captures dans un dossier indiqué par `HABITFLOW_SCREENSHOTS` lorsqu’on active `RECETTE_CAPTURE`.

## Dépendances des autres lots

- Objectifs fournit la cible initiale en lecture dans cette phase. L’édition de cible relève de son lot.
- Réalisations, Rappels et Statistiques doivent publier leurs contrats avant les actions de suivi, l’archivage, le journal et le bilan. Le détail n’affiche aucun pourcentage fictif.
- Administration conserve les catégories communes de Fatima. La couleur de la tâche #243 reste en attente d’un contrat adapté entre données et UI.

## Validation locale

| Vérification | Résultat |
|---|---|
| Avant développement | **21 réussis, 0 échec, 0 ignoré** |
| Après développement | **35 réussis, 0 échec, 0 ignoré** |
| Nouvelles suites | 8 tests de modèle et de contrat, 6 tests de widgets |
| SDK | Flutter 3.38.1, Dart 3.10.0, Java 21.0.9 pour Gradle |
| Dépendances | `flutter pub get` réussi |
| Formatage | `dart format --output=none --set-exit-if-changed .` réussi |
| Analyse | `flutter analyze` sans diagnostic |
| Couverture | **85,85 %** des lignes du projet mobile, 1 632 sur 1 901. **92,27 %** sur les nouveaux modules et leurs composants partagés, 668 sur 724. |
| APK | Build debug réussi avec Java 21. Le fichier est produit dans `mobile/build/app/outputs/flutter-apk/app-debug.apk`. Pour le serveur de recette sur 8081, compiler ou lancer avec la valeur `API_BASE_URL` de la procédure manuelle. |

Le backend Spring Boot de phase 1 a été démarré avec une instance PostgreSQL 15 jetable liée à la boucle locale. Le serveur a exécuté V1 à V4 et publié les quatre nouvelles familles de chemins dans OpenAPI. La recette HTTP à deux comptes a vérifié le catalogue commun, la catégorie personnelle, l’habitude quotidienne avec cible réelle de 2 L, les filtres et la recherche, l’édition, le refus `409 CATEGORY_IN_USE`, l’isolement, la persistance après reconnexion et les deux suppressions `204`. Les endpoints Profil et Notifications ont répondu `200` sur le serveur de recette. Les tests Flutter de référence couvrent aussi le renouvellement de session, les écrans de compte et le compteur de notifications.

Lors de la livraison de la phase 2, l’APK d’instrumentation a été installé sur l’émulateur Android dédié. Les redémarrages du compositeur `SurfaceFlinger` ont interrompu les services Android avant la connexion au service Flutter. Sara a ensuite confirmé 17 scénarios réussis en recette Android réelle. Son retour et les compléments de preuve pour les PBI concernés figurent dans [le rapport de phase 2.1](HabitFlow_Phase2_1_Finition_UI_UX.md).

| PBI | Frontend livré dans le périmètre de la phase 2 | Dépendance restante |
|---|---|---|
| #194 | Complet. Consultation et états de liste. | Le journal E03 attend le suivi des réalisations et les agrégats. |
| #204 | Complet. Formulaire connecté, date, décimales et catégorie créée sur place. | — |
| #217 | Complet. Édition de titre, description et catégorie. | La cible se modifie via le lot Objectifs. |
| #227 | Complet pour l’interface et les suppressions disponibles. | La recette serveur interlots reste partielle pour Réalisations et Rappels. |
| #236 | Partiel vis-à-vis de #243. CRUD personnel et lecture commune conformes au contrat. | Le besoin de couleur reste à arbitrer. |
| #247 | Complet. Recherche temporisée, filtres, tri et pagination. | — |
| #257 | Complet pour les données du contrat. | Historique et progression suivent leurs lots. |
