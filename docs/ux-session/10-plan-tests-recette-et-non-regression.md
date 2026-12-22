# Plan de tests, matrice de recette et non-régression (Stage 08)

**Date :** 2026-12-22  
**Périmètre :** `08_PLAN_TESTS_RECETTE_ET_NON_REGRESSION.md`

---

## 1. Inventaire et résultats des suites automatisées

| Couche | Outil | Commande exécutée | Résultat observé |
|---|---|---|---|
| **Backend API + Sécurité + Flyway** | Maven Surefire + JUnit 5 + Testcontainers PostgreSQL 18.7 | `.\mvnw.cmd test` | **41/41 tests PASS** (`0` échec, `0` erreur, `0` ignoré) — `ProductionAdminBootstrapTest` (`2`), `EniabtSiApiApplicationTests` (`33`), `SecurityAndAuthTests` (`6`) |
| **Frontend Unitaire & Composants** | Vitest `v4.1.12` (jsdom) | `npm run test:unit -- --run` | **11/11 fichiers, 36/36 tests PASS** |
| **Qualité statique & Lint** | `oxlint` + `eslint` | `npm run lint` | **PASS** (`0` erreur, `0` avertissement sur 51 fichiers) |
| **Typage & Build production** | `vue-tsc --build` + `vite build` (`v8.3.8`) | `npm run build` | **PASS** (`72` modules transformés, build en `6.29s`) |

---

## 2. Matrice de recette et non-régression

| ID | Profil / Contexte | Route | Action vérifiée | Résultat attendu & obtenu | Preuve | Statut |
|---|---|---|---|---|---|---|
| **REC-01** | Chef de département | `/` | Rafraîchissement (`F5`) avec session active et `?dept=dept-1&section=campaigns` | Session et sous-section restaurées sans flash de connexion | `DepartmentView.spec.ts` | **PASS** |
| **REC-02** | Chef de département | `/` | Rechargement avec jeton `401` expiré vs coupure réseau temporaire | `401` purge `sessionStorage` ; coupure réseau préserve `sessionStorage` | `DepartmentView.spec.ts` | **PASS** |
| **REC-03** | Multi-profils | `/`, `/enseignant`, `/etudiant/demandes`, `/administration` | Connexion sur mauvais portail (`403`) + `GET /api/auth/me` | `PortalMismatchBanner` + choix portail autorisé ; aucun élargissement de droits | `PortalAuthRouting.spec.ts` + `SecurityAndAuthTests` | **PASS** |
| **REC-04** | Chef de département | `/` (`navigation.ts`) | Génération des menus pour `RESPONSABLE_DEPARTEMENT` seul | Lien `/enseignant` non affiché sans rôle `ENSEIGNANT` | `SkyLearnLayout.spec.ts` | **PASS** |
| **REC-05** | Chef de département | `/` (`Scolarité`) | Tri `aria-sort`, filtrage combiné et export CSV | CSV UTF-8 BOM avec métadonnées (date, filtres actifs, effectif) | `DepartmentEnrollmentHub.spec.ts` | **PASS** |
| **REC-06** | Chef de département | `/` (`Workflows`) | Rejet CSV / retour notes / changement statut demande | Dialogue accessible `askInput` (zéro `window.prompt()`) | `FeedbackHost.spec.ts` | **PASS** |
| **REC-07** | Administrateur | `/administration` | Ouverture par défaut et gestion comptes/rôles | Onglet `accounts` actif par défaut (plus d'empilement de 9 formulaires) | `AdministrationView.spec.ts` | **PASS** |
| **REC-08** | Enseignant & Étudiant | `/enseignant`, `/etudiant/demandes` | Saisie notes `0..20`, dépôt demande, masquage `#primary-search` | Contrôles inline et parcours préservés sans régression | `TeacherView.spec.ts`, `StudentRequestsView.spec.ts`, `SkyLearnLayout.spec.ts` | **PASS** |

---

## 3. Critères d'acceptation et limites
- **Critères d'acceptation :** `0` bug bloquant ouvert sur les sessions, autorisations, navigation ou build. Toutes les suites backend et frontend passent à 100 %.
- **Limites consignées :** Les tests manuels sur terminal Android physique (`360px`) et lecteur d'écran (NVDA/VoiceOver) n'ont pas été rejoués en direct dans ce lot ; ils restent recommandés avant mise en production.
