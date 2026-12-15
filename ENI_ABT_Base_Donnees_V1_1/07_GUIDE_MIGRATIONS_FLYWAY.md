# Guide de création des migrations Flyway (`V19+`)

**Date :** 2026-12-15  
**Base runtime cible :** `eniabt_si` (schéma `public`).

---

## 1. Règles strictes
1. **Ne jamais modifier une migration déjà appliquée (`V1`–`V18`).** Toute correction ou évolution passe par une nouvelle migration additive (`V19__...sql`, `V20__...sql`).
2. **Vérifier le dernier numéro réel** dans `backend/src/main/resources/db/migration/` et dans `flyway_schema_history`.
3. **Privilégier les ajouts rétrocompatibles :** colonnes nullables ou avec `DEFAULT`, index `IF NOT EXISTS`, nouveaux triggers/contraintes vérifiés sur données existantes.
4. **Ne jamais coder de formule académique non confirmée** dans une migration SQL.
5. **Respecter `journal_audit` :** le trigger `trg_proteger_journal_audit` (`V17`) interdit tout `UPDATE` ou `DELETE` applicatif.

---

## 2. Procédure de validation avant commit
1. Sauvegarder la base locale (`pg_dump -U eniabt_app -d eniabt_si`).
2. Exécuter `.\mvnw.cmd test` dans `backend/` (valide l'installation neuve `V1`–`VN` sur PostgreSQL 18 via Testcontainers).
3. Tester la mise à niveau sur une copie de la base existante (`Scénario B`).
4. Actualiser le snapshot canonique dans `ENI_ABT_Base_Donnees_V1_1/` et `06_MAPPING_MLD_FLYWAY_API.md` si le schéma change.
