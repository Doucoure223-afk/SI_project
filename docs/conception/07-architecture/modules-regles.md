# Frontières et règles d'interaction des modules

## Modules et responsabilités

| Module | Données maîtres possédées | Peut demander / publier |
|---|---|---|
| Identité et accès | Personnes, comptes, rôles, permissions, sessions | Autoriser une action contextualisée; publier les événements de sécurité |
| Organisation et référentiels | Établissement, départements, années/périodes, formations et versions | Fournir des références versionnées aux domaines |
| Étudiants / inscriptions | Dossier permanent, inscription annuelle, affectation historisée de classe | Émettre les événements de création, transfert, statut |
| Enseignants / affectations | Profil enseignant, affectations pédagogiques et leur validité | Exposer les affectations autorisées aux cours, planning et notes |
| Programmes / pédagogie | UE, modules, versions pédagogiques, offres, évaluations | Définir les enseignements éligibles aux notes et au planning |
| Imports | Lots, lignes, mapping, anomalies et provenance | Créer des commandes de mise à jour validées vers étudiants/notes |
| Notes / campagnes | Campagnes, soumissions, notes et révisions | Fournir uniquement les notes validées au calcul de résultats |
| Résultats / délibération | Sessions, décisions, versions de résultats et publication | Émettre événement `ResultPublished` et donner lecture selon autorisation |
| Planning | Salles, séances, affectations aux séances et historique | Contrôler les collisions; fournir calendrier autorisé |
| Demandes | Requêtes, statut, événements, pièces jointes | Demander la génération documentaire ou l'envoi d'une notification |
| Documents | Références, numéro, statut, versions, révocations | Stocker/récupérer les fichiers par accès contrôlé; fournir vérification minimale |
| Notifications | Outbox, messages, tentatives de livraison | Consommer des événements, livrer des notifications sans devenir source métier |
| Rapports | Aucune source métier maîtresse | Lire des vues filtrées/DTO autorisés; aucune écriture dans les domaines |
| Audit | Événements immuables de traçabilité | Recevoir les actions sensibles; accès consultation contrôlé |

## Règles d'architecture interne

1. Tous les domaines résident dans un seul monolithe Spring Boot, déployé initialement comme une application.
2. Chaque domaine est propriétaire de son modèle et de ses repositories; un autre domaine ne lit pas directement ses tables/repositories.
3. Les commandes inter-domaines passent par une interface applicative publiée par le module propriétaire. Les traitements atomiques utilisent une transaction locale au monolithe.
4. Les événements durables (publication, création de document, notification) sont enregistrés via outbox avec le changement métier; leur consommation est idempotente.
5. Les dépendances de référence vont de l'identité/référentiels vers les domaines consommateurs, sans appel de référentiel vers les workflows.
6. Le résultat ne consomme que des notes validées et une version de règles identifiée; la notification n'accorde aucun droit.
7. Les rapports sont en lecture seule et vérifient les filtres de périmètre du demandeur; les administrateurs techniques n'obtiennent pas par défaut l'accès métier.
8. Les modules Admission, Paiement distant et Chatbot restent hors du cœur initial tant qu'une décision de périmètre n'a pas été prise. S'ils sont approuvés, ils deviennent des modules/adaptateurs à interfaces explicites et ne contournent pas identité, audit et référentiels.

Le diagramme [modules-interactions.mmd](modules-interactions.mmd) représente les dépendances logiques. Ce n'est pas une autorisation d'implémenter des accès directs à la base entre domaines.
