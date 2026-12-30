# Documentation technique — AgenceVoyage

## Accès rapide pour tester l’application

Après avoir créé la base avec `schema.sql` et importé les données de démonstration de `seed.sql`, connectez-vous avec l’un de ces comptes :

| Rôle | Nom d’utilisateur | Mot de passe |
| --- | --- | --- |
| Administrateur | `admin` | `admin123` |
| Agent | `agent1` | `agent123` |

## 1. Présentation et objectifs

**AgenceVoyage** est une application de bureau JavaFX destinée à la gestion des opérations courantes d’une agence de voyages. Elle centralise les fiches clients, les voyages proposés, les réservations et leurs paiements. Un tableau de bord présente des indicateurs de suivi ; des outils de statistiques et de gestion des comptes agents sont réservés aux administrateurs.

Le dépôt contient le code d’une application Java exécutée localement, une interface décrite en FXML et un accès direct à une base MySQL. Il ne contient pas de service Web ni d’interface destinée aux voyageurs eux-mêmes : les écrans sont conçus pour des utilisateurs professionnels de l’agence.

### Problématique

Les informations relatives aux clients, aux voyages, aux réservations et aux règlements doivent rester cohérentes entre elles. Le logiciel vise à regrouper ces données, à contrôler les opérations sensibles — par exemple la disponibilité des places — et à fournir un historique exploitable par les agents et les administrateurs.

## 2. Fonctionnalités constatées dans le code

| Domaine | État | Éléments présents |
| --- | --- | --- |
| Authentification | Implémentée | Vérification du compte et du mot de passe, refus des comptes désactivés, session en mémoire. |
| Clients | Implémentée | Création, consultation, recherche, modification, suppression et historique des réservations. |
| Voyages | Implémentée | Consultation et recherche ; création, modification et suppression par un administrateur ; gestion du statut, des dates, du prix et de la capacité. |
| Réservations | Implémentée | Création, recherche, modification, consultation détaillée et annulation logique. La disponibilité est contrôlée avant confirmation. |
| Paiements et factures | Implémentée | Historique et enregistrement de paiements partiels, modes de paiement définis, calcul du solde et génération d’une facture PDF. |
| Tableau de bord | Implémentée | Nombre de clients, réservations confirmées et voyages actifs, réservations récentes et prochains voyages. |
| Statistiques | Implémentée, accès administrateur | Filtrage par période, synthèse, ventes par destination et évolution mensuelle ; export CSV et PDF. |
| Comptes agents | Implémentée, accès administrateur | Création, recherche, modification du nom d’utilisateur et du mot de passe, activation/désactivation. |

Le terme « implémentée » désigne ici la présence d’un parcours dans les vues, contrôleurs et services, et non une garantie de déploiement en production. Le projet ne fournit pas de suite de tests automatisés dans `src/test`. Aucun élément du dépôt n’identifie une fonctionnalité comme planifiée : les perspectives de la section 11 sont donc des recommandations, pas une feuille de route existante.

## 3. Technologies et dépendances

Les versions ci-dessous proviennent de `pom.xml`, et non d’une hypothèse de départ.

| Technologie | Version déclarée | Rôle dans le projet |
| --- | --- | --- |
| Java | 21 (`maven.compiler.release`) | Langage et version cible de compilation. |
| Maven | Projet Maven | Gestion des dépendances, compilation et lancement via le plugin JavaFX. |
| JavaFX Controls | 21.0.5 | Composants d’interface : formulaires, tableaux, boutons et graphiques. |
| JavaFX FXML | 21.0.5 | Chargement des interfaces déclarées en FXML et association aux contrôleurs. |
| MySQL Connector/J | 8.4.0 | Pilote JDBC, déclaré avec la portée `runtime`. |
| Apache PDFBox | 3.0.3 | Génération des factures et rapports PDF. |
| Favre BCrypt | 0.10.2 | Hachage et vérification des mots de passe. |
| Maven Compiler Plugin | 3.13.0 | Compilation Java. |
| JavaFX Maven Plugin | 0.0.8 | Lancement de la classe `com.agency.Main` avec Maven. |

