# Mapping MLD V1.1 ↔ Migrations Flyway (`V1`–`V18`) ↔ API Java

**Date :** 2026-12-15  
**Base runtime canonique :** `eniabt_si` (schéma `public`, Docker Compose + Flyway).

---

## 1. Correspondance synthétique
- **Source opérationnelle unique :** `backend/src/main/resources/db/migration/V1` à `V18`.
- **Snapshot canonique correspondant :** `05_ENI_ABT_MLD_CANONIQUE_RUNTIME_V18.sql` (reflète exactement les tables, colonnes, contraintes, index, fonctions et triggers de `eniabt_si.public` après `V18`).
- **Référence V1.1 conservée :** `01_ENI_ABT_MLD_PostgreSQL_V1_1.sql` (91 tables sur 10 schémas, base sandbox `eni_abt`).

---

## 2. Écarts intentionnels documentés

1. **Schéma unique `public` vs 10 schémas MLD V1.1 :**
   - Conservé pour préserver la compatibilité directe des 21 contrôleurs `JdbcTemplate` (`search_path = "$user", public`).
2. **Immutabilité de `journal_audit` (`V17__journal_audit_immutability.sql`) :**
   - Porte `fn_proteger_journal_audit()` + `trg_proteger_journal_audit` depuis le MLD V1.1 vers `public`, complété par le verrouillage en lecture seule dans `AdministrationController`.
3. **Unicité contextualisée des UE et EC (`V18__contextual_ue_ec_uniqueness.sql`) :**
   - Ajout de `programme_id` (nullable FK → `programme_pedagogique.id`) sur `unite_enseignement` et `element_constitutif` avec index uniques partiels `(programme_id, code_*)` et `(code_*) WHERE programme_id IS NULL`. Permet de conserver les codes officiels ENI-ABT identiques entre parcours sans suffixes artificiels.
4. **Tables MLD V1.1 volontairement différées/rejetées :**
   - `personne`, `seance_planifiee`, `campagne_perimetre`, `membre_groupe_pedagogique` : non ajoutées car redondantes avec le modèle runtime (`etudiant`/`enseignant`, `seance_cours`, `perimetre_json`, `affectation_groupe`).
   - `execution_import` : différée au chantier `/administration/imports-historiques`.
   - `calendrier_rattrapage` : jalon annuel conservé pour le MVP ; calendrier détaillé par épreuve/EC/salle différé.
