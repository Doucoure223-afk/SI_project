# Messages, dialogues accessibles, guidage et refonte progressive (Stage 05)

**Date :** 2026-12-22  
**Périmètre :** `05_MESSAGES_DIALOGUES_GUIDAGE_ET_PREVENTION_ERREURS.md` + `05_UX05_REDESIGN_PROGRESSIF_PAR_PROFIL_ET_MODULE.md`

---

## 1. Typologie des retours et dialogues applicatifs (`FeedbackHost.vue` / `feedback.ts`)
- **Toasts non bloquants (`pushToast`) :** Succès (`5s`), Information (`5s`), Avertissement (`8s`), Erreur (`8s`) — avec icône, titre et bouton de fermeture.
- **Confirmation modale (`askConfirmation`) :** Titre explicite, objet et conséquence précisés, ton différencié (`primary`, `warning`, `danger`), focus initial et restitution au déclencheur, fermeture par `Échap` ou clic extérieur.
- **Saisie modale accessible (`askInput` — ajouté au Lot 05) :** Remplace les 3 appels natifs `window.prompt()` dans `DepartmentWorkflowHub.vue` (rejet de dépôt CSV, retour d'une soumission enseignant, motif de changement de statut d'une demande) par un dialogue `<form role="dialog" aria-modal="true">` avec validation obligatoire inline, focus automatique sur le champ et annulation par `Échap`.
- **Détails d'incident (`openErrorDetail`) :** Résumé lisible + panneau structuré (« Code de référence », « Cause identifiée », « Conséquences », « Action recommandée ») sans jamais exposer de stack trace, SQL ou secret.

## 2. Refonte progressive par profil (`UX05`)
- **Administration (`/administration`, `AdministrationView.vue`) :** L'onglet par défaut passe de `all` (qui empilait 9 formulaires sur une même page) à `accounts` (`Comptes & Dossiers`), tout en conservant la navigation par onglets (`accounts`, `audit`, `announcements`, `referentiel`, `all`).
- **Département (`DepartmentWorkflowHub.vue`) :** Zéro dialogue natif bloquant (`window.prompt` / `window.confirm` / `window.alert`) restant dans tout le frontend.
- **Règles métier préservées :** Aucune fusion d'étapes de la chaîne des notes (modèle → import/saisie → contrôle → soumission → validation → délibération → publication) et aucune modification des contrats API ou du schéma SQL.
