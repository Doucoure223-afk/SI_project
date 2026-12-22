# Système visuel, micro-interactions et finitions (Stage 07)

**Date :** 2026-12-22  
**Périmètre :** `07_SYSTEME_VISUEL_MICROINTERACTIONS_ET_FINITIONS.md`

---

## 1. Finitions visuelles et sémantiques appliquées
- **`StatusBadge.vue` (décision `UX02-VAL-04`) :**
  - Les codes techniques backend (`VALIDEE`, `BROUILLON`, `SOUMISE`, `PLANIFIEE`, `CLOTUREE`, `OUVERTE`, `PUBLIEE`, `REJETEE`, `COMPLEMENT_DEMANDE`, etc.) sont désormais affichés en français lisible (`Validée`, `Brouillon`, `Soumise`, `Planifiée`, `Clôturée`, etc.) tout en conservant l'attribut `data-status` avec le code d'origine.
- **Micro-interactions (`skylearn-theme.css`) :**
  - Boutons `.btn` : transition douce sur survol/opacité et état `:disabled` explicite (`cursor: not-allowed; opacity: 0.65`).
  - Tableaux `.sky-table` : surbrillance discrète au survol (`rgba(22, 58, 95, 0.03)`).
  - Notifications `.eni-toast-item` : apparition discrète (`eni-toast-in`, `0.18s ease-out`), neutralisée automatiquement sous `@media (prefers-reduced-motion: reduce)`.
- **Identité ENI-ABT :** Logo circulaire officiel (`eni-abt-logo.png`) et photographies authentiques du campus conservés sans altération ni dépendance externe supplémentaire.
