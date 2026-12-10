-- ENI-ABT — création initiale de la base (à exécuter connecté à la base postgres)
-- Vérifier d'abord qu'aucune base eni_abt existante ne contient des données utiles.
-- Cette commande ne supprime et ne remplace aucune base existante.
CREATE DATABASE eni_abt
    WITH OWNER = postgres
         ENCODING = 'UTF8'
         TEMPLATE = template0;
