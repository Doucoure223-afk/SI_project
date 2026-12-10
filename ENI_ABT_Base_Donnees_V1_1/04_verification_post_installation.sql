-- ENI-ABT — Contrôle d'installation V1.1
-- À exécuter après 01_ENI_ABT_MLD_PostgreSQL_V1_1.sql dans la base eni_abt.

DO $$
DECLARE
    v_tables INTEGER;
    v_views INTEGER;
    v_functions INTEGER;
    v_triggers INTEGER;
BEGIN
    SELECT COUNT(*) INTO v_tables
    FROM information_schema.tables
    WHERE table_schema IN ('ref','ped','iam','teach','grade','imports','workflow','requests','comms','audit')
      AND table_type = 'BASE TABLE';

    SELECT COUNT(*) INTO v_views
    FROM information_schema.views
    WHERE table_schema IN ('ped','grade','imports','workflow');

    SELECT COUNT(*) INTO v_functions
    FROM pg_proc p
    JOIN pg_namespace n ON n.oid = p.pronamespace
    WHERE n.nspname IN ('audit','ped','teach','grade','requests','imports','workflow');

    SELECT COUNT(*) INTO v_triggers
    FROM information_schema.triggers
    WHERE trigger_schema IN ('audit','ped','teach','grade','requests','imports','workflow','iam','comms');

    RAISE NOTICE 'Tables utilisateur : % (attendu 91)', v_tables;
    RAISE NOTICE 'Vues : % (attendu 6)', v_views;
    RAISE NOTICE 'Fonctions dans les schémas métier : % (attendu 18)', v_functions;
    RAISE NOTICE 'Déclencheurs : % (attendu 27)', v_triggers;

    IF v_tables <> 91 THEN
        RAISE EXCEPTION 'Nombre de tables inattendu : % au lieu de 91', v_tables;
    END IF;
    IF v_views <> 6 THEN
        RAISE EXCEPTION 'Nombre de vues inattendu : % au lieu de 6', v_views;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'btree_gist') THEN
        RAISE EXCEPTION 'Extension btree_gist absente.';
    END IF;
END $$;

-- Répartition des tables par schéma
SELECT table_schema, COUNT(*) AS nombre_tables
FROM information_schema.tables
WHERE table_schema IN ('ref','ped','iam','teach','grade','imports','workflow','requests','comms','audit')
  AND table_type = 'BASE TABLE'
GROUP BY table_schema
ORDER BY table_schema;

-- Inventaire des vues métier
SELECT table_schema, table_name
FROM information_schema.views
WHERE table_schema IN ('ped','grade','imports','workflow')
ORDER BY table_schema, table_name;

-- Contraintes d'intégrité excluant les chevauchements temporels
SELECT connamespace::regnamespace AS schema_name, conrelid::regclass AS table_name, conname
FROM pg_constraint
WHERE contype = 'x'
ORDER BY 1,2,3;
