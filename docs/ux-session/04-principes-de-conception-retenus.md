# 04 — Principes de conception retenus pour le chantier UX/UI ENI-ABT

**Date :** 2026-12-22  
**Sources :** `02_REFERENTIEL_ERGONOMIQUE_ENI_ABT.md` (P000), `Interface Homme Machine part 1.pdf` (p. 10–31), ISO 9241-110:2020, WCAG 2.2 AA.

---

## 1. Principes directeurs appliqués aux prompts 02 à 09

1. **Aller droit au but (Simplicité & Charge de travail) :**
   - Un objectif principal visible par écran ou sous-onglet.
   - Déplacer les longs textes explicatifs permanents vers une aide contextuelle à la demande (« En savoir plus » / infobulle accessible) sans supprimer les informations de sécurité ou de conformité.
2. **Contexte toujours visible (Reconnaissance > Mémorisation) :**
   - Afficher en permanence le profil actif, le département actif et l’objet exact (campagne, demande, évaluation) dans les titres, modales, confirmations et notifications.
3. **Contrôle explicite et récupération (ISO 9241-110 / Ex2 & Ex4) :**
   - Zéro `window.alert()`, zéro `window.confirm()`, zéro `window.prompt()` natifs.
   - Distinguer **Annuler** (fermer/abandonner), **Réinitialiser** (vider les champs) et **Restaurer** (récupérer).
   - Conserver les champs saisis lors d’une erreur récupérable (WCAG 3.3.7).
4. **Guidage et prévention des erreurs (WCAG 2.2 / Cours p. 13, 24–27) :**
   - Libellés persistants, `*` + légende textuelle pour les champs obligatoires (jamais la couleur rouge seule), format `JJ/MM/AAAA` cohérent avec le français.
   - Validation inline claire et focus automatique sur le premier champ invalide à la soumission.
5. **Séparation stricte des étapes académiques :**
   - Conserver visuellement et fonctionnellement la chaîne : `Modèle` → `Import brouillon` → `Contrôle` → `Soumission` → `Vérification` → `Validation` → `Délibération` → `Publication`.
   - Maintenir la séparation entre *inscription administrative* et *inscription pédagogique aux UE/EC*.
6. **Accessibilité WCAG 2.2 AA & Mouvement sobre :**
   - Contraste ≥ 4.5:1, cibles tactiles ≥ 24×24 CSS px (36–44 px sur mobile), navigation 100 % clavier, `prefers-reduced-motion` respecté.
