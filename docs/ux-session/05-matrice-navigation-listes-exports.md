# Matrice — Navigation, recherche, listes d'étudiants et exports

**Date :** 2026-12-22  
**Périmètre :** Prompt `03_NAVIGATION_RECHERCHE_LISTES_ET_EXPORTS.md`

---

## 1. Matrice des menus et accès par rôle (`navigation.ts`)

| Entrée de menu | Route | Rôles autorisés UI | Contrôle Backend réel | Cohérence |
|---|---|---|---|---|
| `Espace départemental` | `/` | `RESPONSABLE_DEPARTEMENT`, `ADMIN` | `/api/departements/**` via `DepartmentAccessGuard` | Conforme |
| `Espace enseignant` | `/enseignant` | `ENSEIGNANT` *(corrigé : `RESPONSABLE_DEPARTEMENT` retiré)* | `/api/enseignant/**` via `TeacherAccessGuard` | Corrigé (évite `403` si non-enseignant) |
| `Espace étudiant` | `/etudiant/demandes` | `ETUDIANT` | `/api/etudiant/**` | Conforme |
| `Administration` | `/administration` | `ADMIN` | `/api/admin/**` (`ROLE_ADMIN`) | Conforme |
| `Imports historiques` | `/administration/imports-historiques` | `ADMIN` | Écran préparatoire sans API active | Conforme (sidebar masquée hors `ADMIN`) |

---

## 2. Matrice des listes, filtres, tris et pagination

| Liste / Vue | Recherche | Filtres combinables | Tri colonnes | Pagination | Périmètre & Performance |
|---|---|---|---|---|---|
| **Scolarité & inscriptions** (`DepartmentEnrollmentHub.vue`) | Nom, prénoms, matricule, référence, email | Année académique, Programme, Promotion, Classe, Groupe (`Tous` / `Sans groupe` / code), Statut | `nom`, `classe`, `statut`, `date` (avec `aria-sort` et indicateur directionnel) | `15` lignes/page (réinitialisation auto à page 1 sur changement filtre/tri) | Périmètre département vérifié par `DepartmentAccessGuard.verify(departmentId, auth)` ; 1 requête SQL jointe sans N+1 |
| **Fiche étudiant (détail)** | — | — | Historique inscriptions + EC pédagogiques | Scroll maîtrisé (`max-height: 220px`) | Chargé à la demande (`GET .../etudiants/{id}`) dans une modale conservant les filtres de la liste |
| **Journal d'audit** (`AdministrationView.vue`) | Action / cible / acteur | Filtres par type / statut | Chronologique | Paginé | Réservé `ADMIN` |

---

## 3. Matrice de l'export CSV (`DepartmentEnrollmentHub.vue`)

- **Format retenu :** CSV UTF-8 avec BOM (`\uFEFF`) et séparateur `;` (compatible Excel FR et LibreOffice sans altération des accents).
- **Métadonnées d'extraction en tête de fichier :**
  - `# Export scolarité ENI-ABT`
  - `# Généré le;<date/heure ISO locale>`
  - `# Filtres actifs;<résumé exact des filtres ou "Aucun filtre">`
  - `# Effectif exporté;<nombre de lignes>`
- **Colonnes exportées (données personnelles limitées au strict nécessaire) :**
  1. `Matricule` (clé d'identification académique)
  2. `Nom`
  3. `Prénoms`
  4. `Année académique`
  5. `Promotion` *(distinguée de la classe)*
  6. `Classe`
  7. `Groupe` (`Sans groupe` si non affecté)
  8. `Programme` (`code` + `version`)
  9. `Statut`
  10. `Date inscription`
  11. `Référence`
  *(Exclusion volontaire : email, téléphone, date de naissance ou données sensibles absentes du CSV).*
- **Garde-fous :**
  - Respect strict des filtres actifs (`filteredEnrollments`).
  - Bouton désactivé et message explicite si 0 résultat exportable.
  - Confirmation visuelle (`notice`) après génération du fichier.
