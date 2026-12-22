# 01 — Cartographie des pages, profils et parcours (SI ENI-ABT)

**Date :** 2026-12-22  
**Périmètre :** `03_PROJET_GIT_CLONE/frontend/` et `03_PROJET_GIT_CLONE/backend/` (état réel observé, sans modification de code).

---

## 1. Routes et pages réellement présentes (`frontend/src/router/index.ts`)

| Route | Vue | Profil cible | Protection frontend | Protection backend (`SecurityConfiguration.java`) | État |
|---|---|---|---|---|---|
| `/` | `DepartmentView.vue` (`937` l.) | `RESPONSABLE_DEPARTEMENT`, `ADMIN` | Formulaire connexion inline (`!authenticated`) | `/api/departements/**` → `ADMIN`, `RESPONSABLE_DEPARTEMENT` + `DepartmentAccessGuard` | Active |
| `/enseignant` | `TeacherView.vue` (`698` l.) | `ENSEIGNANT` | Formulaire connexion inline (`!authenticated`) | `/api/enseignants/me/**` → `ENSEIGNANT` + `TeacherAccessGuard` | Active |
| `/etudiant/demandes` | `StudentRequestsView.vue` (`878` l.) | `ETUDIANT` | Formulaire connexion inline (`!connected`) | `/api/etudiants/me/**` → `ETUDIANT` | Active |
| `/administration` | `AdministrationView.vue` (`972` l.) | `ADMIN` | Formulaire connexion inline (`!authenticated`) | `/api/admin/**` → `ADMIN` | Active |
| `/administration/imports-historiques` | `ImportHistoryView.vue` (`40` l.) | `ADMIN` | **Aucune vérification d’authentification** | Aucun appel API (page statique préparatoire) | Préparatoire |
| `/operations` | `OperationsView.vue` (`32` l.) | Transition / redirection | **Aucune vérification d’authentification** | Aucun appel API (page d’information) | Transition |
| `/about` | `AboutView.vue` (`15` l.) | Publique | Aucune | Aucune | Gabarit Vite |

---

## 2. Profils, rôles et mécanisme de session observés

- **Rôles vérifiés côté backend (`SecurityConfiguration.java` & `AuthController.java`) :**
  1. `ADMIN` : administration comptes, rôles, référentiels, annonces institutionnelles, dossiers étudiants, passation de mandat.
  2. `RESPONSABLE_DEPARTEMENT` : périmètre strictement limité au(x) département(s) dont le mandat `responsabilite_departement` est `ACTIVE` (contrôlé par `DepartmentAccessGuard`).
  3. `ENSEIGNANT` : périmètre strictement limité aux cours/évaluations de sa fiche `enseignant` (contrôlé par `TeacherAccessGuard`).
  4. `ETUDIANT` : périmètre strictement limité à son dossier `etudiant_id`.
- **Session & persistance (`frontend/src/services/api.ts`) :**
  - Authentification HTTP Basic encodée (`eniabt.api.authorization`) + identifiant (`eniabt.student.login`) stockés dans `window.sessionStorage` via `setPortalCredentials` / `restorePortalCredentials`.
  - **Écart critique observé :** `TeacherView.vue`, `StudentRequestsView.vue` et `AdministrationView.vue` appellent `restorePortalCredentials()` dans `onMounted()`, mais **`DepartmentView.vue` (`restore=0`) ne restaure pas la session au rafraîchissement (`F5`)**.
  - `router/index.ts` ne possède aucun navigation guard `beforeEach` : les vues protégées s’appuient sur leur état local `!authenticated`.

---

## 3. Composants partagés et densité des vues

- **Composants réutilisés :** `SkyLearnLayout.vue` (`193` l.), `PageHeader.vue`, `PortalSwitcher.vue`, `PortalMismatchBanner.vue`, `StateNotice.vue`, `StatusBadge.vue`, `FeedbackHost.vue`.
- **Sous-ensembles denses / monolithiques :**
  - `DepartmentWorkflowHub.vue` : `1 457` lignes, `11` formulaires, `11` tableaux.
  - `AdministrationView.vue` : `972` lignes, `9` formulaires, `4` tableaux (complété par `IamAdminPanel.vue`, `551` lignes, `4` formulaires, `3` tableaux).
  - `DepartmentView.vue` : `937` lignes, `3` formulaires, `4` tableaux.
  - `StudentRequestsView.vue` : `878` lignes, `5` formulaires, `8` tables.
  - `TeacherView.vue` : `698` lignes, `1` formulaire, `6` tableaux.
