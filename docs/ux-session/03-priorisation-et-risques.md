# 03 — Priorisation des chantiers et matrice des risques

**Date :** 2026-12-22

---

## 1. Ordre de priorité aligné sur `00_LIRE_EN_PREMIER_GUIDE_AUTONOME.md`

| Priorité | Lot cible | Anomalies traitées | Justification |
|---|---|---|---|
| **P0 — Critique** | **Lot 04 (`04_SESSIONS_AUTHENTIFICATION_ET_RESTAURATION_ETAT`)** | `ERG-01`, `ERG-07` | La perte de session au `F5` sur `/` (`DepartmentView.vue`) bloque le travail quotidien des chefs de département ; le stockage `Basic` en `sessionStorage` doit être audité et encadré. |
| **P1 — Majeur** | **Lot 02 (`02_ARCHITECTURE_INFORMATION_ET_SIMPLIFICATION_DES_PAGES`)** | `ERG-03`, `ERG-04`, `ERG-09` | Réduire la densité cognitive de `AdministrationView.vue` (`972` l.) et `DepartmentWorkflowHub.vue` (`1 457` l.) en sous-vues/composants par tâche. |
| **P1 — Majeur** | **Lot 05 (`05_MESSAGES_DIALOGUES_GUIDAGE_ET_PREVENTION_ERREURS`)** | `ERG-02`, `ERG-10` | Éliminer les 3 `window.prompt()` restants et uniformiser le guidage de saisie (labels, formats, focus erreur). |
| **P2 — Modéré** | **Lot 03 (`03_NAVIGATION_RECHERCHE_LISTES_ET_EXPORTS`)** | `ERG-05`, `ERG-06` | Aligner `navigation.ts` sur les rôles backend stricts et sécuriser l’affichage des routes préparatoires/transition. |
| **P2/P3 — Qualité** | **Lots 06 & 07 (Accessibilité, Responsive & Finitions)** | `ERG-08`, `ERG-10` | Contrôles WCAG 2.2 AA complets et harmonisation du design system ENI-ABT. |

---

## 2. Risques identifiés

1. **Risque de régression sur les tests Vitest existants :** les 31 tests Vitest actuels ciblent des sélecteurs précis (`#student-login`, `#teacher-evaluation`, stubs `SkyLearnLayout`). Tout découpage de vue devra conserver ou mettre à jour proprement les sélecteurs et contrats de composants.
2. **Risque de contournement de sécurité :** ne jamais s’appuyer sur `navigation.ts` ou des guards Vue pour la sécurité réelle ; `SecurityConfiguration.java`, `DepartmentAccessGuard` et `TeacherAccessGuard` restent l’unique autorité.
3. **Risque d’invention métier :** ne pas modifier les règles de calcul (MCC/NEF), les statuts de campagne ou les droits d’inscription lors de la simplification des écrans.
