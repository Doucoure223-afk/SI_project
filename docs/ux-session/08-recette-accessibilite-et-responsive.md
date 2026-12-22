# Recette Accessibilité WCAG 2.2, Responsive et Non-Régression (Stage 06)

**Date :** 2026-12-22  
**Périmètre :** `06_ACCESSIBILITE_RESPONSIVE_ET_COMPORTEMENTS.md` + `06_UX06_RECETTE_ACCESSIBILITE_ET_NON_REGRESSION.md`

---

## 1. Contrôles Accessibilité (WCAG 2.2 AA — automatisés + inspection statique)

| Critère | Vérification effectuée | Statut |
|---|---|---|
| **Contraste & non-dépendance couleur** | Palette `--eni-*` (`11.1:1` à `14.6:1`) ; badges sémantiques `StatusBadge.vue` avec libellé texte explicite | **Validé** |
| **Focus clavier & lien d'évitement** | `.skip-link` vers `#main-content` + `:focus-visible` (`3px solid --eni-focus`) + `Escape` sur tiroir, menu profil, `FeedbackHost` et fiche étudiant | **Validé** |
| **Noms accessibles & images** | Contrôle de tous les `<img>` (tous dotés d'un `alt` français descriptif) et boutons icônes (`aria-label` + `aria-hidden="true"` sur `<i>`) | **Validé** |
| **Attributs ARIA dynamiques** | `aria-expanded` / `aria-controls` sur menu mobile (`SkyLearnLayout.vue`), `aria-sort` sur colonnes triables (`DepartmentEnrollmentHub.vue`), `role="dialog" aria-modal="true"` sur toutes les modales | **Validé** |
| **Réduction du mouvement** | `@media (prefers-reduced-motion: reduce)` actif globalement dans `skylearn-theme.css` | **Validé** |

## 2. Contrôles Responsive
- Largeur minimale garantie sans débordement (`html, body { min-width: 360px }`).
- Breakpoints actifs dans `skylearn-theme.css` : `1150px` (tablette large), `900px` (tablette), `767.98px` (mobile portrait), `640px` (petit mobile).
- Stratégie tableaux larges : `.table-responsive` avec défilement horizontal maîtrisé sans écrasement de police.

## 3. Limites et vérifications manuelles restantes
- Les tests automatisés Vitest (jsdom) ne remplacent pas une revue finale au lecteur d'écran (NVDA/VoiceOver) ni un test visuel sur terminal Android physique (`360px` / `390px` portrait et paysage). Ces points sont consignés pour la recette E2E finale du Stage 08.
