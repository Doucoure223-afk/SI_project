# SI ENI-ABT

Application institutionnelle en construction, indépendante du prototype
historique conservé dans `SkyLearn/`.

## Stack initial

- Backend : Java 25, Spring Boot 4.2.0, Spring Security, Spring Data JPA,
  Flyway, PostgreSQL, OpenAPI et Actuator.
- Frontend : Vue 3, TypeScript, Vue Router, Pinia, Vitest, ESLint et Prettier.
- Base de développement : PostgreSQL 18 dans Docker Compose (base runtime canonique : `eniabt_si`, utilisateur applicatif : `eniabt_app`, gérée par Flyway dans le schéma `public`).
- Le dossier `ENI_ABT_Base_Donnees_V1_1/` (`eni_abt`) est une référence de conception V4.1 autonome : ne jamais l'exécuter dans la base `eniabt_si` gérée par Flyway.

Les versions doivent être revalidées au début des déploiements et maintenues
sur des versions supportées. PostgreSQL est la source de vérité; Redis ou
d'autres services ne seront ajoutés qu'après mesure d'un besoin.

Le tableau de bord Vue interroge l'API au démarrage. En l'absence de celle-ci,
il conserve un affichage de secours explicitement signalé.

## État de l'implémentation

Les migrations Flyway couvrent les domaines du dictionnaire V3 : référentiel,
maquettes, acteurs et habilitations, salles et planning, évaluations, imports,
campagnes, demandes et communication. Une migration de démonstration permet de
démarrer immédiatement un parcours tableau de bord / agenda.

API actuellement exposée (documentation interactive :
`http://localhost:8080/swagger-ui.html`) :

- `GET /api/dashboard`
- `GET /api/agenda`
- `GET /api/etudiants`
- `GET /api/referentiel/departements`
- `GET /api/referentiel/programmes`

Le module Scolarité (`/api/departements/{departmentId}/scolarite`) gère les
dossiers, inscriptions annuelles en brouillon, validation avec inscription
automatique aux cours du programme, groupes et transferts historisés. Le portail
enseignant est accessible sur `/enseignant` : les comptes sont liés à une fiche
enseignant, les chefs conservent un seul compte avec leurs rôles enseignant et
département, et les API `/api/enseignants/me/**` limitent les cours, séances et
notes à ses affectations. Les notes sont sur 20; devoirs multiples et TP sont
moyennés par type, puis la note de classe et l’examen suivent la formule validée
par l’établissement. Les soumissions sont versionnées, vérifiées par le chef et
les corrections temporaires sont datées, fermables et auditées.

L'espace d'administration (`/administration`) permet de provisionner un compte
étudiant et de réinitialiser son mot de passe sans exposer le secret. Ces actions
sont auditées; les mots de passe sont hachés. Il permet aussi de provisionner les
comptes enseignants actifs.

Les workflows de notes et de demandes sont rattachés au périmètre départemental
via `/api/departements/{departmentId}/...`. Les anciennes routes globales
`/api/workflows/**` sont volontairement refusées : leur import/calcul pouvait
écraser des données ou contourner les campagnes et la validation.

Le portail étudiant (`/etudiant/demandes`) affiche les annonces institutionnelles et
départementales publiées dans son périmètre, les séances confirmées/publiées,
les notifications internes avec marquage comme lu, ses demandes et ses
résultats. Le relevé téléchargeable est explicitement non officiel. Les rôles
ADMIN et chef de département peuvent créer, publier et clôturer les annonces;
la publication génère une notification pour les étudiants actifs inscrits dans
le périmètre.

Les demandes étudiantes disposent d’un fil de discussion entre l’étudiant et le
chef du département destinataire, de demandes de complément, de pièces PDF/JPEG/
PNG vérifiées par signature de contenu (10 Mio maximum), d’un historique des
statuts et de notifications internes. Une demande clôturée ne peut plus recevoir
de messages ni de nouvelles pièces.

Le portail étudiant restaure l’authentification après actualisation depuis le
`sessionStorage` de l’onglet; la déconnexion efface ces données et la session
prend fin à la fermeture de l’onglet. Pour un déploiement public, préférer une
session serveur avec cookie `HttpOnly` plutôt que conserver l’en-tête Basic côté
navigateur.

Le menu « Imports historiques » est présent dans l’administration comme entrée
préparatoire uniquement. L’import CSV/XLSX et la gestion des permissions par
périmètre ne sont pas activés; ils attendent le cadrage des sources et de la
matrice des droits. La validation prévue relève de l’administrateur ou du chef
dans son département, selon le périmètre du lot.

Le compte `admin` / `change-me` installé par la migration est réservé au
développement local. Pour le profil `production`, définir `BOOTSTRAP_ADMIN_PASSWORD`
(secret aléatoire d’au moins 12 caractères) au premier démarrage : l’application
remplace alors le mot de passe de démonstration par un hash. Le profil échoue si
le compte conserve un secret en clair. Définir aussi `APP_CORS_ALLOWED_ORIGIN`
pour l’origine HTTPS de l’interface et publier l’API uniquement derrière un
reverse proxy TLS de confiance; `server.forward-headers-strategy=framework` et
la règle Spring Security imposent HTTPS. La documentation OpenAPI détaillée est
désactivée dans ce profil.

## Préparer l'environnement local

Prérequis : JDK 25, Node.js 24 ou plus récent, npm et Docker Desktop démarré.

1. Copier `.env.example` vers `.env`, puis définir un mot de passe local.
2. Démarrer PostgreSQL :

   ```powershell
   docker compose up -d postgres
   ```

3. Installer les dépendances frontend et démarrer Vue :

   ```powershell
   Set-Location frontend
   npm install
   npm run dev
   ```

4. Construire l'API Java :

   ```powershell
   Set-Location backend
   .\mvnw.cmd -DskipTests package
   ```

Les tests Spring Boot utilisent Testcontainers et nécessitent Docker. Ne pas
utiliser de données personnelles réelles avant autorisation de l'ENI-ABT.

## Base de données, migrations Flyway et MLD canonique

- **Base runtime unique :** `eniabt_si` (schéma `public`, `search_path = "$user", public`).
- **Source opérationnelle :** migrations Flyway additives `V1` à `V18` dans `backend/src/main/resources/db/migration/` (dont `V17__journal_audit_immutability.sql` et `V18__contextual_ue_ec_uniqueness.sql`).
- **MLD canonique actualisé :** `ENI_ABT_Base_Donnees_V1_1/05_ENI_ABT_MLD_CANONIQUE_RUNTIME_V18.sql` (correspondant au schéma `public` produit par `V1`–`V18`) et `ENI_ABT_Base_Donnees_V1_1/06_MAPPING_MLD_FLYWAY_API.md`.
- **Procédure de mise à niveau (upgrade) :** après sauvegarde `pg_dump`, démarrer le backend (`.\mvnw.cmd spring-boot:run`) ou exécuter `.\mvnw.cmd test` ; Flyway applique automatiquement les nouvelles migrations `V19+` sans jamais réécrire `V1`–`V18`. Voir `ENI_ABT_Base_Donnees_V1_1/07_GUIDE_MIGRATIONS_FLYWAY.md`.
- **Référence historique `eni_abt` :** les scripts `00_creation_base.sql`, `01_ENI_ABT_MLD_PostgreSQL_V1_1.sql` et `04_verification_post_installation.sql` concernent uniquement le modèle de conception V4.1 en 10 schémas et ne doivent jamais être exécutés sur `eniabt_si`.
