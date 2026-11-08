# Frontend

Application Angular 16 (NgModules, Angular Material) de la Business Management
Platform. Le lancement complet du projet est décrit dans le
[README à la racine](../README.md).

## Commandes

| Commande | Effet |
|---|---|
| `npm ci` | installe les dépendances |
| `npx ng serve` | serveur de développement sur http://localhost:4200 (API attendue sur http://localhost:8081/api) |
| `npx ng test --watch=false --browsers=ChromeHeadless` | tests unitaires (Jasmine, Karma) |
| `npx ng build` | build de production dans `dist/frontend` (API sur `/api`, même origine) |

L'URL de l'API est dans `src/environments/` : `environment.development.ts` pour
`ng serve`, `environment.ts` pour le build de production.

## Organisation

| Dossier | Contenu |
|---|---|
| `src/app/core` | services (authentification…), intercepteurs HTTP (jeton, 401), garde des routes, modèles, traduction des codes d'erreur |
| `src/app/shared` | composants, pipes et utilitaires réutilisables |
| `src/app/layout` | coquille de l'application : menu latéral, barre du haut |
| `src/app/features` | un module chargé à la demande par écran : tableau de bord, clients, catégories, produits, stock, commandes, factures, rapports, journal d'audit, utilisateurs, profil, connexion |

## Image Docker

Le `Dockerfile` construit l'application avec Node 18, puis la sert avec nginx
(`nginx.conf`), qui transmet `/api` et Swagger au conteneur `backend`.