Le code utilise également les API Java intégrées, notamment JDBC (`java.sql`), les dates (`java.time`) et les nombres décimaux (`BigDecimal`). Aucun framework de persistance ORM n’est déclaré : l’accès aux données est écrit en SQL/JDBC.

## 4. Architecture logicielle

Le projet met effectivement en œuvre une architecture en couches, avec une présentation JavaFX inspirée du modèle MVC :

- **Vues** : fichiers FXML sous `src/main/resources/com/agency/view/`.
- **Contrôleurs** : classes JavaFX associées via `fx:controller`; elles lisent les saisies, déclenchent les actions et actualisent l’interface.
- **Modèles** : objets représentant les données métier, par exemple `Client`, `Voyage` et `Reservation`.
- **Services** : règles métier, validations, contrôles de session et interprétation des résultats de persistance.
- **DAO** (*Data Access Object*) : requêtes SQL et conversion des résultats JDBC en modèles.
- **Configuration** : `DatabaseConnection` fournit les connexions JDBC.

```mermaid
flowchart LR
    U[Utilisateur]
    V[Vue JavaFX<br/>FXML]
    C[Contrôleur<br/>controller]
    S[Service métier<br/>service]
    M[Modèles<br/>model]
    D[DAO<br/>SQL / JDBC]
    DB[(Base MySQL)]
    CFG[DatabaseConnection<br/>configuration JDBC]

    U --> V
    V <--> C
    C --> S
    S <--> M
    S --> D
    D <--> DB
    CFG --> D
    D --> M
    M --> C
    C --> V
```

### Exemple de séparation des responsabilités

Lors de la création d’une réservation, `ReservationFormController` collecte le client, le voyage et le nombre de places, puis appelle `ReservationService.createReservation`. Le service vérifie la session, les identifiants et le nombre de places. `ReservationDAO.create` ouvre une transaction, verrouille le voyage avec `SELECT ... FOR UPDATE`, vérifie qu’il est actif et que les places sont disponibles, calcule les montants, enregistre la réservation et valide la transaction. Le service transforme les résultats métier en messages compréhensibles par l’interface.

Les DAO utilisent des requêtes préparées pour les valeurs variables et ferment les ressources JDBC avec des blocs `try`/`finally` ou *try-with-resources*. Les exceptions `BusinessException`, `ValidationException` et `DataAccessException` séparent les erreurs métier, de validation et d’accès aux données.

Les opérations de chargement et d’écriture de plusieurs contrôleurs sont exécutées via `javafx.concurrent.Task`, sur des threads dédiés, afin de ne pas bloquer la boucle d’interface JavaFX pendant les accès réseau ou SQL.

## 5. Organisation des packages et des classes

Les sources Java résident dans `src/main/java/com/agency/`.

