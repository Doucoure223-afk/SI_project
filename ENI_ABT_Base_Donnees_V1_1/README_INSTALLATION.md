# SI ENI-ABT — Base de données PostgreSQL V1.1

> **Attention (base runtime) :** Le backend Spring Boot actif utilise la base **`eniabt_si`** gérée par Flyway (`backend/src/main/resources/db/migration/`). Ce dossier (`eni_abt`) est une référence de conception V4.1 autonome : **ne jamais l'exécuter sur la base `eniabt_si`**.

**Statut :** première base consolidée proposée aux équipes, à tester et à faire valider.  
**Date :** 02 décembre 2026  
**Cible :** PostgreSQL 18.x (compatibilité minimale visée : PostgreSQL 15).

## Contenu
- `00_creation_base.sql` : crée la base `eni_abt` sans suppression destructive.
- `01_ENI_ABT_MLD_PostgreSQL_V1_1.sql` : structure des neuf groupes fonctionnels, contraintes, index, fonctions, déclencheurs et vues.
- `02_Rapport_Revue_Base_V1_1.docx` et `.pdf` : audit du SQL V1.0, changements V1.1, couverture fonctionnelle, limites et plan de recette.
- `03_Matrice_Couverture_Cas_Utilisation.csv` : correspondance entre cas d'utilisation et domaines de données.
- `04_verification_post_installation.sql` : vérification de l'inventaire après installation.

## Installation dans pgAdmin 4
1. Vérifier que le serveur PostgreSQL 18.x est démarré.
2. Dans pgAdmin, se connecter au serveur puis à la base `postgres`.
3. Ouvrir Query Tool et exécuter `00_creation_base.sql` une seule fois.
4. Actualiser l'arborescence, ouvrir la base `eni_abt`, puis Query Tool.
5. Exécuter `01_ENI_ABT_MLD_PostgreSQL_V1_1.sql` dans cette base vide.
6. Exécuter `04_verification_post_installation.sql` pour vérifier l'inventaire.
7. En cas d'erreur, arrêter la recette, conserver le message exact et ne pas relancer à l'aveugle.

Le script de structure ne contient ni `DROP DATABASE`, ni `DROP SCHEMA`, ni commande psql `\\c`.
Il ne doit être exécuté que dans une base vide. Il ne constitue pas un script de migration d'une base V1.0 déjà alimentée.

## Vérifications après installation
```sql
SELECT version();
SELECT count(*) AS nb_tables
FROM information_schema.tables
WHERE table_schema NOT IN ('pg_catalog','information_schema')
  AND table_type = 'BASE TABLE';

SELECT table_schema, count(*) AS nb_tables
FROM information_schema.tables
WHERE table_schema NOT IN ('pg_catalog','information_schema')
  AND table_type = 'BASE TABLE'
GROUP BY table_schema
ORDER BY table_schema;

SELECT table_schema, table_name
FROM information_schema.views
WHERE table_schema IN ('ped','grade','imports','workflow')
ORDER BY table_schema, table_name;

SELECT extname FROM pg_extension ORDER BY extname;
```

## Convention d'audit
Le backend doit définir l'acteur dans chaque transaction sensible :
```sql
SET LOCAL app.user_id = 'UUID-DE-L-UTILISATEUR';
```
Pour une transition de demande, préférer :
```sql
SELECT requests.fn_changer_statut_demande(
  'UUID-DE-LA-DEMANDE',
  'NOUVEAU_STATUT',
  'UUID-DE-L-AUTEUR',
  'Motif explicatif'
);
```
La liste des statuts et la matrice des transitions doivent être validées par les responsables ENI-ABT. La fonction conserve l'historique, mais ne décide pas quelles transitions sont autorisées.

## Important
- Le script a fait l'objet d'une revue statique et de contrôles de cohérence du texte SQL. Il n'a pas été exécuté sur le serveur PostgreSQL local de l'utilisateur.
- Ne pas charger de vraies données étudiantes avant validation de la base, des habilitations, de la politique de conservation et de la protection des données.
- Les formules académiques ne sont pas codées. La base conserve notes, tentatives et résultats versionnés ; les décisions restent humaines.
- La version V1.1 est une base de travail consolidée, pas une validation institutionnelle ni une autorisation de mise en production.
