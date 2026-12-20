# Business Management Platform

[![CI](https://github.com/malek-soukeh/BusinessManagementPlateform/actions/workflows/ci.yml/badge.svg)](https://github.com/malek-soukeh/BusinessManagementPlateform/actions/workflows/ci.yml)

Plateforme web de gestion commerciale pour PME : clients, produits, stock,
commandes, factures et paiements, avec un tableau de bord, des rapports de ventes
et un journal d'audit.

> Projet fictif basé sur le cas **TechDistrib**, PME tunisienne de distribution de
> matériel informatique. Les montants sont en dinars tunisiens (3 décimales).

## Sommaire

- [Fonctionnalités](#fonctionnalités)
- [Rôles et droits](#rôles-et-droits)
- [Stack technique](#stack-technique)
- [Démarrer avec Docker](#démarrer-avec-docker)
- [Développement local](#développement-local)
- [Tests et intégration continue](#tests-et-intégration-continue)
- [API](#api)
- [Structure du dépôt](#structure-du-dépôt)
- [Documentation](#documentation)

## Fonctionnalités

| Module | Ce qu'il permet |
|---|---|
| Authentification | Connexion par JWT, profil, changement de mot de passe, déconnexion côté serveur (le jeton est révoqué) |
| Tableau de bord | Chiffres clés : clients, produits en alerte de stock, commandes par statut, factures impayées et en retard, chiffre d'affaires encaissé et restant dû |
| Clients | Création, recherche, modification, activation et désactivation ; **score de risque de paiement** (0 à 100 : retards en cours, ponctualité passée, plafond de crédit) dans la liste et la fiche, et **alerte** dans les formulaires de commande et de devis ; plafond de crédit par client |
| Catégories | Arbre de catégories (catégorie parente) |
| Produits | Catalogue, prix de vente, prix d'achat (caché aux employés), seuil d'alerte |
| Stock | Ajustements manuels et historique de chaque mouvement |
| Réapprovisionnement | **Suggestions de commande fournisseur** : vitesse de vente réelle (3 mois par défaut), date de rupture prévue, quantité à commander (délai fournisseur + 30 jours de ventes + stock minimum − disponible, commandes en attente déduites), urgence et coût estimé ; **export CSV** pour le fournisseur |
| Devis | Offre en brouillon puis envoyée, acceptée ou refusée, **expirée automatiquement** après sa date de validité ; **PDF avec « bon pour accord »** ([exemple](docs/images/devis-exemple.pdf)) ; transformée en commande en un clic, aux prix du devis ; taux de transformation au tableau de bord |
| Commandes | Création avec lignes, cycle `PENDING → CONFIRMED → SHIPPED → DELIVERED` ou `CANCELLED` ; le stock sort à la confirmation et revient à l'annulation |
| Factures | Facturation d'une commande confirmée, TVA, remise, timbre fiscal, échéance ; **PDF prêt à envoyer** (vendeur, client, matricules fiscaux, total en toutes lettres, [exemple](docs/images/facture-exemple.pdf)) ; passage automatique en `OVERDUE` chaque nuit |
| Relances | **Relances automatiques** des factures en retard, chaque matin, en 3 niveaux (rappel courtois à J+1, relance à J+15, dernier rappel à J+30) : e-mail au client avec la facture PDF ; relance manuelle depuis la facture ; historique de chaque envoi, échecs compris |
| Paiements | Paiements partiels ou complets d'une facture (espèces, virement, carte, chèque) |
| Trésorerie | **Prévision des encaissements** semaine par semaine (4 semaines, 3 ou 6 mois) : chaque facture impayée est attendue à son échéance plus le retard habituel de son client ; montants en retard à part, encaissé du mois |
| Rapports | Ventes par jour ou par mois, classement des produits et des clients, meilleures et moins bonnes ventes, alertes de stock, commandes par statut |
| Journal d'audit | Qui a fait quoi et quand : connexions (réussies ou non), déconnexions, chaque création, modification ou suppression |
| Utilisateurs | Gestion des comptes et des rôles (administrateur seulement) |

## Rôles et droits

| | ADMIN | MANAGER | EMPLOYEE |
|---|:---:|:---:|:---:|
| Tableau de bord | tout | tout | ses propres commandes et factures |
| Clients : consulter, créer, modifier | ✓ | ✓ | ✓ |
| Clients : activer, désactiver, supprimer, plafond de crédit | ✓ | ✓ | |
| Clients : risque de paiement | ✓ (avec montants) | ✓ (avec montants) | ✓ (niveau et score) |
| Produits et stock : consulter | ✓ | ✓ | ✓ (sans le prix d'achat) |
| Produits, catégories et stock : modifier | ✓ | ✓ | |
| Devis : créer, envoyer, transformer en commande | ✓ | ✓ | ✓ (les siens) |
| Commandes : créer, consulter | ✓ | ✓ | ✓ (les siennes) |
| Commandes : modifier, changer le statut | ✓ | ✓ | |
| Factures et paiements : consulter | ✓ | ✓ | ✓ (ceux de ses commandes) |
| Factures et paiements : créer, annuler | ✓ | ✓ | |
| Rapports, trésorerie, réapprovisionnement et journal d'audit | ✓ | ✓ | |
| Utilisateurs | ✓ | | |

Les droits sont appliqués par le backend (`@PreAuthorize` et filtres dans les
services) ; le frontend se contente de cacher ce qui n'est pas autorisé.

## Stack technique

| Couche | Technologies |
|---|---|
| Frontend | Angular 16 (NgModules, lazy loading), Angular Material, TypeScript strict, SCSS |
| Backend | Java 17, Spring Boot 4.1, Spring Security (OAuth2 Resource Server, JWT HS256), Spring Data JPA, Bean Validation |
| Base de données | PostgreSQL, migrations Flyway (`ddl-auto=validate`) |
| API | REST JSON, OpenAPI 3 / Swagger UI (springdoc) |
| Tests | JUnit 5, Mockito, AssertJ ; Jasmine et Karma |
| DevOps | Docker, Docker Compose, nginx, GitHub Actions |

```
Navigateur ──► nginx ──┬── /            fichiers de l'application Angular
                       └── /api, Swagger ──► Spring Boot ──► PostgreSQL
```

## Démarrer avec Docker

Il faut seulement [Docker Desktop](https://www.docker.com/products/docker-desktop/).

1. Créez le fichier de configuration et remplacez chaque `change_me` :

   ```bash
   cp .env.example .env
   ```

   Sous PowerShell : `Copy-Item .env.example .env`. Le fichier `.env` n'est jamais
   commité. Pour `JWT_SECRET`, une valeur aléatoire d'au moins 32 caractères
   (`openssl rand -base64 48` dans Git Bash).

2. Construisez et démarrez (la première fois prend quelques minutes) :

   ```bash
   docker compose up -d --build
   ```

3. Ouvrez http://localhost:8080 et connectez-vous avec `ADMIN_EMAIL` et
   `ADMIN_PASSWORD`. L'administrateur est créé au premier démarrage.
   Swagger : http://localhost:8080/swagger-ui.html

Si le port 8080 est déjà pris, changez `APP_PORT` dans `.env`.

| Commande | Effet |
|---|---|
| `docker compose ps` | état des trois conteneurs |
| `docker compose logs -f backend` | journaux du backend |
| `docker compose down` | arrêt, les données sont gardées |
| `docker compose down -v` | arrêt et **suppression** de la base |

Seul nginx publie un port : la base et l'API ne sont joignables que par lui.

### Variables du fichier `.env`

| Variable | Rôle | Défaut |
|---|---|---|
| `APP_PORT` | port de l'application sur la machine | `8080` |
| `DB_NAME`, `DB_USERNAME` | base PostgreSQL | `business_management`, `postgres` |
| `DB_PASSWORD` | mot de passe de la base | obligatoire |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | premier administrateur | obligatoires |
| `JWT_SECRET` | clé de signature des jetons (32 caractères minimum) | obligatoire |
| `JWT_EXPIRATION_MINUTES` | durée de validité d'un jeton | `60` |
| `INVOICE_TAX_RATE` | taux de TVA en % | `19` |
| `INVOICE_AUTOMATIC` | moment où la facture d'une commande se crée toute seule : `DELIVERED` (livrée), `CONFIRMED` (confirmée) ou `OFF` (jamais) | `DELIVERED` |
| `POS_STAMP_DUTY` | timbre fiscal ajouté à chaque vente en caisse (0 le désactive) | celui des factures |
| `INVOICE_STAMP_DUTY` | timbre fiscal ajouté à chaque nouvelle facture (0 le désactive) | `1.000` |
| `INVOICE_PAYMENT_TERMS_DAYS` | délai de paiement d'une facture | `30` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_STARTTLS` | serveur d'e-mail (SMTP) des relances ; vide : aucun e-mail ne part. Docker les envoie par défaut à Mailpit | Mailpit |
| `MAIL_FROM` | adresse d'expéditeur des relances | `COMPANY_EMAIL` |
| `REMINDERS_AUTOMATIC`, `REMINDER_LEVEL_DAYS` | relances automatiques chaque matin, et jours de retard de chaque niveau | `true`, `1,15,30` |
| `RESTOCK_LEAD_DAYS`, `RESTOCK_COVERAGE_DAYS` | délai de livraison du fournisseur et jours de ventes couverts par une commande suggérée | `7`, `30` |
| `QUOTE_VALIDITY_DAYS` | validité d'un devis quand aucune date n'est choisie | `30` |
| `COMPANY_NAME`, `COMPANY_ADDRESS`, `COMPANY_TAX_NUMBER`, `COMPANY_PHONE`, `COMPANY_EMAIL`, `COMPANY_BANK_ACCOUNT` | vendeur imprimé en haut des factures PDF (une valeur vide est omise) | vides |

## Développement local

Prérequis : Java 17, Node.js 18 ou plus, PostgreSQL 16 ou plus.

### Backend

1. Créez une base vide `business_management` : Flyway crée les tables au démarrage.
2. Copiez `backend/.env.example` en `backend/.env` et renseignez-le. Le frontend de
   développement appelle l'API sur le port **8081** : mettez `SERVER_PORT=8081`.
3. Lancez l'API depuis `backend/` :

   ```bash
   ./mvnw spring-boot:run
   ```

   Sous PowerShell : `.\mvnw.cmd spring-boot:run`. Swagger :
   http://localhost:8081/swagger-ui.html

Variables utiles en plus de celles du tableau ci-dessus : `DB_HOST`, `DB_PORT`,
`SERVER_PORT`, `CORS_ALLOWED_ORIGINS` (défaut `http://localhost:4200`) et
`JPA_SHOW_SQL=true` pour afficher les requêtes SQL.

### Frontend

Depuis `frontend/` :

```bash
npm ci
npx ng serve
```

L'application est sur http://localhost:4200.

## Tests et intégration continue

| | Commande | |
|---|---|---|
| Backend | `./mvnw test` (dans `backend/`) | 367 tests ; `contextLoads` a besoin de PostgreSQL |
| Frontend | `npx ng test --watch=false --browsers=ChromeHeadless` (dans `frontend/`) | 486 tests |
| Build | `npx ng build` (dans `frontend/`) | vérifie aussi les templates stricts et les budgets |

La CI ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) tourne à chaque push
sur `main` et à chaque pull request :

1. **Backend** : `./mvnw test` contre un service PostgreSQL, avec une clé JWT
   générée pour l'exécution ;
2. **Frontend** : tests dans Chrome headless, puis build de production ;
3. **Docker** : construction des deux images, si les deux jobs précédents passent.

Rien n'est déployé ni publié.

## API

Toutes les routes sont sous `/api` et, sauf `POST /api/auth/login`, demandent un
en-tête `Authorization: Bearer <jeton>`. La documentation complète et testable est
dans Swagger UI (`/swagger-ui.html`).

| Ressource | Routes principales |
|---|---|
| Authentification | `POST /auth/login`, `GET /auth/me`, `POST /auth/change-password`, `POST /auth/logout` |
| Tableau de bord | `GET /dashboard/stats` |
| Clients | `GET/POST /customers`, `GET/PUT/DELETE /customers/{id}`, `GET /customers/{id}/risk`, `GET /customers/risks?ids=` |
| Catégories | `GET/POST /categories`, `GET/PUT/DELETE /categories/{id}` |
| Produits | `GET/POST /products`, `GET/PUT/DELETE /products/{id}` |
| Stock | `POST /products/{id}/stock-adjustments`, `GET /products/{id}/stock-movements` |
| Devis | `GET/POST /quotes`, `GET/PUT /quotes/{id}`, `PATCH /quotes/{id}/status`, `POST /quotes/{id}/convert`, `GET /quotes/{id}/pdf` |
| Commandes | `GET/POST /orders`, `GET/PUT /orders/{id}`, `PATCH /orders/{id}/status` |
| Factures | `GET/POST /invoices`, `GET /invoices/{id}`, `GET /invoices/{id}/pdf`, `POST /invoices/{id}/cancel` |
| Paiements | `GET/POST /invoices/{id}/payments` |
| Relances | `GET/POST /invoices/{id}/reminders` |
| Rapports | `GET /reports/sales`, `/reports/sales/products`, `/reports/sales/customers`, `/reports/products/best-sellers`, `/reports/products/least-sold`, `/reports/products/stock-alerts`, `/reports/orders/by-status`, `/reports/cash-forecast?weeks=`, `/reports/restock?days=` |
| Journal d'audit | `GET /audit-logs` |
| Utilisateurs | `GET/POST /users`, `GET/PUT/DELETE /users/{id}`, `PATCH /users/{id}/status` |

Les listes sont paginées (`page`, `size`, `sort`). Chaque erreur a le même format
JSON (`timestamp`, `status`, `error`, `code`, `message`, `path`) ; le `code` stable
(par exemple `INSUFFICIENT_STOCK`) est traduit en français par le frontend.

## Structure du dépôt

```
BusinessManagementPlateform/
├── .github/workflows/   CI GitHub Actions
├── backend/             API Spring Boot (Dockerfile, migrations Flyway dans src/main/resources/db/migration)
├── frontend/            Application Angular (Dockerfile, nginx.conf)
├── docs/                Architecture, base de données, conventions
├── docker-compose.yml   PostgreSQL + backend + frontend
└── .env.example         Modèle du fichier .env
```

## Documentation

- [Architecture et décisions](docs/architecture.md)
- [Base de données](docs/database.md) (diagramme, dictionnaire de données, index)
- [Conventions](docs/conventions.md)