| Package | Classes | Responsabilité constatée |
| --- | --- | --- |
| `com.agency` | `Main` | Point d’entrée JavaFX ; charge l’écran de connexion et configure la fenêtre. |
| `com.agency.config` | `DatabaseConnection` | Chargement des propriétés JDBC et création des connexions MySQL. |
| `com.agency.controller.auth` | `LoginController` | Saisie des identifiants, lancement asynchrone de la connexion et ouverture du tableau de bord. |
| `com.agency.controller.client` | `ClientController`, `ClientFormController`, `ClientHistoryController` | Liste/recherche, formulaire client et historique des réservations d’un client. |
| `com.agency.controller.dashboard` | `DashboardController`, `HomeController` | Navigation principale, affichage du rôle et synthèse du tableau de bord. |
| `com.agency.controller.reservation` | `ReservationController`, `ReservationFormController`, `ReservationDetailsController`, `PaymentFormController` | Liste et formulaires de réservation, détail, paiements et facture. |
| `com.agency.controller.statistics` | `StatisticsController` | Filtrage, graphiques et exports des statistiques. |
| `com.agency.controller.users` | `UserController`, `UserFormController` | Gestion des comptes agents par l’administration. |
| `com.agency.controller.voyage` | `VoyageController`, `VoyageFormController` | Liste, recherche et formulaire des voyages. |
| `com.agency.dao` | `ClientDAO`, `DashboardDAO`, `PaymentDAO`, `ReservationDAO`, `StatisticsDAO`, `UserDAO`, `VoyageDAO` | Requêtes SQL et mappage JDBC par domaine. |
| `com.agency.exception` | `BusinessException`, `DataAccessException`, `ValidationException` | Catégories d’erreurs utilisées par les couches applicatives. |
| `com.agency.model` | `Client`, `DashboardOverview`, `Payment`, `Reservation`, `StatisticsReport`, `User`, `Voyage` | Données métier et résultats de synthèse. |
| `com.agency.model.enums` | `PaymentMethod`, `ReservationStatus`, `Role`, `VoyageStatus` | Valeurs de domaine contrôlées utilisées par l’application et la base. |
| `com.agency.security` | `PasswordHasher`, `SessionManager` | Hachage BCrypt et stockage de la session utilisateur en mémoire. |
| `com.agency.service` | `AuthService`, `ClientService`, `DashboardService`, `InvoiceService`, `PaymentService`, `ReservationService`, `StatisticsExportService`, `StatisticsService`, `UserService`, `VoyageService` | Règles de validation, autorisations, traitements métier et génération des documents. |
| `com.agency.util` | `NavigationUtil` | Chargement de FXML et remplacement du contenu de la zone de navigation. |

Les vues FXML correspondantes sont rangées par domaine sous `src/main/resources/com/agency/view/` : `auth`, `clients`, `dashboard`, `layout`, `reservations`, `users` et `voyages`.

## 6. Modèle de données MySQL

Le schéma de référence se trouve dans `src/main/java/com/agency/resources/db/schema.sql`. Il crée la base `agence_voyage` en `utf8mb4` avec quatre tables principales de gestion et une table de paiements.

| Table | Principaux attributs | Contraintes et rôle |
| --- | --- | --- |
| `users` | `id`, `username`, `password_hash`, `role`, `status` | Nom d’utilisateur unique ; rôles `AGENT` et `ADMIN` ; compte `ACTIVE` ou `DISABLED`. |
| `clients` | `id`, `last_name`, `first_name`, `email`, `phone`, `address` | Email unique ; adresse facultative. |
| `voyages` | `id`, `destination`, `description`, `departure_date`, `return_date`, `price`, `total_capacity`, `status` | Prix et capacité positifs ; retour postérieur au départ ; statut actif ou désactivé. |
| `reservations` | `id`, `client_id`, `voyage_id`, `created_by_user_id`, `reservation_date`, `number_of_places`, `unit_price_at_booking`, `total_amount`, `status` | Références vers client, voyage et utilisateur ; nombre de places positif ; état confirmé ou annulé. |
| `payments` | `id`, `reservation_id`, `amount`, `payment_date`, `method` | Référence vers une réservation ; montant positif ; méthode parmi espèces, carte, virement ou chèque. |

```mermaid
erDiagram
    USERS ||--o{ RESERVATIONS : "crée"
    CLIENTS ||--o{ RESERVATIONS : "possède"
    VOYAGES ||--o{ RESERVATIONS : "concerne"
    RESERVATIONS ||--o{ PAYMENTS : "reçoit"

    USERS {
        INT id PK
        VARCHAR username UK
        VARCHAR password_hash
        ENUM role
        ENUM status
    }
    CLIENTS {
        INT id PK
        VARCHAR last_name
        VARCHAR first_name
        VARCHAR email UK
        VARCHAR phone
        VARCHAR address
    }
    VOYAGES {
        INT id PK
        VARCHAR destination
        VARCHAR description
        DATE departure_date
        DATE return_date
        DECIMAL price
        INT total_capacity
        ENUM status
    }
    RESERVATIONS {
        INT id PK
        INT client_id FK
        INT voyage_id FK
        INT created_by_user_id FK
        DATETIME reservation_date
        INT number_of_places
        DECIMAL unit_price_at_booking
        DECIMAL total_amount
        ENUM status
    }
    PAYMENTS {
        INT id PK
        INT reservation_id FK
        DECIMAL amount
        DATETIME payment_date
        ENUM method
    }
```

