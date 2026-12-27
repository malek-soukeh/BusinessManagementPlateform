# Architecture

## Vue d'ensemble

```
Navigateur ──► nginx ──┬── /                 application Angular (fichiers statiques)
                       └── /api, Swagger ──► Spring Boot (JWT, rôles) ──► PostgreSQL
```

Architecture en trois niveaux. Le frontend est indépendant du backend et
communique uniquement via l'API REST au format JSON. En Docker, nginx sert
l'application et transmet `/api` au backend : les deux ont la même origine, il n'y
a donc pas de CORS. En développement, Angular (port 4200) appelle directement
l'API (port 8081), autorisée par `CORS_ALLOWED_ORIGINS`.

## Backend : flux des couches

```
controller  ->  service  ->  repository  ->  base de données
   (HTTP)     (logique métier)   (JPA)
```

- Le controller ne contient aucune logique métier.
- Le service porte les règles de gestion et les transactions.
- Les entités JPA ne sont jamais exposées par l'API : seuls des DTO circulent.

| Package | Rôle |
|---|---|
| `controller` | routes REST, rôles autorisés (`@PreAuthorize`), documentation OpenAPI |
| `service` | règles de gestion, transactions |
| `repository` | accès aux données (Spring Data JPA, Specifications pour les filtres) |
| `entity`, `enums` | modèle persistant |
| `dto`, `mapper` | objets échangés avec l'API et leur conversion |
| `security` | JWT, utilisateur courant (`CurrentUser`), révocation des jetons, création de l'administrateur |
| `audit` | journal d'audit alimenté par un intercepteur |
| `exception` | format d'erreur unique et codes stables (`ErrorCode`) |
| `config` | JWT, CORS, OpenAPI, horloge, tâches planifiées |

## Sécurité

- **Authentification** : `POST /api/auth/login` renvoie un JWT signé en HS256
  (clé `JWT_SECRET`), valable `JWT_EXPIRATION_MINUTES`. Les autres routes le
  demandent dans l'en-tête `Authorization`.
- **Déconnexion** : `POST /api/auth/logout` révoque le jeton présenté. Son empreinte
  SHA-256 est gardée dans `revoked_tokens` jusqu'à son expiration, et un validateur
  branché sur le décodeur JWT refuse ensuite ce jeton (401). Les lignes expirées sont
  supprimées toutes les heures.
- **Droits** : chaque route déclare ses rôles. Les règles plus fines sont dans
  `CurrentUser` : l'employé ne voit que ses commandes, factures et paiements
  (`ownerFilter`), ne voit jamais le prix d'achat (`canSeeCosts`) et ne peut pas
  activer ou désactiver un client (`canChangeCustomerStatus`).
- **Mots de passe** : hachés avec BCrypt. L'administrateur initial est créé au
  premier démarrage à partir de `ADMIN_EMAIL` et `ADMIN_PASSWORD`.
- **Secrets** : aucun dans le dépôt. Tout passe par des variables d'environnement
  (`backend/.env` en local, `.env` pour Docker, valeurs générées dans la CI).

## Erreurs

Toutes les erreurs ont le même corps JSON : `timestamp`, `status`, `error`, `code`,
`message`, `path`. Le `code` (par exemple `INSUFFICIENT_STOCK`, `PERIOD_TOO_LONG`)
est stable : le frontend réagit à lui et le traduit en français, jamais au message
anglais. Un paramètre invalide, un tri sur une colonne inconnue ou une période de
rapport trop longue répondent 400, et non 500.

## Journal d'audit

`AuditInterceptor` enregistre chaque requête qui modifie des données (POST, PUT,
PATCH, DELETE) réussie. `AuditActionResolver` déduit l'action de la route, par
exemple `CREATE_ORDER`, `UPDATE_PRODUCT` ou `DELETE_CUSTOMER`. Les connexions
(`LOGIN`, `LOGIN_FAILED`), les déconnexions (`LOGOUT`) et les changements de mot de
passe (`CHANGE_PASSWORD`) y figurent aussi. Un changement de statut garde le nouveau
statut dans `details` (`status=CONFIRMED`). La table est en ajout seul.

## Tâches planifiées

| Tâche | Fréquence |
|---|---|
| Passage en `EXPIRED` des devis brouillons ou envoyés dont la date de validité est dépassée | chaque jour à 00:10 (heure de Tunis) et au démarrage |
| Purge des jetons révoqués expirés | toutes les heures |

## Déploiement et CI

- `docker-compose.yml` lance PostgreSQL (volume `db-data`), le backend (JRE 17,
  utilisateur sans droits) et le frontend (nginx, en HTTPS : D53). Seul nginx publie des ports (80, 443) ;
  le service `certbot` ne démarre qu'avec `COMPOSE_PROFILES=letsencrypt`.
