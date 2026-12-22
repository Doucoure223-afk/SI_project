# Architecture des sessions, restauration après rafraîchissement (F5) et socle UX04

**Date :** 2026-12-22  
**Périmètre :** `04_SESSIONS_AUTHENTIFICATION_ET_RESTAURATION_ETAT.md` + `04_UX04_SHELL_FRONTEND_ET_COMPOSANTS_PARTAGES.md`

---

## 1. Diagnostic avant / après

### Architecture d'authentification vérifiée
- **Backend (`SecurityConfiguration.java`) :** API REST stateless (`SessionCreationPolicy.STATELESS`) par authentification HTTP Basic, sans cookie de session ni JWT, avec :
  - distinction `401 ACCOUNT_DISABLED` vs `401 INVALID_CREDENTIALS` ;
  - limitation anti-brute-force (`429`, `AuthThrottleService`) ;
  - contrôle d'accès par rôle et par périmètre (`DepartmentAccessGuard`, `TeacherAccessGuard`, `ROLE_ADMIN`, `ETUDIANT`) retournant `403`.
- **Frontend (`frontend/src/services/api.ts`) :** Stockage par onglet dans `window.sessionStorage` (`eniabt.api.authorization`, `eniabt.student.login`), jamais dans `localStorage`.

### Causes exactes corrigées
1. **`DepartmentView.vue` (`/`) :** Contrairement à `TeacherView`, `StudentRequestsView` et `AdministrationView`, `onMounted` appelait uniquement `loadDepartments()` et ignorait `restorePortalCredentials()`. Un simple rafraîchissement `F5` renvoyait donc l'utilisateur à l'écran de connexion.
2. **Perte du contexte de sous-section au `F5` :** `selectedDepartment` et `activeSidebarItem` n'étaient pas synchronisés avec la query string (`?dept=...&section=...`).
3. **Pannes réseau temporaires :** `AdministrationView.vue` et `StudentRequestsView.vue` appelaient `clearApiCredentials()` dans le `catch` de restauration même lorsque le serveur était momentanément injoignable (`Service momentanément indisponible`).

### Comportement après correction
- **Restauration sans flash :** `DepartmentView.vue` affiche `<StateNotice kind="loading" />` (`restoringSession`) pendant la vérification des droits et restaure l'espace départemental ainsi que `?dept=...&section=...`.
- **Distinction 401 / 403 / réseau (`isServiceUnavailableError`) :**
  - `401` / compte désactivé → purge `sessionStorage` + message d'expiration explicite.
  - `403` sur mauvais portail → `resolvePortalMismatch` + `PortalMismatchBanner`.
  - Panne réseau temporaire → conservation de `sessionStorage` + message de disponibilité serveur.
- **Cohérence du shell UX04 :** `DepartmentView.vue` utilise `:roles="['RESPONSABLE_DEPARTEMENT']"` (sans inclure `'ENSEIGNANT'` par défaut). Aucune nouvelle migration SQL n'est requise : l'architecture stateless + `sessionStorage` existante répond au besoin sans dupliquer de mécanisme de jetons.