Une réservation mémorise le tarif unitaire au moment de la réservation (`unit_price_at_booking`) en plus du prix actuel du voyage. Les relations SQL utilisent `ON DELETE RESTRICT` : un client, un voyage ou un utilisateur référencé — ainsi qu’une réservation ayant des paiements — ne peut pas être supprimé tant que les dépendances existent. L’annulation d’une réservation est une modification de statut, et non une suppression de l’enregistrement.

`seed.sql` fournit des comptes et des données de démonstration destinés au développement. Ce jeu de données ne constitue pas une procédure de création de comptes de production. Le fichier `migration_voyages_description_and_dates.sql` est une migration SQL pour faire évoluer une structure de voyages antérieure ; il n’est pas nécessaire après une création à partir du schéma actuel.

## 7. Fonctionnement de l’application

### Authentification et navigation

1. `Main.start` charge `auth/login.fxml`.
2. `LoginController` vérifie que les champs sont renseignés puis appelle `AuthService.login` dans une `Task`.
3. `AuthService` recherche le nom d’utilisateur via `UserDAO`, vérifie le mot de passe avec `PasswordHasher` et refuse les comptes désactivés. En cas de succès, `SessionManager` conserve l’utilisateur courant en mémoire.
4. Le contrôleur charge `layout/dashboard.fxml`. `DashboardController` affiche le nom et le rôle, puis navigue entre les écrans dans une `StackPane` via `NavigationUtil`.
5. La déconnexion vide la session et revient à l’écran de connexion.

```mermaid
sequenceDiagram
    actor Utilisateur
    participant Vue as LoginController / FXML
    participant Auth as AuthService
    participant UserDAO
    participant Hachage as PasswordHasher
    participant Session as SessionManager
    participant Nav as NavigationUtil
    participant Dashboard as DashboardController

    Utilisateur->>Vue: Saisit identifiant et mot de passe
    Vue->>Auth: login(username, password), tâche JavaFX
    Auth->>UserDAO: findByUsername(username)
    UserDAO-->>Auth: utilisateur ou absence
    Auth->>Hachage: verify(mot de passe, hash)
    Hachage-->>Auth: résultat
    Auth->>Auth: vérifie que le compte est actif
    Auth->>Session: login(user)
    Auth-->>Vue: authentification réussie
    Vue->>Nav: charge layout/dashboard.fxml
    Nav-->>Dashboard: vue chargée
    Dashboard->>Session: lit utilisateur et rôle
```

`PasswordHasher` génère les nouveaux hachages BCrypt avec un coût de 12. Le SQL de démonstration contient des hachages de développement générés avec un coût différent ; BCrypt vérifie un coût encodé dans le hachage et celui-ci n’est pas la configuration utilisée pour créer de nouveaux mots de passe.

### Scénarios métier

- **Enregistrer un client** : l’agent ouvre la liste des clients, remplit le formulaire et enregistre. `ClientService` normalise les champs, met l’email en minuscules et contrôle son unicité. La suppression est refusée si le client a des réservations.
- **Préparer un voyage** : un administrateur enregistre la destination, les dates, le prix, la capacité et le statut. Le service valide les dates et le prix. La capacité ne peut pas passer sous le nombre de places déjà réservées ; les dates ne sont pas modifiables lorsqu’un historique de réservations existe.
- **Réserver des places** : l’agent sélectionne un client, un voyage actif et un nombre de places. Le DAO verrouille le voyage pendant le contrôle de capacité et la création. Le prix courant est copié comme tarif au moment de la réservation.
- **Encaisser un règlement** : un utilisateur connecté saisit le montant et le mode de paiement. Le service n’accepte qu’un montant positif avec deux décimales au plus ; le DAO vérifie le solde restant dans une transaction et interdit un paiement sur une réservation annulée.
- **Consulter et exporter les statistiques** : un administrateur choisit une période. Les réservations sont filtrées par date de création, tandis que les encaissements le sont par date de paiement. Les données sont présentées par destination et par mois et peuvent être exportées en CSV ou PDF.

