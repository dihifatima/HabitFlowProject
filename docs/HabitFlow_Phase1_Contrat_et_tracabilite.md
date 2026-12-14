# HabitFlow — Phase 1 backend

## Contrat partagé Habitudes et Objectifs

Contrat préparé avant l’implémentation, sur la base de la coordination communiquée par Sara, du dossier S2 et des tâches [#205](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/205), [#208](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/208), [#230](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/230) et [#267 à #270](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/267). Les versions Flyway ont été contrôlées sur toutes les branches de `origin` et `classroom`. La migration retenue est `V4__add_habits_and_personal_categories.sql`, après V3.

| Donnée | Contrat |
|---|---|
| `habit.id` | UUID, clé primaire. PostgreSQL fournit une valeur par défaut et JPA peut générer l’UUID. |
| Propriétaire et catégorie | FK obligatoires `owner_id bigint` vers `public.client(id)` et `category_id bigint` vers `public.category(id)`. Le propriétaire est immuable et vient du principal Client authentifié. Le service vérifie la visibilité de la catégorie. La FK catégorie est restrictive. |
| Données de l’habitude | `title varchar(90)`, `description varchar(400)` facultatif, `unit varchar(16)`, `frequency` limitée à `DAILY` ou `WEEKLY`, `start_date date`, `archived_on date` nullable et horodatages techniques. L’unité, la fréquence et la date de début sont immuables. L’état est dérivé d’`archived_on`. |
| `habit_goal` | Table et entité uniques. `id uuid` en clé primaire, `habit_id uuid` obligatoire vers `habit(id)`, `target numeric(12,3)` strictement positive, `valid_from date` inclusif et `valid_until date` exclusif et nullable. Deux intervalles d’une même habitude ne peuvent pas se chevaucher. |
| Création | Habitudes écrit l’habitude et sa version initiale dans la même transaction. La cible commence à `startDate` avec une fin ouverte. Une première journée ou semaine ISO partielle utilise la cible entière selon RG04. Le dossier S2 ne fixe pas de limite par rapport à aujourd’hui pour créer une habitude. Une date de début future est donc acceptée et la cible commence à cette date. Les états publics sont `ACTIVE` et `ARCHIVED`. |
| Lecture | La représentation Habitudes expose `initialGoal`, la version dont la date de début correspond à celle de l’habitude. Elle peut être absente si le lot Objectifs retire cette version dans un flux ultérieur. Sa période figure dans le JSON. Les lectures de cible applicable à une autre période, de progression et d’historique relèvent des lots concernés. |
| Suppression | Habitudes verrouille la ligne du propriétaire et supprime les cibles liées et l’habitude dans la même transaction. La FK des cibles est restrictive. L’intégration future des réalisations et rappels doit organiser leur suppression selon S2 RG03 et sérialiser leurs écritures sous le même verrou de l’habitude. |
| Responsabilités | Sara met en place ce socle et la création atomique de la cible. Houda réutilise la même entité, table et repository pour ses versions de cible et ajoute les opérations de son lot. Réalisations et Rappels se raccordent au même UUID. L’archivage requiert ces intégrations et le jour local du client. |

Les nouvelles routes utilisent `/api/client/**` conformément au périmètre validé pour la phase 1. Cette décision adapte les préfixes illustrés par le cahier et S2 à la sécurité de la branche. Le tri par défaut est `title,asc`. Le client peut demander `title` ou `startDate`, avec `asc` ou `desc`, et les ex æquo sont départagés par UUID croissant. La pagination expose `items`, `page`, `size`, `totalElements` et `totalPages`. Le tableau de catégories personnelles et communes contient `id`, `name`, `icon` et `scope`.

## Relevé Azure Boards avant développement

Les sept fiches sont **New**. Leurs champs **Assigned To**, **Effort** et **Acceptance Criteria** sont vides. Chacune a zéro commentaire et zéro pièce jointe. Les 64 tâches enfants ont été ouvertes individuellement. Elles sont **To Do**, sans description distincte de leur titre, sans affectation ni estimation restante renseignée. La Feature parente [F3 #193](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/193) est affectée à Sara Harib. Le périmètre de Sara vient de la coordination communiquée pour la phase 1. Les fiches de F3 ne montrent pas de liens de dépendance directs entre PBI au-delà du rattachement à la Feature. Les dépendances ci-dessous sont fonctionnelles.

| PBI et titre Azure Boards | Sprint | Description fonctionnelle, reformulée |
|---|---|---|
| [#194 US 3.1 – Consultation des habitudes](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/194) | 1 | Consulter ses habitudes pour suivre ses activités. |
| [#204 US 3.2 – Création d’une habitude](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/204) | 2 | Créer une habitude pour organiser sa routine. |
| [#217 US 3.3 – Modification d’une habitude](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/217) | 1 | Modifier une habitude pour adapter ses informations. |
| [#227 US 3.4 – Suppression d’une habitude](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/227) | 1 | Supprimer une habitude pour gérer sa liste d’activités. |
| [#236 US 3.5 – Gestion des catégories](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/236) | 1 | Gérer ses catégories pour organiser ses habitudes. |
| [#247 US 3.6 – Recherche et filtrage des habitudes](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/247) | 1 | Rechercher et filtrer ses habitudes pour retrouver une activité. |
| [#257 US 3.7 – Consultation du détail d’une habitude](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/257) | 1 | Consulter le détail d’une habitude pour connaître ses informations. |

## Matrice de traçabilité avant développement

Les tests d’acceptation ci-dessous sont proposés à partir des tâches, du cahier et de S2. Ils ne proviennent pas du champ Acceptance Criteria d’Azure Boards.

| PBI | ID tâche | Exigence Azure Boards | État réel du code à `0d7986a` | Action nécessaire | Phase concernée | Test d’acceptation |
|---|---|---|---|---|---|---|
| #194 | [#195](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/195) | Développer l’API de récupération des habitudes | Absent | GET de la collection paginée | Backend | Une page valide renvoie 200 et les métadonnées. |
| #194 | [#196](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/196) | Récupérer les habitudes de l’utilisateur connecté | Absent | Contraindre la requête au principal Client | Backend | Deux clients ne voient chacun que leurs lignes. |
| #194 | [#197](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/197) | Retourner les informations et catégories associées | Absent | Inclure la catégorie et les champs de l’habitude | Backend | Le JSON renvoie les valeurs persistées. |
| #194 | [#198](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/198) | Créer l’écran de liste des habitudes | Absent | Brancher E04 sur la collection | Flutter | La liste se charge après connexion. |
| #194 | [#199](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/199) | Afficher le nom, la description et la fréquence | Absent | Rendre les champs de l’habitude | Flutter | Les valeurs correspondent au JSON reçu. |
| #194 | [#200](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/200) | Afficher les catégories associées | Absent | Afficher le libellé dans chaque carte | Flutter | La catégorie correspond au rattachement persistant. |
| #194 | [#201](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/201) | Gérer l’affichage d’une liste vide | Absent | Afficher l’état vide | Flutter | Une page vide montre un état dédié. |
| #194 | [#202](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/202) | Tester la récupération des habitudes | Absent | Ajouter une recette REST avec PostgreSQL | Backend | Comparer liste remplie, liste vide et isolation. |
| #194 | [#203](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/203) | Tester leur affichage sur mobile | Absent | Ajouter un test widget E04 | Flutter | La liste affiche les champs transmis par l’API. |
| #204 | [#205](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/205) | Créer l’entité et la table des habitudes | Absent | Créer Habit et le schéma incrémental | Backend | Flyway crée la table sur PostgreSQL. |
| #204 | [#206](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/206) | Développer l’API de création | Absent | Créer Habit et HabitGoal ensemble | Backend | 201, relecture en base et annulation en cas d’échec. |
| #204 | [#207](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/207) | Définir les règles de validation | Absent | Appliquer les contraintes S2 et Bean Validation | Backend | Une requête invalide donne 400 et ne persiste rien. |
| #204 | [#208](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/208) | Associer l’habitude à son utilisateur et à sa catégorie | Absent | Rattacher le principal Client et une catégorie visible | Backend | Le propriétaire vient du JWT et la catégorie étrangère donne 404. |
| #204 | [#209](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/209) | Créer le formulaire d’ajout | Absent | Brancher E05 sur le POST | Flutter | Une saisie valide ouvre la ressource créée. |
| #204 | [#210](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/210) | Ajouter les champs nom et description | Absent | Lier titre et description au DTO | Flutter | Le formulaire transmet le titre et la description facultative. |
| #204 | [#211](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/211) | Ajouter le choix de catégorie | Absent | Charger les catégories visibles | Flutter | Le sélecteur affiche le commun et le personnel du compte. |
| #204 | [#212](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/212) | Ajouter la sélection de fréquence | Absent | Choix quotidien ou hebdomadaire | Flutter | Le DTO transmet DAILY ou WEEKLY. |
| #204 | [#213](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/213) | Ajouter la date de début | Absent | Ajouter le calendrier requis par S2 | Flutter | Le DTO transmet une date civile. |
| #204 | [#214](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/214) | Afficher les messages de validation | Absent | Afficher les erreurs reçues | Flutter | Le formulaire reste éditable et montre le retour de validation. |
| #204 | [#215](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/215) | Tester la création avec des données valides et invalides | Absent | Tester succès, données invalides et transaction | Backend | Le client relit la cible créée et les écritures échouées sont annulées. |
| #204 | [#216](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/216) | Tester le parcours complet d’ajout | Absent | Vérifier le parcours mobile/API | Flutter | L’habitude réapparaît après actualisation. |
| #217 | [#218](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/218) | Développer l’API de modification | Absent | Exposer le PUT privé | Backend | 200 et valeurs mises à jour pour le titulaire. |
| #217 | [#219](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/219) | Vérifier l’appartenance de l’habitude à l’utilisateur | Absent | Charger par propriétaire et ID | Backend | Une modification étrangère renvoie 404. |
| #217 | [#220](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/220) | Mettre à jour les informations | Absent | Modifier titre, description et catégorie autorisée | Backend | Les champs immuables sont protégés. |
| #217 | [#221](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/221) | Ajouter l’écran de modification | Absent | Relier E06 au formulaire | Flutter | L’action ouvre une édition de la bonne habitude. |
| #217 | [#222](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/222) | Préremplir les informations | Absent | Lire le détail réel | Flutter | Les champs reflètent l’état persistant. |
| #217 | [#223](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/223) | Permettre la modification des champs | Absent | Limiter l’édition aux champs du PUT | Flutter | Unité, début et fréquence sont affichables sans édition. |
| #217 | [#224](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/224) | Actualiser la liste après modification | Absent | Invalider la liste et le détail | Flutter | La liste reflète la modification en revenant. |
| #217 | [#225](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/225) | Tester la modification des informations | Absent | Ajouter recette REST des champs et droits | Backend | 200 pour le titulaire, 404 pour autrui et 400 pour une mutation interdite. |
| #217 | [#226](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/226) | Tester le parcours de modification | Absent | Ajouter test de navigation et actualisation | Flutter | Le parcours sauvegarde et relit les valeurs. |
| #227 | [#228](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/228) | Développer l’API de suppression | Absent | Exposer le DELETE privé | Backend | 204 sans corps, puis 404 à la relecture. |
| #227 | [#229](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/229) | Vérifier les droits de suppression | Absent | Filtrer par propriétaire en transaction | Backend | La ligne demeure après un DELETE étranger. |
| #227 | [#230](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/230) | Gérer les données de suivi associées | Absent | Supprimer les versions de cible en transaction et documenter les futurs enfants | Backend / interlots | Aucune cible orpheline. Les autres enfants seront vérifiés avec leurs lots. |
| #227 | [#231](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/231) | Ajouter l’action de suppression | Absent | Brancher E06 sur le DELETE | Flutter | L’action vise l’ID de l’habitude ouverte. |
| #227 | [#232](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/232) | Afficher une confirmation | Absent | Afficher une confirmation avant la requête | Flutter | Annuler ne déclenche aucune requête. |
| #227 | [#233](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/233) | Actualiser la liste après suppression | Absent | Revenir à la liste et l’invalider | Flutter | La ligne supprimée disparaît après relecture. |
| #227 | [#234](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/234) | Tester la suppression | Absent | Tester DELETE et persistance | Backend | L’habitude et sa cible liée ont disparu. |
| #227 | [#235](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/235) | Vérifier le traitement des données associées | Absent | Tester la cible et étendre la recette avec les autres lots | Backend / interlots | Vérifier les FK et l’atomicité des suppressions. |
| #236 | [#237](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/237) | Créer l’entité et la table des catégories | Partiel, périmètre commun ou règle préparée par Fatima | Étendre Category avec owner_id et unicité par périmètre | Backend | Les quatre entrées de V3 restent communes après migration. |
| #236 | [#238](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/238) | Développer les API de création, consultation, modification et suppression | Partiel, périmètre commun ou règle préparée par Fatima | Réutiliser le catalogue commun et ajouter les routes personnelles | Backend | Les CRUD et permissions communes restent valides, les mutations personnelles sont isolées. |
| #236 | [#239](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/239) | Associer les catégories aux habitudes | Absent | Ajouter la FK restrictive et la validation de visibilité | Backend | Une catégorie étrangère ne peut être affectée. |
| #236 | [#240](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/240) | Gérer les catégories utilisées par des habitudes | Partiel, périmètre commun ou règle préparée par Fatima | Activer CATEGORY_IN_USE et traduire la violation FK | Backend | Une référence empêche la suppression avec 409. |
| #236 | [#241](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/241) | Créer l’écran des catégories | Absent | Définir l’écran personnel avec les maquettes | Flutter | Les catégories visibles sont identifiées par périmètre. |
| #236 | [#242](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/242) | Ajouter le formulaire de création | Absent | Brancher la création personnelle | Flutter | La catégorie apparaît dans la liste au retour du POST. |
| #236 | [#243](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/243) | Permettre la modification du nom et de la couleur | Absent | Éditer le nom via l’API. Documenter le besoin couleur pour la phase Flutter | Flutter / à arbitrer | Vérifier le nom. Le besoin couleur reste distinct du champ icon. |
| #236 | [#244](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/244) | Ajouter la suppression d’une catégorie | Absent | Brancher le DELETE personnel et le conflit | Flutter | 204 ou explication du 409 suivant la référence. |
| #236 | [#245](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/245) | Tester les opérations CRUD des catégories | Partiel, périmètre commun ou règle préparée par Fatima | Couvrir CRUD, visibilité et doublons | Backend | Double nom refusé dans le même périmètre et autorisé entre périmètres. |
| #236 | [#246](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/246) | Tester l’association avec les habitudes | Absent | Couvrir FK et suppression protégée sur PostgreSQL | Backend | 409 tant que la catégorie est référencée. |
| #247 | [#248](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/248) | Développer les critères de recherche | Absent | Rechercher une sous-chaîne du titre sans casse | Backend | Des casses différentes donnent les mêmes correspondances. |
| #247 | [#249](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/249) | Ajouter les filtres par catégorie et état | Absent | Cumuler filtres, texte et propriétaire | Backend | La réponse respecte tous les filtres simultanément. |
| #247 | [#250](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/250) | Gérer le tri des résultats | Absent | Autoriser titre/date avec un départage UUID | Backend | Aucun doublon ou saut entre deux pages à valeur de tri égale. |
| #247 | [#251](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/251) | Ajouter une barre de recherche | Absent | Transmettre q au backend | Flutter | Une saisie actualise la première page. |
| #247 | [#252](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/252) | Ajouter les filtres | Absent | Transmettre la catégorie et l’état | Flutter | Chaque combinaison se reflète dans la requête. |
| #247 | [#253](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/253) | Ajouter les options de tri | Absent | Exposer les tris de l’API | Flutter | La sélection produit une requête valide. |
| #247 | [#254](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/254) | Afficher les résultats correspondants | Absent | Gérer page et état vide dans E04 | Flutter | Les résultats reçus remplacent l’ancienne recherche. |
| #247 | [#255](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/255) | Tester la recherche et les filtres | Absent | Recette pagination, filtres et tri | Backend | Tester résultats cumulés et page vide. |
| #247 | [#256](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/256) | Vérifier les résultats affichés | Absent | Tester les états et résultats du widget | Flutter | Les résultats affichés sont ceux de la dernière requête. |
| #257 | [#258](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/258) | Développer l’API de consultation détaillée | Absent | Exposer le GET privé par UUID | Backend | 200 pour le titulaire et 404 pour un autre client. |
| #257 | [#259](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/259) | Récupérer les informations de l’habitude et sa catégorie | Absent | Inclure les champs, catégorie et cible initiale réelle | Backend | Le JSON correspond aux écritures de la base. |
| #257 | [#260](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/260) | Créer l’écran de détail | Absent | Brancher E06 sur le GET | Flutter | Le bon détail s’ouvre depuis E04. |
| #257 | [#261](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/261) | Afficher la description, la fréquence et la date de début | Absent | Rendre les champs de la réponse | Flutter | L’affichage respecte les valeurs de l’API. |
| #257 | [#262](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/262) | Ajouter les actions de modification et suppression | Absent | Raccorder édition et confirmation | Flutter | Les actions visent la ressource affichée. |
| #257 | [#263](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/263) | Tester la récupération du détail | Absent | Couvrir contrat du détail et isolation | Backend | Tester la représentation et la réponse 404. |
| #257 | [#264](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/264) | Vérifier l’affichage des informations | Absent | Ajouter le test widget E06 | Flutter | Les champs existants s’affichent sans progression fictive. |

Pour #237, V3 et `Category.java` existent. Pour #238 et #245, les routes communes et leurs tests sont déjà présents. Pour #240, `CategoryInUseException` et son test HTTP existent, tandis que la vérification dans `CategoryServiceImpl.delete` est commentée. L’inventaire des autres migrations, du routeur Flutter et des tests ne montre aucun parcours Habitudes ou Catégories personnelles dans la baseline.

## Écarts entre les quatre références

- **#194, #247, #257.** Azure demande liste, filtres, tri et détail. Le cahier p. 7 et S2 p. 6 et 28–29 précisent la pagination, les filtres cumulés et la confidentialité. Figma E04/E06 montrent ces parcours. La progression, la réalisation et les rappels visibles sur E06 dépendent de leurs lots.
- **#204.** La tâche [#213](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/213) et S2 p. 12 et 23 exigent une date de début. La maquette Figma E05 n’affiche pas ce champ dans le cadre consulté. Le contrat backend le rend obligatoire. S2 SQ02, p. 17, ajoute la cible initiale atomique.
- **#217 et #227.** Les tâches demandent le contrôle de propriété et le traitement des données liées. S2 RG03 précise les champs immuables et distingue suppression définitive et archivage. Le backend de phase 1 traite les cibles existantes. Les réalisations et rappels et la recette complète de cascade restent interlots.
- **#236.** Azure [#243](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/243) mentionne le nom et la couleur. Le contrat de phase 1 prescrit le nom, l’icône et le périmètre, et S2 p. 12 ne définit aucun attribut couleur. La couleur reste à arbitrer pour l’UI, sans assimilation à l’icône. E13 est une interface admin pour le commun et les cadres personnels E15/E21 cités dans S2 sont absents du Figma fourni.
- **Identifiants, chemins et longueurs.** S2 propose des UUID et `/api/v1`. La branche utilise des identifiants numériques pour Client et Category et protège `/api/client/**`. Le contrat de phase 1 conserve les références numériques existantes et réserve l’UUID à Habit et à HabitGoal. La longueur de catégorie de 100 caractères vient de V3 et du complément opérationnel de phase 1, tandis que S2 décrit 50.
- **Réalisations.** [#300](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/300) demande d’empêcher les doublons selon les règles de fréquence, sans préciser la règle. S2 RG05 autorise plusieurs saisies par jour et rend le rejeu de la même clé idempotent. Le lot Réalisations doit confirmer cette interprétation avant son implémentation.

Références visuelles consultées en phase 0. [E03](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-85), [E04](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-115), [E05](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-149), [E06](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-180), [E13](https://www.figma.com/design/cOih0hUzutXd3MyxtgmMgU?node-id=2-413). Les pages citées utilisent la pagination physique des PDF [Cahier des charges](HabitFlow_Cahier_des_charges_Flutter.pdf) et [Conception S2](HabitFlow_Dossier_Conception_S2.pdf).

## Dépendances et DevOps

| Fiches consultées | Conséquence |
|---|---|
| [#266](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/266), [#277](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/277), [#286](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/286) | #267 à #270 portent la table, l’API, le rattachement et la validation d’objectif. #278 à #280 et #287 à #289 portent lecture, progression et droits de mutation. Le contrat partagé ci-dessus couvre la cible d’initialisation. |
| [#296](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/296), [#308](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/308) | #297 à #300 et #309 à #311 décrivent les réalisations, leur rattachement et la mise à jour du suivi. Les règles S2 de date civile, de rejeu et de verrou rendent nécessaire une coordination pour l’archivage et le détail enrichi. |
| Statistiques, Rappels, Badges et Administration | S2 RG06–RG11 les rattache aux cibles et réalisations, à l’arrêt des rappels lors d’un archivage ou à l’attribution par compte. L’administration conserve le catalogue commun, les routes existantes et son périmètre. |
| [#154](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/154) | #155–#162 demandent compilation, tests Spring/Flutter, rapports et déclencheurs Azure. Le dépôt contient déjà ces déclencheurs et exécute les deux suites. La publication Flutter manque. #163 demande la preuve d’exécution. |
| [#164](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/164) | #165–#172 demandent analyse Spring et Dart, couverture, rapport et intégration pipeline. Le YAML fait déjà SonarCloud, JaCoCo et analyse Flutter. Le Quality Gate bloquant et la publication LCOV restent à démontrer. |
| [#173](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/173) | #174–#183 demandent artefact Spring, image Docker, déploiement de l’API, APK, étapes de livraison, variables et vérification du déploiement. Le JAR et l’APK sont configurés et le Dockerfile est présent. La publication GHCR, les scripts et vérifications staging relèvent de la future phase CD de Sara. |
| [#184](https://dev.azure.com/FatimaDihi/HabitFlowProject/_workitems/edit/184) | #185–#192 couvrent la supervision, les logs et le traitement des erreurs. La branche publie la santé Actuator. Dashboard et collecte relèvent du travail local de Fatima, à intégrer par son lot. |

Les quatre PBI DevOps ont été consultés en lecture seule. Leurs champs Acceptance Criteria sont vides. Les détails GHCR et staging proviennent du cahier et des décisions d’équipe, en complément des tâches Azure.


## Contrat HTTP livré

La spécification Springdoc est servie par `GET /api-docs` et Swagger par `/swagger-ui.html`. Les nouvelles routes exigent un Bearer d’accès et un compte `CLIENT` actif. Les comptes bloqués, archivés ou désactivés reçoivent `403` sur ces routes, y compris avec un jeton émis avant le changement de statut.

| Méthode et route | Entrée | Réponse de succès |
|---|---|---|
| `GET /api/client/habits` | `q`, `categoryId`, `state`, `page`, `size`, `sort`, tous facultatifs. | `200` et objet de page. Taille par défaut 20, minimum 1 et maximum 100. |
| `POST /api/client/habits` | `title`, `description` facultative, `categoryId`, `unit`, `frequency`, `startDate`, `initialTarget`. | `201` et détail avec la cible initiale persistée. |
| `GET /api/client/habits/{habitId}` | UUID de l’habitude du client. | `200` et détail. |
| `PUT /api/client/habits/{habitId}` | `title`, `description` facultative, `categoryId`. | `200` et représentation mise à jour. |
| `DELETE /api/client/habits/{habitId}` | UUID de l’habitude du client. | `204` sans corps. |
| `GET /api/client/categories` | Aucun paramètre. | `200` et tableau des catégories visibles. |
| `POST /api/client/categories` | `name` non blanc de 100 caractères au plus, `icon` facultative de 50 caractères au plus. | `201` et catégorie personnelle. |
| `PUT /api/client/categories/{id}` | ID numérique et mêmes champs que la création. | `200` et catégorie personnelle modifiée. |
| `DELETE /api/client/categories/{id}` | ID numérique de la catégorie personnelle. | `204` sans corps. |

En cas d’erreur, `400` renvoie `validationErrors`, `401` signale une session absente ou invalide, `403` un refus de rôle ou de statut, `404` une ressource absente ou hors périmètre et `409` les conflits de catégorie. Les erreurs métier utilisent `error` et `message`. Les codes utiles au mobile sont `HABIT_NOT_FOUND`, `CATEGORY_NOT_FOUND`, `CATEGORY_ALREADY_EXISTS` et `CATEGORY_IN_USE`. Les routes communes et administratives conservent leurs formes de réponse existantes, y compris le `DELETE` admin qui renvoie `200` avec un message.

### Exemples de la recette PostgreSQL isolée

Corps envoyé par le test HTTP de création.

```json
{
  "title": "Lire",
  "description": null,
  "categoryId": 2,
  "unit": "pages",
  "frequency": "DAILY",
  "startDate": "2026-11-20",
  "initialTarget": 20
}
```

Réponse `201` capturée, puis retrouvée à l’identique par la lecture du détail.

```json
{
  "id": "f24f0277-1a2d-4007-9695-938159851363",
  "title": "Lire",
  "description": null,
  "category": {
    "id": 2,
    "name": "Lecture",
    "icon": "book",
    "scope": "COMMON"
  },
  "unit": "pages",
  "frequency": "DAILY",
  "startDate": "2026-11-20",
  "archivedOn": null,
  "state": "ACTIVE",
  "createdAt": "2026-12-13T15:05:40.380446",
  "updatedAt": "2026-12-13T15:05:40.380446",
  "initialGoal": {
    "id": "b561ec21-fca4-4aba-8194-61aef3145761",
    "target": 20,
    "validFrom": "2026-11-20",
    "validUntil": null
  }
}
```

Entrée personnelle observée dans la réponse de `GET /api/client/categories`. Le même tableau contenait les quatre catégories communes issues de V3.

```json
{
  "id": 10,
  "name": "Lecture",
  "icon": null,
  "scope": "PERSONAL"
}
```

Forme de la réponse lorsque la liste est vide.

```json
{"items":[],"page":0,"size":20,"totalElements":0,"totalPages":0}
```

## Matrice de livraison backend

| PBI | Tâches backend et tests | État backend | Preuve | Hors phase 1 |
|---|---|---|---|---|
| #194 | #195 à #197, #202 | COMPLET | Page privée, liste vide et informations de catégorie testées sur PostgreSQL. | #198 à #201 et #203, Flutter. |
| #204 | #205 à #208, #215 | COMPLET | Création HTTP 201, preuve SQL du propriétaire et de la cible, rejet de DTO invalide et rollback sur contrainte PostgreSQL. | #209 à #214 et #216, Flutter. |
| #217 | #218 à #220, #225 | COMPLET | Mise à jour et protection du propriétaire, de l’unité, de la fréquence et de la date de début. | #221 à #224 et #226, Flutter. |
| #227 | #228 à #230, #234, #235 | PARTIEL | Suppression 204 réservée au propriétaire, suppression de l’habitude et de toutes ses versions de cible dans la même transaction. | Recette des réalisations et rappels lorsque leurs tables existeront, et #231 à #233 en Flutter. |
| #236 | #237 à #240, #245 à #246 | COMPLET pour le contrat backend validé | CRUD personnel, catalogue historique, absence de fuite, conflit de nom concurrent et protection d’une catégorie utilisée. | #241 à #244, dont la couleur de #243 à arbitrer. |
| #247 | #248 à #250, #255 | COMPLET | Recherche insensible à la casse, caractères recherchés littéralement, filtres cumulés et tri stable à travers les pages. | #251 à #254 et #256, Flutter. |
| #257 | #258 à #259, #263 | COMPLET pour le contrat backend validé | Détail privé relu depuis PostgreSQL, avec la catégorie et la cible initiale. | #260 à #262 et #264, Flutter. Progression et historique interlots. |

Les preuves exécutables se trouvent dans [HabitsPostgresTest](../backend/src/test/java/org/emsi/HabitFlowProject/integration/HabitsPostgresTest.java), [HabitRequestValidationTest](../backend/src/test/java/org/emsi/HabitFlowProject/dto/HabitRequestValidationTest.java), [HabitServiceImplTest](../backend/src/test/java/org/emsi/HabitFlowProject/impl/HabitServiceImplTest.java) et [PersonalCategoryServiceTest](../backend/src/test/java/org/emsi/HabitFlowProject/impl/PersonalCategoryServiceTest.java). Les UUID et IDs d’exemple proviennent d’une base éphémère, destinée uniquement à cette recette.

## Exécution des tests et prérequis

Sous Java 21, depuis `backend`, `.\mvnw.cmd test` exécute Surefire, y compris `HabitsPostgresTest`. `.\mvnw.cmd clean verify` exécute le même ensemble et construit le rapport JaCoCo. Les tests PostgreSQL nécessitent un moteur Docker accessible et démarrent leur propre conteneur PostgreSQL 15. La recette crée deux bases isolées pour vérifier les migrations à partir de zéro et à partir de V3. Initialiser `btree_gist` dans la base cible si le compte Flyway ne dispose pas du droit de création des extensions.

Le pipeline Azure existant appelle `clean verify` et publie les XML Surefire. Aucun changement du pipeline n’est nécessaire pour que Maven découvre les suites nommées `*Test`. L’exécution Azure de cette contribution reste à vérifier après publication approuvée de la branche.


## Résultats de validation

| Exécution | Cas recensés | Réussis | Échecs | Erreurs | Ignorés |
|---|---:|---:|---:|---:|---:|
| Référence `0d7986a`, `mvnw.cmd test` | 319 | 316 | 0 | 0 | 3 |
| Phase 1, `mvnw.cmd test` | 351 | 348 | 0 | 0 | 3 |
| Phase 1, `mvnw.cmd clean verify` | 351 | 348 | 0 | 0 | 3 |
| Suite `HabitsPostgresTest` | 19 | 19 | 0 | 0 | 0 |

Les trois tests déjà désactivés sont `login_malformedJson_shouldBeABadRequest`, `refresh_expiredJwt_shouldBeTranslatedToABusinessException` et `illegalArgument_shouldBeABadRequest`. La suite finale ajoute 13 tests unitaires et 19 tests intégrés. Le JAR et les rapports Surefire et JaCoCo sont produits dans `backend/target`. JaCoCo relève 91,15 % des lignes (1 216 sur 1 334), 63,69 % des instructions et 24,69 % des branches sur l’ensemble du backend. `HabitServiceImpl` couvre 48 lignes sur 48 et `CategoryServiceImpl` 63 sur 67.

Le test HTTP sur PostgreSQL 15.20 vérifie le `201` de création, la présence du propriétaire et de la cible en base et la relecture du JSON. Les autres tests démontrent le rollback si PostgreSQL rejette la cible, le `404` pour les accès croisés, le `403` avec des jetons émis avant blocage, archivage ou désactivation, et le `409 CATEGORY_IN_USE` dans les deux périmètres. La montée V3 vers V4 conserve les quatre catégories historiques et leurs identifiants.

## Inventaire des fichiers

### Créés

- [HabitCreateRequest.java](../backend/src/main/java/org/emsi/HabitFlowProject/controller/dto/HabitCreateRequest.java)
- [HabitPageResponse.java](../backend/src/main/java/org/emsi/HabitFlowProject/controller/dto/HabitPageResponse.java)
- [HabitResponse.java](../backend/src/main/java/org/emsi/HabitFlowProject/controller/dto/HabitResponse.java)
- [HabitUpdateRequest.java](../backend/src/main/java/org/emsi/HabitFlowProject/controller/dto/HabitUpdateRequest.java)
- [VisibleCategoryResponse.java](../backend/src/main/java/org/emsi/HabitFlowProject/controller/dto/VisibleCategoryResponse.java)
- [ClientCategoryController.java](../backend/src/main/java/org/emsi/HabitFlowProject/controller/facade/ClientCategoryController.java)
- [HabitController.java](../backend/src/main/java/org/emsi/HabitFlowProject/controller/facade/HabitController.java)
- [Habit.java](../backend/src/main/java/org/emsi/HabitFlowProject/entity/Habit.java)
- [HabitGoal.java](../backend/src/main/java/org/emsi/HabitFlowProject/entity/HabitGoal.java)
- [HabitFrequency.java](../backend/src/main/java/org/emsi/HabitFlowProject/enumeration/HabitFrequency.java)
- [HabitState.java](../backend/src/main/java/org/emsi/HabitFlowProject/enumeration/HabitState.java)
- [HabitNotFoundException.java](../backend/src/main/java/org/emsi/HabitFlowProject/exception/HabitNotFoundException.java)
- [HabitInputExceptionHandler.java](../backend/src/main/java/org/emsi/HabitFlowProject/handller/HabitInputExceptionHandler.java)
- [HabitGoalRepo.java](../backend/src/main/java/org/emsi/HabitFlowProject/repo/HabitGoalRepo.java)
- [HabitRepo.java](../backend/src/main/java/org/emsi/HabitFlowProject/repo/HabitRepo.java)
- [HabitService.java](../backend/src/main/java/org/emsi/HabitFlowProject/service/facade/HabitService.java)
- [HabitServiceImpl.java](../backend/src/main/java/org/emsi/HabitFlowProject/service/impl/HabitServiceImpl.java)
- [V4__add_habits_and_personal_categories.sql](../backend/src/main/resources/db/migration/V4__add_habits_and_personal_categories.sql)
- [HabitRequestValidationTest.java](../backend/src/test/java/org/emsi/HabitFlowProject/dto/HabitRequestValidationTest.java)
- [HabitServiceImplTest.java](../backend/src/test/java/org/emsi/HabitFlowProject/impl/HabitServiceImplTest.java)
- [PersonalCategoryServiceTest.java](../backend/src/test/java/org/emsi/HabitFlowProject/impl/PersonalCategoryServiceTest.java)
- [HabitsPostgresTest.java](../backend/src/test/java/org/emsi/HabitFlowProject/integration/HabitsPostgresTest.java)
- [HabitFlow_Phase1_Contrat_et_tracabilite.md](HabitFlow_Phase1_Contrat_et_tracabilite.md)

### Modifiés

- [pom.xml](../backend/pom.xml)
- [Category.java](../backend/src/main/java/org/emsi/HabitFlowProject/entity/Category.java)
- [GlobalExceptionHandler.java](../backend/src/main/java/org/emsi/HabitFlowProject/handller/GlobalExceptionHandler.java)
- [CategoryRepo.java](../backend/src/main/java/org/emsi/HabitFlowProject/repo/CategoryRepo.java)
- [SecurityConfig.java](../backend/src/main/java/org/emsi/HabitFlowProject/security/SecurityConfig.java)
- [CategoryService.java](../backend/src/main/java/org/emsi/HabitFlowProject/service/facade/CategoryService.java)
- [CategoryServiceImpl.java](../backend/src/main/java/org/emsi/HabitFlowProject/service/impl/CategoryServiceImpl.java)
- [CategoryServiceImplTest.java](../backend/src/test/java/org/emsi/HabitFlowProject/impl/CategoryServiceImplTest.java)