- La CI GitHub Actions lance les tests du backend contre un PostgreSQL, les tests et
  le build du frontend, puis construit les deux images Docker.

## Décisions d'architecture

| # | Décision | Justification |
|---|---|---|
| D1 | Migrations de schéma avec Flyway, `ddl-auto=validate` | Schéma versionné et reproductible (Docker, CI) |
| D2 | Montants en `BigDecimal` / `NUMERIC(14,3)` | Le dinar tunisien a 3 décimales, pas de `double` |
| D3 | Soft delete (champ `status`) pour clients et produits | Préserve l'historique des commandes et factures |
| D4 | Table `roles` (ADMIN, MANAGER, EMPLOYEE, puis COURIER et CASHIER) + `@PreAuthorize` | Conforme au modèle du cahier des charges |
| D5 | DTO + mappers écrits à la main (package `mapper`) | Découplage API / persistance, sans dépendance de génération de code |
| D6 | Verrou optimiste (`@Version`) sur `Product` | Évite la survente en cas de commandes concurrentes |
| D7 | JWT stateless, révoqué côté serveur à la déconnexion (empreinte en base) | Un jeton volé ne sert plus après la déconnexion ; pas de refresh token dans le MVP |
| D8 | Prix unitaire figé dans `order_items` | Les anciennes commandes ne changent pas si le prix évolue |
| D29 | Modifier une commande en attente garde le prix des produits déjà présents ; seul un produit ajouté prend le prix du catalogue | Le client paie le prix convenu, notamment celui de son devis |
| D30 | Un devis accepté à temps reste transformable après sa date de validité | La date limite la réponse du client, pas l'exécution de son accord |
| D33 | Facture créée automatiquement à la livraison (`INVOICE_AUTOMATIC`), jamais en double | Aucune commande livrée oubliée ; réglable par entreprise |
| D34 | Échec de livraison : la commande revient à `CONFIRMED`, stock toujours pris, avec le motif | Le responsable replanifie, ou annule et le stock est rendu |
| D35 | Annulation d'une vente en caisse (ADMIN, MANAGER) : stock rendu, facture annulée, paiement conservé et marqué remboursé (exclu de tous les totaux) | Rien n'est effacé, les totaux restent justes |
| D36 | Retour après livraison : avoir `AV-AAAA-NNNNN` sur la facture (jamais modifiée), stock remis ou non, remboursement de la seule part déjà payée ; le dernier retour solde la facture, timbre compris | Un total net juste partout : `invoices.credited_amount`, `refunded_amount` |
| D37 | Un paiement saisi par erreur est annulé avec un motif, jamais supprimé ; refusé pour une vente en caisse ou après un remboursement | La facture redevient à payer, l'historique reste |
| D38 | Les rapports déduisent les avoirs à la date de la facture d'origine | Le chiffre d'une période peut baisser après un retour |
| D39 | Devis prolongeable (un devis expiré redevient envoyé) et duplicable aux prix actuels ; e-mail du client facultatif ; échec de livraison aussi signalable par un responsable | Aucune impasse dans les cas courants |
| D40 | À la livraison, le reste de la facture est encaissé (espèces par défaut, ou le mode choisi) ; la facture part au client par e-mail | La facture passe à « Payée » sans saisie ; `invoices.emailed_at` (V23) |
| D41 | Une commande dont la livraison a échoué attend `DELIVERY_FAILURE_CANCEL_HOURS` (24 h) d'être replanifiée, puis s'annule seule : paiements annulés, facture annulée, stock rendu ; le client est prévenu par e-mail dès l'échec | Tâche toutes les 15 min ; replanifier ou repartir arrête le compte à rebours |
| D42 | Les modules se parlent par événements internes publiés dans la transaction et traités après sa validation (`OrderDeliveredEvent`, `DeliveryFailedEvent`), en arrière-plan | Un serveur de mail lent ou en panne ne bloque ni n'annule jamais une livraison |
| D43 | Le livreur enregistre un retour sur les commandes qu'il a livrées, avec le même avoir que depuis la facture | Il voit le montant à encaisser et la facture de ses livraisons, pas le reste |
| D44 | Paiement comptant uniquement : toute facture est réglée en une fois et en totalité, à la livraison ou dès sa création par un responsable ; plus d'échéance, de retard, de relance, de plafond de crédit, de score de risque ni de prévision de trésorerie (V25 remet les factures `OVERDUE` en `ISSUED`) | Les colonnes `credit_limit`, `due_date` et la table `payment_reminders` restent en base, inutilisées, pour l'historique |
| D45 | Refus partiel à la porte avant la facture : la commande garde ce que le client accepte (lignes et total), les unités refusées reviennent en stock (`DELIVERY_REFUSED`) | Une fois la commande facturée, on livre puis on fait un retour |
| D46 | Les espèces et chèques encaissés par un livreur (moins ses remboursements en espèces) lui restent attribués jusqu'à leur remise à un responsable, qui compte ; un écart exige une note (`cash_handovers`, V24) | Carte et virement vont directement à la banque : hors remise |
| D47 | Code-barres facultatif et unique sur chaque produit ; la recherche de la caisse le trouve à l'identique, Entrée (ou le scanner) ajoute le produit | Un scanner de caisse tape le code puis Entrée : aucun matériel ni pilote à gérer |
| D48 | Remise par ligne : `order_items.unit_price` reste le prix facturé (après remise), le taux est gardé dans `discount_rate` ; remise sur le ticket = remise HT de la facture. Un caissier est plafonné (`POS_MAX_DISCOUNT_RATE`, 10 % par défaut), un responsable non | Factures, avoirs et rapports restent justes sans changement ; la limite est vérifiée par le serveur |
| D49 | Paiement en plusieurs modes à la caisse (3 au plus, une seule part en espèces) : les parts font exactement le total, enregistrées dans une transaction | Le paiement comptant (D44) est respecté : la facture est toujours réglée en entier à la vente |
| D50 | TVA par produit (19, 13, 7 ou 0 %) : le taux est figé sur chaque ligne de commande et de devis comme le prix ; la facture garde le détail par taux (`invoice_taxes`), la remise du document est répartie entre les taux au prorata (le dernier taux prend l'arrondi) ; un avoir rend la TVA de chaque taux au prorata de ce qui revient (`credit_note_taxes`). Rapport « TVA collectée » par taux | Conforme aux factures tunisiennes à plusieurs taux ; le même calcul (`Vat`) est refait à l'identique par l'écran de caisse |
| D51 | Achats : fournisseurs (matricule fiscal unique s'il est saisi), bons de commande BC-AAAA-NNNNN (Brouillon → Envoyé → Reçu en partie → Reçu ; Annulé avant toute réception ; Soldé quand le reste ne viendra pas), modifiables en brouillon seulement. La réception, ligne par ligne et en plusieurs fois, monte le stock (motif `PURCHASE_RECEIVED`, lié au bon) et recalcule le prix d'achat en coût moyen pondéré ; PDF du bon (HT) pour le fournisseur. ADMIN et MANAGER uniquement. La page Réapprovisionnement ouvre un bon prérempli avec les quantités suggérées | Le stock entrant est tracé comme le stock sortant, et la marge se calcule sur le vrai coût d'achat |
| D52 | Paramètres de l'entreprise (raison sociale, adresse, matricule fiscal, téléphone, e-mail, RIB) en base, table à une ligne `company_settings`, modifiés par l'administrateur sur l'écran « Entreprise ». Les variables `COMPANY_*` ne remplissent la ligne qu'au premier démarrage ; ensuite l'écran est la seule source. Factures, devis, avoirs, bons de commande, reçus de caisse et e-mails relisent la ligne à chaque document | Le client change son en-tête sans toucher au serveur ni le redémarrer |
| D53 | Mise en production : nginx en HTTPS seulement (HTTP redirige, HSTS d'un an), au choix `TLS_MODE=local` (autorité de certification propre à l'installation, gardée dans un volume, à installer une fois par poste depuis `/ca.crt`) ou `TLS_MODE=letsencrypt` (service `certbot`, renouvellement seul, nginx rechargé toutes les 12 h). Limite des connexions manquées en mémoire : 5 échecs en 15 min pour un e-mail depuis une adresse, 20 pour une adresse, blocage de 15 min (HTTP 429 `TOO_MANY_LOGIN_ATTEMPTS`, refusé avant le contrôle du mot de passe, `LOGIN_BLOCKED` dans l'audit) ; l'e-mail seul n'est jamais bloqué. `/actuator/health` (base et disque, sans détail) sert au contrôle de santé de Docker ; Swagger coupé en Docker sauf `API_DOCS_ENABLED=true` ; journaux Docker limités à 5 × 10 Mo par service | Un attaquant ne peut ni deviner un mot de passe à la chaîne ni bloquer l'administrateur ; le magasin sans nom de domaine a quand même du HTTPS |
| D54 | Annulation d'une vente en caisse : un responsable ou un administrateur annule seul, n'importe quelle vente ; un caissier n'annule que ses propres ventes du jour (fuseau de Tunis), avec un responsable qui choisit son nom et tape son code PIN (4 à 6 chiffres, haché comme les mots de passe, choisi dans « Mon profil » avec le mot de passe actuel). 5 codes faux en 15 min bloquent le code de ce responsable 15 min (`TOO_MANY_PIN_ATTEMPTS`, `POS_PIN_BLOCKED` dans l'audit). Le responsable qui accepte est gardé sur la commande (`cancel_approved_by`). Ventes du jour (`GET /api/sales/day`) : nombre, annulées et espèces à avoir en caisse, par caissier ; le caissier ne voit que les siennes, du jour même | Le code n'est jamais saisi en clair sur le poste partagé à la place du mot de passe, et chaque annulation a un responsable nommé |
| D55 | Carte « À faire » du tableau de bord (`GET /api/dashboard/todo`) : seules les lignes non nulles, la plus pressée d'abord — livraisons échouées à replanifier avant leur annulation, produits sous le stock minimum, commandes à confirmer, bons de commande en retard (date prévue passée), livreurs ayant des encaissements à remettre, factures à encaisser, devis envoyés qui expirent dans les 3 jours. Un employé ne voit que ses commandes, factures et devis, plus le stock ; chaque ligne ouvre la page déjà filtrée. Le réapprovisionnement compte ce qui est commandé et pas encore reçu (bons envoyés ou reçus en partie) : il entre dans les jours restants et vient en moins de la quantité suggérée | Chacun voit d'un coup d'œil ce qui l'attend, et un produit n'est plus commandé deux fois |
| D32 | Vente en caisse (`POST /api/sales`) : commande livrée, stock, facture et paiement en une transaction ; `client_request_id` unique ; total affiché comparé à celui du serveur | Aucune vente à moitié enregistrée, aucun doublon après un double clic ou une coupure, aucun prix différent de celui annoncé |
| D31 | Rôle `COURIER` (livreur) et table `deliveries` (une par commande) ; l'avancement reste le statut de la commande | Une seule vérité pour le statut ; le livreur ne voit que ses livraisons, sans aucun montant |
| D20 | Journal d'audit alimenté par un intercepteur HTTP | Aucune ligne d'audit à écrire dans chaque service, rien n'est oublié |
| D21 | Codes d'erreur stables (`ErrorCode`) dans chaque réponse d'erreur | Le frontend traduit sans dépendre du texte anglais |
| D22 | Période des rapports plafonnée côté serveur (366 jours par jour, 60 mois par mois) | Protège la base contre des requêtes trop lourdes ; mêmes bornes que l'écran |
| D23 | nginx sert le frontend et transmet `/api` au backend | Une seule origine, pas de CORS, un seul port publié |
| D24 | Devis séparés des commandes, transformés en commande aux prix du devis ; pas de contrôle de stock sur un devis | Un devis peut proposer un produit à commander au fournisseur ; le stock est vérifié à la transformation et pris à la confirmation |
| D28 | Réapprovisionnement calculé à la demande depuis les mouvements de stock (confirmations − annulations), commandes en attente déduites ; formule dans `RestockCalculator` | Basé sur les ventes réelles, sans nouvelle donnée à saisir ; délai et couverture configurables |
| D27 | Prévision de trésorerie calculée à la demande : échéance + retard moyen passé du client, semaines du lundi au dimanche | Une projection simple et explicable, qui s'améliore avec l'historique des paiements — retiré (D44) |
| D26 | Score de risque client calculé à la demande (aucune table), par une fonction pure (`CustomerRiskCalculator`) ; trois requêtes groupées pour une page de clients | Toujours à jour, sans tâche planifiée ni donnée dupliquée ; formule testée et documentée dans le code — retiré (D44) |
| D25 | PDF (factures, devis) générés côté serveur avec OpenPDF, mise en page commune (`PdfBlocks`) | Même document pour tous, montant en toutes lettres, aucune dépendance côté navigateur |

## Points tranchés

Les points ouverts au début du projet ont été réglés ainsi :

- Table `stock_movements` en plus de `Product.quantity` : **ajoutée** (traçabilité du stock).
- Taux de TVA : **configurable** (`INVOICE_TAX_RATE`, 19 % par défaut).
- Annulation d'une commande confirmée : le stock **est restauré** ; refusée tant
  qu'une facture active existe (il faut d'abord annuler la facture).
- `Invoice.status` et `paymentStatus` : le statut passe à `PAID` quand le paiement
  est complet ; le paiement règle toujours la totalité (comptant).
- Droits de l'employé sur produits et stock : **lecture seule**, sans le prix d'achat.

Hors du MVP : gestion des rôles personnalisés et page « Paramètres ».