## 8. Interfaces graphiques

Les 15 vues de l’application sont des fichiers FXML, associés à leurs contrôleurs par `fx:controller`. Les actions de boutons sont liées par `onAction`. Les styles constatés sont intégrés aux fichiers FXML ; aucun fichier CSS distinct n’apparaît dans les ressources relevées.

| Écran / FXML | Contenu visible constaté |
| --- | --- |
| `auth/login.fxml` | Identifiant, mot de passe, bouton de connexion et message d’erreur. |
| `layout/dashboard.fxml` | Barre de navigation, identité et rôle, déconnexion ; accès aux statistiques et comptes agents conditionné au rôle administrateur. |
| `dashboard/home.fxml` | Indicateurs, tableaux des réservations récentes et des prochains voyages, raccourcis. |
| `clients/client-list.fxml`, `clients/client-form.fxml` | Recherche, tableau clients et formulaire de création/modification. |
| `clients/client-history.fxml` | Réservations d’un client avec dates, places, montants et statut. |
| `voyages/voyage-list.fxml`, `voyages/voyage-form.fxml` | Voyages, capacité et places disponibles ; formulaire de voyage. |
| `reservations/reservation-list.fxml`, `reservations/reservation-form.fxml` | Recherche, réservations, création et aperçu du montant. |
| `reservations/reservation-details.fxml` | Détail, total payé, solde, historique des paiements et génération de facture. |
| `reservations/payment-form.fxml` | Saisie du montant et du mode de paiement. |
| `dashboard/statistics.fxml` | Sélection de période, indicateurs, graphiques en barres et courbes, export CSV/PDF. |
| `users/user-list.fxml`, `users/user-form.fxml` | Liste et formulaires des comptes agents, activation et désactivation. |

###

## 9. Installation, configuration et lancement

### Prérequis

- JDK 21 ;
- Maven ;
- un serveur MySQL et un compte autorisé à créer ou utiliser la base `agence_voyage`.

### Préparer la base

Depuis la racine du dépôt, créer le schéma, puis charger les données de démonstration si nécessaire :

```text
mysql -u <utilisateur> -p < src/main/java/com/agency/resources/db/schema.sql
mysql -u <utilisateur> -p agence_voyage < src/main/java/com/agency/resources/db/seed.sql
```

Le schéma contient déjà `USE agence_voyage;`. Le second import est facultatif et introduit des données de démonstration. Pour une base existante, examiner la migration SQL avant de l’appliquer ; elle suppose une version antérieure précise du schéma et ne doit pas être rejouée sans vérifier l’état de la base.

### Configurer la connexion

`DatabaseConnection` lit en priorité `config/db.properties`, relativement au répertoire courant. Si ce fichier n’existe pas, le code essaie le chemin historique `src/main/java/com/agency/resources/db.properties`. Le modèle `db.properties.example` donne les clés attendues :

```properties
db.url=jdbc:mysql://localhost:3306/agence_voyage?serverTimezone=Africa/Tunis&useSSL=false&allowPublicKeyRetrieval=true
db.user=<utilisateur_mysql>
db.password=<mot_de_passe_mysql>
```

Créer le fichier local `config/db.properties` en renseignant les valeurs propres à l’environnement. Ne pas enregistrer de mot de passe réel dans le dépôt. Le pilote JDBC est inclus au lancement par Maven.

### Compiler et lancer

```text
mvn test
mvn javafx:run
```

Le point d’entrée Maven est `com.agency.Main`. La première fenêtre ouvre l’écran de connexion. Le service se connecte à MySQL lors de l’authentification et des opérations de gestion ; le lancement de l’interface seul ne démontre donc pas que la configuration de la base est valide.

##