- **Composants hérités / inutilisés :** `HomeView.vue` (`419` l.), `HelloWorld.vue`, `TheWelcome.vue`, `WelcomeItem.vue`, `components/icons/*` (non routés dans `router/index.ts`, sauf `AboutView.vue`).

---

## 4. Parcours prioritaires examinés

| Parcours | État observé | Constat principal |
|---|---|---|
| Connexion mauvais portail | Opérationnel (`PortalMismatchBanner.vue`) | Reconnaît le rôle réel via `/api/auth/me` et propose « Ouvrir mon espace ». |
| Actualisation (`F5`) sur `/` | **Dégradé** | `DepartmentView.vue` perd l’authentification et le département sélectionné au rechargement. |
| Consultation inscriptions Scolarité | Opérationnel (`DepartmentEnrollmentHub.vue`) | Lecture seule, filtres combinables, tri, pagination, export CSV, fiche étudiant. |
| Dialogues de confirmation / saisie | **Mixte** | `FeedbackHost.vue` gère les confirmations, mais `DepartmentWorkflowHub.vue` utilise encore `window.prompt()` pour les motifs de rejet/retour/statut. |
| Navigation entre sous-modules | Opérationnel | Nettoyage des alertes à la navigation (`router.afterEach` + watchers), mais menus denses dans `/administration` et `/`. |

---

## 5. Audit synthétique page par page (10 critères du Prompt 01 §B)

| Page / Route | Finalité & Utilisateur cible | Tâches principales / Secondaires | Infos indispensables | Textes longs / Fonctions peu visibles | Contrôles manquants & Densité / Permissions |
|---|---|---|---|---|---|
| `DepartmentView.vue` (`/`) | Pilotage départemental (`RESPONSABLE_DEPARTEMENT`, `ADMIN`) | Tableau de bord, affectations, scolarité, campagnes, validation, délibérations, planning, annonces, demandes, rapports | Département actif, rôle, date de mise à jour, KPI | Textes introductifs modérés ; `DepartmentWorkflowHub` très dense (`1 457` l.) | **Manque restauration session au `F5` (`ERG-01`)** ; 3 `window.prompt()` (`ERG-02`) ; isolation départementale vérifiée côté backend (`DepartmentAccessGuard`) |
| `AdministrationView.vue` (`/administration`) | Gestion comptes, mandats, dossiers, annonces, référentiel (`ADMIN`) | Dossiers étudiants, comptes étudiant/enseignant/chef, passation mandat, IAM/Audit, annonces, référentiel | KPI comptes/dossiers, statuts comptes, historique mandats | Sous-titres explicatifs longs ; onglet `Vue complète` empile `9` formulaires | Densité excessive en `Vue complète` (`972` l., `ERG-03`) ; droits stricts `ADMIN` côté backend |
| `TeacherView.vue` (`/enseignant`) | Saisie/import de notes, cours, emploi du temps, notifications (`ENSEIGNANT`) | Cours affectés, saisie manuelle `0..20`, modèle/import CSV, soumission, notifications | Cours, évaluation, barème, campagne ouverte / autorisation active | Consignes session exceptionnelle discrètes | Bonne validation inline `0..20` ; `6` tables ; périmètre strict `TeacherAccessGuard` |
| `StudentRequestsView.vue` (`/etudiant/demandes`) | Demandes, scolarité, résultats publiés, emploi du temps, notifications (`ETUDIANT`) | Déposer/suivre demande, réclamation note, consulter résultats publiés & annonces | Situation active, code `DEM-...`, objet, statut | `878` l., `5` formulaires, `8` tables ; lien vers demande depuis notification présent | Restauration session présente ; aucune note non publiée exposée |
| `ImportHistoryView.vue` (`/administration/imports-historiques`) & `OperationsView.vue` (`/operations`) | Écran préparatoire imports (`ADMIN`) / redirection workflows | Lecture informationnelle uniquement | Message d’état préparatoire | Aucun | Aucune vérification de session côté vue (`ERG-05`) |
