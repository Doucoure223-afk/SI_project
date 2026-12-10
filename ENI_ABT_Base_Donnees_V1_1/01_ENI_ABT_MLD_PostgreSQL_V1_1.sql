-- ============================================================================
-- ENI-ABT — MLD PostgreSQL — VERSION 1.1 DE TRAVAIL CONSOLIDÉE
-- Date : 02 décembre 2026
-- Base : script V1.0 fourni le 02/12/2026 + Dictionnaire de données V4.1 (26/11/2026)
-- Statut : proposition technique à tester et à faire valider ; non production.
-- PostgreSQL cible : 15+ (recommandé : PostgreSQL 18.x).
-- Exécution : dans une base vide eni_abt, via pgAdmin Query Tool ou psql.
-- Ce fichier ne crée ni ne supprime la base. Voir 00_creation_base.sql.
-- ============================================================================
-- ============================================================================
-- ENI-ABT — Script SQL PostgreSQL consolidé V1.1
-- Fondation du Système d'Information Institutionnel
-- ============================================================================
-- Version          : 1.1 Consolidée
-- Date             : 02 décembre 2026
-- Source           : Dictionnaire de données V4.1 + MLD Pilote V1.0
-- Objectif           : Base de données robuste, fiable, flexible et performante
-- ============================================================================

-- ============================================================================
-- 0. PRÉREQUIS
-- Exécuter ce fichier dans une base vide eni_abt (PostgreSQL 15+).
-- La création de la base est séparée : voir 00_creation_base.sql.
-- AUCUN DROP DATABASE / DROP SCHEMA dans ce fichier.
-- ============================================================================

-- Extensions nécessaires
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ============================================================================
-- 1. SCHÉMAS
-- ============================================================================
CREATE SCHEMA IF NOT EXISTS ref;       -- G01 Référentiel
CREATE SCHEMA IF NOT EXISTS ped;       -- G02 Maquettes & Inscriptions
CREATE SCHEMA IF NOT EXISTS iam;       -- G03 Identités & Habilitations
CREATE SCHEMA IF NOT EXISTS teach;     -- G04 Organisation des enseignements
CREATE SCHEMA IF NOT EXISTS grade;     -- G05 Évaluations & Résultats
CREATE SCHEMA IF NOT EXISTS imports;   -- G06 Documents & Imports
CREATE SCHEMA IF NOT EXISTS workflow;  -- G07 Campagnes & Délibérations
CREATE SCHEMA IF NOT EXISTS requests;  -- G08 Demandes
CREATE SCHEMA IF NOT EXISTS comms;     -- G09 Communication
CREATE SCHEMA IF NOT EXISTS audit;     -- Journal transversal

-- ============================================================================
-- 2. SCHÉMA ref (G01)
-- ============================================================================

CREATE TABLE ref.etablissement (
    id_etablissement        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(30) UNIQUE,
    nom                     VARCHAR(180) NOT NULL,
    adresse                 VARCHAR(255),
    telephone               VARCHAR(40),
    email                   VARCHAR(160),
    actif                   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ref.departement (
    id_departement          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_etablissement        UUID NOT NULL REFERENCES ref.etablissement(id_etablissement) ON DELETE RESTRICT,
    code                    VARCHAR(30) NOT NULL,
    libelle                 VARCHAR(160) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (id_etablissement, code)
);

CREATE TABLE ref.annee_academique (
    id_annee                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(20) NOT NULL UNIQUE,
    date_debut              DATE,
    date_fin                DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'OUVERTE',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (date_debut IS NULL OR date_fin IS NULL OR date_debut <= date_fin)
);

CREATE TABLE ref.semestre (
    id_semestre             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_annee                UUID NOT NULL REFERENCES ref.annee_academique(id_annee) ON DELETE RESTRICT,
    code                    VARCHAR(20) NOT NULL,
    libelle                 VARCHAR(80),
    ordre                   SMALLINT NOT NULL,
    date_debut              DATE,
    date_fin                DATE,
    UNIQUE (id_annee, code)
);

CREATE TABLE ref.domaine (
    id_domaine              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(30),
    libelle                 VARCHAR(150) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ref.mention (
    id_mention              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_domaine              UUID REFERENCES ref.domaine(id_domaine) ON DELETE SET NULL,
    code                    VARCHAR(30),
    libelle                 VARCHAR(150) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ref.filiere (
    id_filiere              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_departement          UUID REFERENCES ref.departement(id_departement) ON DELETE RESTRICT,
    id_mention              UUID REFERENCES ref.mention(id_mention) ON DELETE SET NULL,
    code                    VARCHAR(30),
    libelle                 VARCHAR(150) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ref.specialite (
    id_specialite           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_filiere              UUID NOT NULL REFERENCES ref.filiere(id_filiere) ON DELETE RESTRICT,
    code                    VARCHAR(30),
    libelle                 VARCHAR(150) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ref.parcours (
    id_parcours             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_specialite           UUID REFERENCES ref.specialite(id_specialite) ON DELETE SET NULL,
    code                    VARCHAR(30),
    libelle                 VARCHAR(150) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ref.classe (
    id_classe               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(30) NOT NULL UNIQUE,
    libelle                 VARCHAR(100) NOT NULL,
    cycle                   VARCHAR(30),
    niveau                  VARCHAR(30),
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ref.programme_pedagogique (
    id_programme            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_filiere              UUID REFERENCES ref.filiere(id_filiere) ON DELETE RESTRICT,
    id_classe               UUID REFERENCES ref.classe(id_classe) ON DELETE RESTRICT,
    id_parcours             UUID REFERENCES ref.parcours(id_parcours) ON DELETE SET NULL,
    code                    VARCHAR(40),
    version                 VARCHAR(20) NOT NULL,
    date_effet_debut        DATE NOT NULL,
    date_effet_fin          DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
    source_validation       TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (date_effet_fin IS NULL OR date_effet_debut <= date_effet_fin)
);

CREATE TABLE ref.promotion (
    id_promotion            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_classe               UUID NOT NULL REFERENCES ref.classe(id_classe) ON DELETE RESTRICT,
    id_annee                UUID NOT NULL REFERENCES ref.annee_academique(id_annee) ON DELETE RESTRICT,
    id_parcours             UUID REFERENCES ref.parcours(id_parcours) ON DELETE SET NULL,
    code                    VARCHAR(40),
    libelle                 VARCHAR(120) NOT NULL,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ============================================================================
-- 3. SCHÉMA iam (G03)
-- ============================================================================

CREATE TABLE iam.personne (
    id_personne             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    nom                     VARCHAR(100) NOT NULL,
    prenoms                 VARCHAR(150) NOT NULL,
    email                   VARCHAR(160),
    telephone               VARCHAR(40),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE iam.utilisateur (
    id_utilisateur          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_personne             UUID UNIQUE REFERENCES iam.personne(id_personne) ON DELETE RESTRICT,
    login                   VARCHAR(100) NOT NULL UNIQUE,
    email_connexion         VARCHAR(160) UNIQUE,
    mot_de_passe_hash       VARCHAR(255) NOT NULL,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
    derniere_connexion      TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE iam.enseignant (
    id_enseignant           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_personne             UUID NOT NULL UNIQUE REFERENCES iam.personne(id_personne) ON DELETE RESTRICT,
    matricule_enseignant    VARCHAR(40) UNIQUE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF'
);

CREATE TABLE iam.etudiant (
    id_etudiant             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_personne             UUID NOT NULL UNIQUE REFERENCES iam.personne(id_personne) ON DELETE RESTRICT,
    matricule               VARCHAR(40) NOT NULL UNIQUE,
    statut                  VARCHAR(25) NOT NULL DEFAULT 'INSCRIT'
);

CREATE TABLE iam.role (
    id_role                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(40) NOT NULL UNIQUE,
    libelle                 VARCHAR(100) NOT NULL,
    description             TEXT
);

CREATE TABLE iam.permission (
    id_permission           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(80) NOT NULL UNIQUE,
    libelle                 VARCHAR(150) NOT NULL
);

CREATE TABLE iam.role_permission (
    id_role                 UUID NOT NULL REFERENCES iam.role(id_role) ON DELETE CASCADE,
    id_permission           UUID NOT NULL REFERENCES iam.permission(id_permission) ON DELETE CASCADE,
    PRIMARY KEY (id_role, id_permission)
);

CREATE TABLE iam.utilisateur_role (
    id_utilisateur_role     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_utilisateur          UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE CASCADE,
    id_role                 UUID NOT NULL REFERENCES iam.role(id_role) ON DELETE CASCADE,
    id_departement          UUID REFERENCES ref.departement(id_departement) ON DELETE SET NULL,
    date_debut              DATE NOT NULL DEFAULT CURRENT_DATE,
    date_fin                DATE
);

-- Index unique qui gère correctement les NULL sur id_departement
CREATE UNIQUE INDEX uq_utilisateur_role_dept 
ON iam.utilisateur_role (id_utilisateur, id_role, COALESCE(id_departement, '00000000-0000-0000-0000-000000000000'::uuid));

CREATE TABLE iam.intervention_departement (
    id_intervention         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_enseignant           UUID NOT NULL REFERENCES iam.enseignant(id_enseignant) ON DELETE RESTRICT,
    id_departement          UUID NOT NULL REFERENCES ref.departement(id_departement) ON DELETE RESTRICT,
    date_debut              DATE NOT NULL,
    date_fin                DATE,
    nature_intervention     VARCHAR(50),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF'
);

CREATE TABLE iam.responsabilite_departement (
    id_responsabilite       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_utilisateur          UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    id_departement          UUID NOT NULL REFERENCES ref.departement(id_departement) ON DELETE RESTRICT,
    fonction_code           VARCHAR(40) NOT NULL,
    date_debut              DATE NOT NULL,
    date_fin                DATE,
    reference_nomination    VARCHAR(100),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF'
);

CREATE TABLE iam.responsabilite_pedagogique (
    id_responsabilite_pedago UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_utilisateur          UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    type_responsabilite     VARCHAR(40) NOT NULL,
    id_departement          UUID REFERENCES ref.departement(id_departement) ON DELETE SET NULL,
    id_promotion            UUID REFERENCES ref.promotion(id_promotion) ON DELETE SET NULL,
    date_debut              DATE NOT NULL,
    date_fin                DATE
);

-- ============================================================================
-- 4. SCHÉMA ped (G02)
-- ============================================================================

CREATE TABLE ped.unite_enseignement (
    id_ue                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code_ue                 VARCHAR(40) NOT NULL,
    intitule                VARCHAR(180) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ped.element_constitutif (
    id_ec                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code_ec                 VARCHAR(50) NOT NULL,
    intitule                VARCHAR(180) NOT NULL,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE ped.programme_ue (
    id_programme_ue         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_programme            UUID NOT NULL REFERENCES ref.programme_pedagogique(id_programme) ON DELETE RESTRICT,
    id_ue                   UUID NOT NULL REFERENCES ped.unite_enseignement(id_ue) ON DELETE RESTRICT,
    ordre                   SMALLINT,
    credits_ue              NUMERIC(5,2),
    UNIQUE (id_programme, id_ue)
);

CREATE TABLE ped.ue_element (
    id_ue_element           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_programme_ue         UUID NOT NULL REFERENCES ped.programme_ue(id_programme_ue) ON DELETE RESTRICT,
    id_ec                   UUID NOT NULL REFERENCES ped.element_constitutif(id_ec) ON DELETE RESTRICT,
    ordre                   SMALLINT,
    obligatoire             BOOLEAN DEFAULT TRUE,
    credits_ec              NUMERIC(5,2),
    coefficient_ec          NUMERIC(7,3),
    volume_cm               NUMERIC(6,2),
    volume_td               NUMERIC(6,2),
    volume_tp               NUMERIC(6,2),
    volume_te               NUMERIC(6,2),
    volume_total_affiche    NUMERIC(6,2),
    UNIQUE (id_programme_ue, id_ec)
);

CREATE TABLE ped.alias_ec (
    id_alias                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_ec                   UUID NOT NULL REFERENCES ped.element_constitutif(id_ec) ON DELETE RESTRICT,
    code_source             VARCHAR(50) NOT NULL,
    libelle_source          VARCHAR(180),
    source_document         VARCHAR(180),
    valide                  BOOLEAN NOT NULL DEFAULT FALSE,
    valide_par              UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    date_validation         TIMESTAMPTZ
);

CREATE TABLE ped.inscription_pedagogique (
    id_inscription          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_etudiant             UUID NOT NULL REFERENCES iam.etudiant(id_etudiant) ON DELETE RESTRICT,
    id_promotion            UUID NOT NULL REFERENCES ref.promotion(id_promotion) ON DELETE RESTRICT,
    id_programme            UUID NOT NULL REFERENCES ref.programme_pedagogique(id_programme) ON DELETE RESTRICT,
    date_inscription        DATE NOT NULL DEFAULT CURRENT_DATE,
    statut                  VARCHAR(25) NOT NULL DEFAULT 'ACTIVE',
    numero_annee_cycle      SMALLINT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ped.inscription_ec (
    id_inscription_ec       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_inscription          UUID NOT NULL REFERENCES ped.inscription_pedagogique(id_inscription) ON DELETE RESTRICT,
    id_ue_element           UUID NOT NULL REFERENCES ped.ue_element(id_ue_element) ON DELETE RESTRICT,
    statut                  VARCHAR(25) NOT NULL DEFAULT 'INSCRIT',
    date_debut              DATE,
    date_fin                DATE,
    UNIQUE (id_inscription, id_ue_element)
);

CREATE TABLE ped.groupe_pedagogique (
    id_groupe               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_ue_element           UUID NOT NULL REFERENCES ped.ue_element(id_ue_element) ON DELETE RESTRICT,
    id_annee                UUID NOT NULL REFERENCES ref.annee_academique(id_annee) ON DELETE RESTRICT,
    id_semestre             UUID REFERENCES ref.semestre(id_semestre) ON DELETE SET NULL,
    code                    VARCHAR(40),
    libelle                 VARCHAR(120) NOT NULL,
    type_groupe             VARCHAR(30) NOT NULL DEFAULT 'NORMAL',
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ped.membre_groupe_pedagogique (
    id_membre_groupe        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_groupe               UUID NOT NULL REFERENCES ped.groupe_pedagogique(id_groupe) ON DELETE RESTRICT,
    id_inscription_ec       UUID NOT NULL REFERENCES ped.inscription_ec(id_inscription_ec) ON DELETE RESTRICT,
    date_debut              DATE NOT NULL DEFAULT CURRENT_DATE,
    date_fin                DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
    UNIQUE (id_groupe, id_inscription_ec)
);

-- ============================================================================
-- 5. SCHÉMA teach (G04 Complet)
-- ============================================================================

CREATE TABLE teach.type_salle (
    id_type_salle           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(30) NOT NULL UNIQUE,
    libelle                 VARCHAR(100) NOT NULL,
    description             TEXT
);

CREATE TABLE teach.salle (
    id_salle                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_type_salle           UUID REFERENCES teach.type_salle(id_type_salle) ON DELETE SET NULL,
    code_salle              VARCHAR(40) NOT NULL UNIQUE,
    nom                     VARCHAR(120),
    capacite                INTEGER CHECK (capacite > 0),
    batiment                VARCHAR(80),
    niveau                  VARCHAR(30),
    localisation            VARCHAR(180),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'DISPONIBLE'
);

CREATE TABLE teach.equipement (
    id_equipement           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(30) NOT NULL UNIQUE,
    libelle                 VARCHAR(100) NOT NULL,
    description             TEXT
);

CREATE TABLE teach.salle_equipement (
    id_salle_equipement     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_salle                UUID NOT NULL REFERENCES teach.salle(id_salle) ON DELETE CASCADE,
    id_equipement           UUID NOT NULL REFERENCES teach.equipement(id_equipement) ON DELETE CASCADE,
    quantite                INTEGER NOT NULL DEFAULT 1,
    etat                    VARCHAR(30),
    date_controle           DATE,
    UNIQUE (id_salle, id_equipement)
);

CREATE TABLE teach.affectation_salle_departement (
    id_affectation_salle    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_salle                UUID NOT NULL REFERENCES teach.salle(id_salle) ON DELETE RESTRICT,
    id_departement          UUID NOT NULL REFERENCES ref.departement(id_departement) ON DELETE RESTRICT,
    date_debut              DATE NOT NULL,
    date_fin                DATE,
    type_droit              VARCHAR(30),
    priorite                SMALLINT
);

CREATE TABLE teach.creneau_horaire (
    id_creneau              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    jour_semaine            SMALLINT CHECK (jour_semaine BETWEEN 1 AND 7),
    heure_debut             TIME NOT NULL,
    heure_fin               TIME NOT NULL,
    libelle                 VARCHAR(80),
    actif                   BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (heure_debut < heure_fin)
);

CREATE TABLE teach.emploi_temps (
    id_emploi_temps         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference               VARCHAR(60),
    id_departement          UUID NOT NULL REFERENCES ref.departement(id_departement) ON DELETE RESTRICT,
    id_promotion            UUID REFERENCES ref.promotion(id_promotion) ON DELETE SET NULL,
    id_groupe               UUID REFERENCES ped.groupe_pedagogique(id_groupe) ON DELETE SET NULL,
    id_annee                UUID NOT NULL REFERENCES ref.annee_academique(id_annee) ON DELETE RESTRICT,
    id_semestre             UUID REFERENCES ref.semestre(id_semestre) ON DELETE SET NULL,
    version                 INTEGER NOT NULL DEFAULT 1,
    date_effet              DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'BROUILLON'
);

CREATE TABLE teach.affectation_enseignement (
    id_affectation          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_enseignant           UUID NOT NULL REFERENCES iam.enseignant(id_enseignant) ON DELETE RESTRICT,
    id_ue_element           UUID NOT NULL REFERENCES ped.ue_element(id_ue_element) ON DELETE RESTRICT,
    id_groupe               UUID REFERENCES ped.groupe_pedagogique(id_groupe) ON DELETE SET NULL,
    role_enseignement       VARCHAR(30),
    date_debut              DATE,
    date_fin                DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE teach.seance_planifiee (
    id_seance               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_emploi_temps         UUID NOT NULL REFERENCES teach.emploi_temps(id_emploi_temps) ON DELETE CASCADE,
    id_affectation          UUID NOT NULL REFERENCES teach.affectation_enseignement(id_affectation) ON DELETE RESTRICT,
    id_creneau              UUID REFERENCES teach.creneau_horaire(id_creneau) ON DELETE SET NULL,
    date_debut              TIMESTAMPTZ NOT NULL,
    date_fin                TIMESTAMPTZ NOT NULL,
    id_salle                UUID REFERENCES teach.salle(id_salle) ON DELETE SET NULL,
    statut                  VARCHAR(25) NOT NULL DEFAULT 'PLANIFIEE',
    type_seance             VARCHAR(30),
    CHECK (date_debut < date_fin)
);

CREATE TABLE teach.seance_realisee (
    id_seance_realisee      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_seance               UUID REFERENCES teach.seance_planifiee(id_seance) ON DELETE SET NULL,
    id_affectation          UUID NOT NULL REFERENCES teach.affectation_enseignement(id_affectation) ON DELETE RESTRICT,
    date_debut_reelle       TIMESTAMPTZ NOT NULL,
    date_fin_reelle         TIMESTAMPTZ NOT NULL,
    statut_execution        VARCHAR(25) NOT NULL,
    contenu_traite          TEXT,
    observations            TEXT,
    saisi_par               UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    date_saisie             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (date_debut_reelle < date_fin_reelle)
);

CREATE TABLE teach.cahier_texte (
    id_cahier               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_affectation          UUID NOT NULL REFERENCES teach.affectation_enseignement(id_affectation) ON DELETE RESTRICT,
    id_groupe               UUID REFERENCES ped.groupe_pedagogique(id_groupe) ON DELETE SET NULL,
    id_annee                UUID NOT NULL REFERENCES ref.annee_academique(id_annee) ON DELETE RESTRICT,
    id_semestre             UUID REFERENCES ref.semestre(id_semestre) ON DELETE SET NULL,
    responsable_saisie      UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'OUVERT'
);

CREATE TABLE teach.entree_cahier_texte (
    id_entree               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_cahier               UUID NOT NULL REFERENCES teach.cahier_texte(id_cahier) ON DELETE CASCADE,
    id_seance_realisee      UUID REFERENCES teach.seance_realisee(id_seance_realisee) ON DELETE SET NULL,
    date_entree             DATE NOT NULL,
    titre                   VARCHAR(180),
    contenu                 TEXT NOT NULL,
    travaux_demandes        TEXT,
    observations            TEXT,
    auteur_id               UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    date_creation           TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE teach.reservation_salle (
    id_reservation          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_salle                UUID NOT NULL REFERENCES teach.salle(id_salle) ON DELETE RESTRICT,
    demandeur_id            UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    debut                   TIMESTAMPTZ NOT NULL,
    fin                     TIMESTAMPTZ NOT NULL,
    objet                   VARCHAR(180),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'DEMANDE',
    valide_par              UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    CHECK (debut < fin)
);

CREATE TABLE teach.indisponibilite (
    id_indisponibilite      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type_ressource          VARCHAR(30) NOT NULL,
    ressource_id            UUID NOT NULL,
    debut                   TIMESTAMPTZ NOT NULL,
    fin                     TIMESTAMPTZ NOT NULL,
    motif                   TEXT,
    auteur_id               UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    CHECK (debut < fin)
);

-- ============================================================================
-- 6. SCHÉMA grade (G05)
-- ============================================================================

CREATE TABLE grade.type_evaluation (
    id_type_evaluation      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(30) NOT NULL UNIQUE,
    libelle                 VARCHAR(100) NOT NULL,
    categorie               VARCHAR(30),
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE grade.evaluation (
    id_evaluation           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_affectation          UUID NOT NULL REFERENCES teach.affectation_enseignement(id_affectation) ON DELETE RESTRICT,
    id_type_evaluation      UUID NOT NULL REFERENCES grade.type_evaluation(id_type_evaluation) ON DELETE RESTRICT,
    libelle                 VARCHAR(150) NOT NULL,
    date_evaluation         DATE,
    bareme                  NUMERIC(6,2) NOT NULL CHECK (bareme > 0),
    session_code            VARCHAR(30),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'BROUILLON',
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE grade.composante_evaluation (
    id_composante           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_evaluation           UUID NOT NULL REFERENCES grade.evaluation(id_evaluation) ON DELETE CASCADE,
    libelle                 VARCHAR(120) NOT NULL,
    bareme                  NUMERIC(6,2),
    poids                   NUMERIC(8,4),
    ordre                   SMALLINT
);

CREATE TABLE grade.tentative_evaluation (
    id_tentative            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_inscription_ec       UUID NOT NULL REFERENCES ped.inscription_ec(id_inscription_ec) ON DELETE RESTRICT,
    id_evaluation           UUID NOT NULL REFERENCES grade.evaluation(id_evaluation) ON DELETE RESTRICT,
    numero_tentative        SMALLINT NOT NULL,
    type_tentative          VARCHAR(30) NOT NULL DEFAULT 'PRINCIPALE',
    date_tentative          DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'OUVERTE',
    UNIQUE (id_inscription_ec, id_evaluation, numero_tentative)
);

CREATE TABLE grade.note (
    id_note                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_tentative            UUID NOT NULL REFERENCES grade.tentative_evaluation(id_tentative) ON DELETE RESTRICT,
    id_composante           UUID REFERENCES grade.composante_evaluation(id_composante) ON DELETE RESTRICT,
    valeur                  NUMERIC(7,3),
    statut_note             VARCHAR(25) NOT NULL DEFAULT 'SAISIE',
    source_saisie           VARCHAR(20) NOT NULL DEFAULT 'MANUELLE',
    date_saisie             TIMESTAMPTZ NOT NULL DEFAULT now(),
    id_utilisateur_saisie   UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    id_ligne_import         UUID,
    UNIQUE NULLS NOT DISTINCT (id_tentative, id_composante)
);

CREATE TABLE grade.resultat_ec (
    id_resultat_ec          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_inscription_ec       UUID NOT NULL REFERENCES ped.inscription_ec(id_inscription_ec) ON DELETE RESTRICT,
    moyenne                 NUMERIC(7,3),
    coefficient_applique    NUMERIC(7,3),
    statut_validation       VARCHAR(25),
    version_resultat        INTEGER NOT NULL DEFAULT 1,
    date_calcul             TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE grade.resultat_ue (
    id_resultat_ue          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_inscription          UUID NOT NULL REFERENCES ped.inscription_pedagogique(id_inscription) ON DELETE RESTRICT,
    id_programme_ue         UUID NOT NULL REFERENCES ped.programme_ue(id_programme_ue) ON DELETE RESTRICT,
    moyenne                 NUMERIC(7,3),
    credits_acquis          NUMERIC(5,2),
    statut_validation       VARCHAR(25),
    version_resultat        INTEGER NOT NULL DEFAULT 1,
    date_calcul             TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE grade.resultat_semestre (
    id_resultat_semestre    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_inscription          UUID NOT NULL REFERENCES ped.inscription_pedagogique(id_inscription) ON DELETE RESTRICT,
    id_semestre             UUID NOT NULL REFERENCES ref.semestre(id_semestre) ON DELETE RESTRICT,
    moyenne                 NUMERIC(7,3),
    credits_acquis          NUMERIC(5,2),
    decision_provisoire     VARCHAR(40),
    decision_jury           VARCHAR(40),
    version_resultat        INTEGER NOT NULL DEFAULT 1,
    date_calcul             TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE grade.regle_calcul (
    id_regle                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(40) NOT NULL,
    libelle                 VARCHAR(160),
    version                 VARCHAR(20) NOT NULL,
    formule_expression      TEXT,
    date_effet_debut        DATE,
    date_effet_fin          DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'BROUILLON',
    source_validation       TEXT
);

-- ============================================================================
-- 7. SCHÉMA imports (G06)
-- ============================================================================

CREATE TABLE imports.modele_import (
    id_modele               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(50) NOT NULL,
    nom                     VARCHAR(150) NOT NULL,
    format                  VARCHAR(15) NOT NULL,
    version                 VARCHAR(20) NOT NULL,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
    schema_modele           JSONB,
    date_effet_debut        DATE,
    date_effet_fin          DATE
);

CREATE TABLE imports.modele_colonne (
    id_modele_colonne       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_modele               UUID NOT NULL REFERENCES imports.modele_import(id_modele) ON DELETE CASCADE,
    nom_colonne             VARCHAR(80) NOT NULL,
    champ_cible             VARCHAR(80) NOT NULL,
    type_donnee             VARCHAR(30) NOT NULL,
    obligatoire             BOOLEAN NOT NULL DEFAULT FALSE,
    ordre                   SMALLINT NOT NULL,
    regle_conversion        TEXT,
    UNIQUE (id_modele, nom_colonne),
    UNIQUE (id_modele, ordre)
);

CREATE TABLE imports.generation_modele (
    id_generation           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_modele               UUID NOT NULL REFERENCES imports.modele_import(id_modele) ON DELETE RESTRICT,
    id_affectation          UUID REFERENCES teach.affectation_enseignement(id_affectation) ON DELETE SET NULL,
    id_evaluation           UUID REFERENCES grade.evaluation(id_evaluation) ON DELETE SET NULL,
    id_campagne             UUID,
    id_utilisateur          UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    jeton_contexte_hash     VARCHAR(255),
    schema_modele_snapshot  JSONB NOT NULL,
    contexte_snapshot       JSONB NOT NULL,
    date_generation         TIMESTAMPTZ NOT NULL DEFAULT now(),
    id_fichier              UUID
);

CREATE TABLE imports.fichier_document (
    id_fichier              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    nom_original            VARCHAR(255) NOT NULL,
    nom_stockage            VARCHAR(255) NOT NULL,
    chemin_stockage         TEXT NOT NULL,
    type_mime               VARCHAR(120),
    taille_octets           BIGINT,
    empreinte_sha256        CHAR(64) NOT NULL,
    depose_par              UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    date_depot              TIMESTAMPTZ NOT NULL DEFAULT now(),
    classification          VARCHAR(30)
);

CREATE TABLE imports.importation (
    id_import               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_generation           UUID REFERENCES imports.generation_modele(id_generation) ON DELETE SET NULL,
    id_fichier              UUID NOT NULL REFERENCES imports.fichier_document(id_fichier) ON DELETE RESTRICT,
    id_utilisateur          UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    format                  VARCHAR(15) NOT NULL,
    date_depot              TIMESTAMPTZ NOT NULL DEFAULT now(),
    statut_global           VARCHAR(25) NOT NULL DEFAULT 'DEPOSE',
    empreinte_fichier       CHAR(64) NOT NULL,
    mode_traitement         VARCHAR(20),
    cle_idempotence         VARCHAR(100) UNIQUE
);

CREATE TABLE imports.execution_import (
    id_execution            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_import               UUID NOT NULL REFERENCES imports.importation(id_import) ON DELETE CASCADE,
    numero_execution        INTEGER NOT NULL,
    date_execution          TIMESTAMPTZ NOT NULL DEFAULT now(),
    statut                  VARCHAR(25) NOT NULL,
    UNIQUE (id_import, numero_execution)
);

CREATE TABLE imports.ligne_importation (
    id_ligne_import         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_execution            UUID NOT NULL REFERENCES imports.execution_import(id_execution) ON DELETE CASCADE,
    numero_ligne            INTEGER NOT NULL,
    matricule_saisi         VARCHAR(40),
    id_etudiant_resolu      UUID REFERENCES iam.etudiant(id_etudiant) ON DELETE SET NULL,
    id_inscription_ec       UUID REFERENCES ped.inscription_ec(id_inscription_ec) ON DELETE SET NULL,
    donnees_brutes          JSONB,
    statut_ligne            VARCHAR(20) NOT NULL DEFAULT 'BRUTE',
    UNIQUE (id_execution, numero_ligne)
);

CREATE TABLE imports.anomalie_import (
    id_anomalie UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_execution UUID NOT NULL REFERENCES imports.execution_import(id_execution) ON DELETE CASCADE,
    id_import UUID NOT NULL REFERENCES imports.importation(id_import) ON DELETE CASCADE,
    id_ligne_import UUID REFERENCES imports.ligne_importation(id_ligne_import) ON DELETE CASCADE,
    code_anomalie VARCHAR(50) NOT NULL,
    gravite VARCHAR(15) NOT NULL CHECK (
        gravite IN ('BLOQUANTE','AVERTISSEMENT','INFORMATION')
    ),
    message TEXT NOT NULL,
    valeur_observee TEXT,
    nom_colonne VARCHAR(100),
    statut_resolution VARCHAR(25) NOT NULL DEFAULT 'OUVERTE',
    date_resolution TIMESTAMPTZ
);


CREATE TABLE imports.rapport_import (
    id_rapport              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_execution            UUID NOT NULL REFERENCES imports.execution_import(id_execution) ON DELETE CASCADE,
    id_import               UUID NOT NULL REFERENCES imports.importation(id_import) ON DELETE CASCADE,
    date_rapport            TIMESTAMPTZ NOT NULL DEFAULT now(),
    nb_lignes_lues          INTEGER NOT NULL DEFAULT 0,
    nb_lignes_valides       INTEGER NOT NULL DEFAULT 0,
    nb_lignes_erreur        INTEGER NOT NULL DEFAULT 0,
    nb_avertissements       INTEGER NOT NULL DEFAULT 0,
    decision_traitement     VARCHAR(30),
    resume                  TEXT
);

CREATE TABLE imports.version_soumission (
    id_version_soumission   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_import_origine       UUID NOT NULL REFERENCES imports.importation(id_import) ON DELETE RESTRICT,
    id_import_version       UUID NOT NULL REFERENCES imports.importation(id_import) ON DELETE RESTRICT,
    numero_version          INTEGER NOT NULL,
    motif                   TEXT,
    date_version            TIMESTAMPTZ NOT NULL DEFAULT now(),
    id_utilisateur          UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    UNIQUE (id_import_origine, numero_version)
);

-- Liaison note ← ligne d'import
ALTER TABLE grade.note
    ADD CONSTRAINT fk_note_ligne_import
    FOREIGN KEY (id_ligne_import) REFERENCES imports.ligne_importation(id_ligne_import) ON DELETE SET NULL;

ALTER TABLE imports.generation_modele
    ADD CONSTRAINT fk_generation_fichier
    FOREIGN KEY (id_fichier) REFERENCES imports.fichier_document(id_fichier) ON DELETE SET NULL;

-- ============================================================================
-- 8. SCHÉMA workflow (G07)
-- ============================================================================

CREATE TABLE workflow.campagne_saisie (
    id_campagne             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    libelle                 VARCHAR(150) NOT NULL,
    id_annee                UUID NOT NULL REFERENCES ref.annee_academique(id_annee) ON DELETE RESTRICT,
    date_ouverture          TIMESTAMPTZ NOT NULL,
    date_fermeture          TIMESTAMPTZ NOT NULL,
    id_departement          UUID REFERENCES ref.departement(id_departement) ON DELETE SET NULL,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'BROUILLON',
    id_responsable          UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    CHECK (date_ouverture < date_fermeture)
);

CREATE TABLE workflow.campagne_perimetre (
    id_campagne_perimetre   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_campagne             UUID NOT NULL REFERENCES workflow.campagne_saisie(id_campagne) ON DELETE CASCADE,
    type_perimetre          VARCHAR(20) NOT NULL,
    id_promotion            UUID REFERENCES ref.promotion(id_promotion) ON DELETE SET NULL,
    id_groupe               UUID REFERENCES ped.groupe_pedagogique(id_groupe) ON DELETE SET NULL,
    id_ec                   UUID REFERENCES ped.element_constitutif(id_ec) ON DELETE SET NULL,
    id_evaluation           UUID REFERENCES grade.evaluation(id_evaluation) ON DELETE SET NULL
);

CREATE TABLE workflow.deliberation (
    id_deliberation         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_annee                UUID NOT NULL REFERENCES ref.annee_academique(id_annee) ON DELETE RESTRICT,
    id_semestre             UUID REFERENCES ref.semestre(id_semestre) ON DELETE SET NULL,
    id_departement          UUID REFERENCES ref.departement(id_departement) ON DELETE SET NULL,
    type_session            VARCHAR(30),
    date_deliberation       DATE,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'BROUILLON'
);

CREATE TABLE workflow.participation_jury (
    id_participation        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_deliberation         UUID NOT NULL REFERENCES workflow.deliberation(id_deliberation) ON DELETE CASCADE,
    id_utilisateur          UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    fonction                VARCHAR(80),
    presence                BOOLEAN
);

CREATE TABLE workflow.decision_deliberation (
    id_decision             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_deliberation         UUID NOT NULL REFERENCES workflow.deliberation(id_deliberation) ON DELETE RESTRICT,
    id_inscription          UUID NOT NULL REFERENCES ped.inscription_pedagogique(id_inscription) ON DELETE RESTRICT,
    id_resultat_semestre    UUID REFERENCES grade.resultat_semestre(id_resultat_semestre) ON DELETE SET NULL,
    decision                VARCHAR(40) NOT NULL,
    motif                   TEXT,
    date_decision           TIMESTAMPTZ NOT NULL DEFAULT now(),
    auteur_saisie           UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL
);

CREATE TABLE workflow.modele_deliberation (
    id_modele_deliberation  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(50) NOT NULL,
    libelle                 VARCHAR(150) NOT NULL,
    version                 VARCHAR(20) NOT NULL,
    schema_affichage        JSONB NOT NULL,
    seuil_effectif          INTEGER,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF'
);

CREATE TABLE workflow.generation_deliberation (
    id_generation_deliberation UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_deliberation         UUID NOT NULL REFERENCES workflow.deliberation(id_deliberation) ON DELETE RESTRICT,
    id_modele_deliberation  UUID NOT NULL REFERENCES workflow.modele_deliberation(id_modele_deliberation) ON DELETE RESTRICT,
    id_fichier              UUID REFERENCES imports.fichier_document(id_fichier) ON DELETE SET NULL,
    effectif                INTEGER NOT NULL,
    options_affichage       JSONB,
    genere_par              UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    date_generation         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE workflow.demande_correction (
    id_demande_correction   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_import               UUID REFERENCES imports.importation(id_import) ON DELETE SET NULL,
    id_note                 UUID REFERENCES grade.note(id_note) ON DELETE SET NULL,
    id_demandeur            UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    motif                   TEXT NOT NULL,
    date_demande            TIMESTAMPTZ NOT NULL DEFAULT now(),
    statut                  VARCHAR(25) NOT NULL DEFAULT 'OUVERTE',
    id_decideur             UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    date_decision           TIMESTAMPTZ
);

CREATE TABLE workflow.autorisation_exceptionnelle (
    id_autorisation         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_campagne             UUID NOT NULL REFERENCES workflow.campagne_saisie(id_campagne) ON DELETE RESTRICT,
    id_utilisateur_concerne UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    id_autorisateur         UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    motif                   TEXT NOT NULL,
    date_debut              TIMESTAMPTZ NOT NULL,
    date_fin                TIMESTAMPTZ,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
);

-- ============================================================================
-- 9. SCHÉMA requests (G08)
-- ============================================================================

CREATE TABLE requests.type_demande (
    id_type_demande         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code                    VARCHAR(40) NOT NULL UNIQUE,
    libelle                 VARCHAR(120) NOT NULL,
    description             TEXT,
    pieces_obligatoires     JSONB,
    delai_cible             INTEGER,
    actif                   BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE requests.demande_etudiant (
    id_demande              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference_unique        VARCHAR(50) NOT NULL UNIQUE,
    id_etudiant             UUID NOT NULL REFERENCES iam.etudiant(id_etudiant) ON DELETE RESTRICT,
    id_type_demande         UUID NOT NULL REFERENCES requests.type_demande(id_type_demande) ON DELETE RESTRICT,
    objet                   VARCHAR(180) NOT NULL,
    description             TEXT,
    date_creation           TIMESTAMPTZ NOT NULL DEFAULT now(),
    canal                   VARCHAR(30),
    priorite                VARCHAR(20),
    statut_courant          VARCHAR(30) NOT NULL DEFAULT 'DEPOSEE',
    id_departement          UUID REFERENCES ref.departement(id_departement) ON DELETE SET NULL,
    id_annee                UUID REFERENCES ref.annee_academique(id_annee) ON DELETE SET NULL
);

CREATE TABLE requests.historique_statut_demande (
    id_historique_statut    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_demande              UUID NOT NULL REFERENCES requests.demande_etudiant(id_demande) ON DELETE CASCADE,
    ancien_statut           VARCHAR(30),
    nouveau_statut          VARCHAR(30) NOT NULL,
    date_changement         TIMESTAMPTZ NOT NULL DEFAULT now(),
    auteur_id               UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    motif                   TEXT
);

CREATE TABLE requests.echange_demande (
    id_echange              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_demande              UUID NOT NULL REFERENCES requests.demande_etudiant(id_demande) ON DELETE CASCADE,
    auteur_id               UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    contenu                 TEXT NOT NULL,
    date_envoi              TIMESTAMPTZ NOT NULL DEFAULT now(),
    visibilite_etudiant     BOOLEAN NOT NULL DEFAULT TRUE,
    type_echange            VARCHAR(30)
);

CREATE TABLE requests.piece_jointe_demande (
    id_piece_demande        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_demande              UUID NOT NULL REFERENCES requests.demande_etudiant(id_demande) ON DELETE CASCADE,
    id_fichier              UUID NOT NULL REFERENCES imports.fichier_document(id_fichier) ON DELETE RESTRICT,
    ajoute_par              UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    categorie_piece         VARCHAR(50),
    date_ajout              TIMESTAMPTZ NOT NULL DEFAULT now(),
    statut_verification     VARCHAR(25)
);

CREATE TABLE requests.decision_demande (
    id_decision_demande     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_demande              UUID NOT NULL REFERENCES requests.demande_etudiant(id_demande) ON DELETE RESTRICT,
    decideur_id             UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    decision                VARCHAR(30) NOT NULL,
    motif                   TEXT,
    date_decision           TIMESTAMPTZ NOT NULL DEFAULT now(),
    id_fichier              UUID REFERENCES imports.fichier_document(id_fichier) ON DELETE SET NULL
);

CREATE TABLE requests.notification (
    id_notification         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    destinataire_id         UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE CASCADE,
    id_demande              UUID REFERENCES requests.demande_etudiant(id_demande) ON DELETE CASCADE,
    canal                   VARCHAR(20) NOT NULL,
    contenu                 TEXT NOT NULL,
    date_creation           TIMESTAMPTZ NOT NULL DEFAULT now(),
    date_envoi              TIMESTAMPTZ,
    date_lecture            TIMESTAMPTZ,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'EN_ATTENTE'
);

-- ============================================================================
-- 10. SCHÉMA comms (G09)
-- ============================================================================

CREATE TABLE comms.espace_communication_departement (
    id_espace               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_departement          UUID NOT NULL REFERENCES ref.departement(id_departement) ON DELETE RESTRICT,
    libelle                 VARCHAR(120) NOT NULL,
    description             TEXT,
    type_espace             VARCHAR(30),
    date_creation           TIMESTAMPTZ NOT NULL DEFAULT now(),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF'
);

CREATE TABLE comms.message (
    id_message              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_espace               UUID NOT NULL REFERENCES comms.espace_communication_departement(id_espace) ON DELETE CASCADE,
    auteur_utilisateur_id   UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    contenu                 TEXT NOT NULL,
    date_envoi              TIMESTAMPTZ NOT NULL DEFAULT now(),
    id_message_parent       UUID REFERENCES comms.message(id_message) ON DELETE SET NULL,
    visibilite              VARCHAR(30),
    statut                  VARCHAR(20) NOT NULL DEFAULT 'PUBLIE'
);

CREATE TABLE comms.participation_espace (
    id_participation_espace UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_espace               UUID NOT NULL REFERENCES comms.espace_communication_departement(id_espace) ON DELETE CASCADE,
    id_utilisateur          UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE CASCADE,
    role_dans_espace        VARCHAR(30),
    date_entree             TIMESTAMPTZ NOT NULL DEFAULT now(),
    date_sortie             TIMESTAMPTZ,
    statut                  VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
    UNIQUE (id_espace, id_utilisateur)
);

-- ============================================================================
-- 11. SCHÉMA audit
-- ============================================================================

CREATE TABLE audit.journal_audit (
    id_audit                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_utilisateur          UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE SET NULL,
    action                  VARCHAR(80) NOT NULL,
    type_entite             VARCHAR(80) NOT NULL,
    id_entite               UUID,
    date_action             TIMESTAMPTZ NOT NULL DEFAULT now(),
    adresse_ip              INET,
    details                 JSONB
);

CREATE INDEX idx_audit_date ON audit.journal_audit(date_action);
CREATE INDEX idx_audit_entite ON audit.journal_audit(type_entite, id_entite);
CREATE INDEX idx_audit_utilisateur ON audit.journal_audit(id_utilisateur);

-- ============================================================================
-- 12. INDEX DE PERFORMANCE
-- ============================================================================

-- ref
CREATE INDEX idx_departement_etablissement ON ref.departement(id_etablissement);
CREATE INDEX idx_promotion_annee ON ref.promotion(id_annee);
CREATE INDEX idx_programme_filiere ON ref.programme_pedagogique(id_filiere);
CREATE INDEX idx_programme_classe ON ref.programme_pedagogique(id_classe);

-- iam
CREATE INDEX idx_personne_nom ON iam.personne(nom, prenoms);
CREATE INDEX idx_enseignant_matricule ON iam.enseignant(matricule_enseignant);

-- ped
CREATE INDEX idx_inscription_etudiant ON ped.inscription_pedagogique(id_etudiant);
CREATE INDEX idx_inscription_programme ON ped.inscription_pedagogique(id_programme);
CREATE INDEX idx_inscription_ec_inscription ON ped.inscription_ec(id_inscription);
CREATE INDEX idx_inscription_ec_ue_element ON ped.inscription_ec(id_ue_element);
CREATE INDEX idx_membre_groupe ON ped.membre_groupe_pedagogique(id_groupe);
CREATE INDEX idx_membre_inscription_ec ON ped.membre_groupe_pedagogique(id_inscription_ec);
CREATE INDEX idx_groupe_ue_element ON ped.groupe_pedagogique(id_ue_element);

-- teach
CREATE INDEX idx_affectation_enseignant ON teach.affectation_enseignement(id_enseignant);
CREATE INDEX idx_affectation_ue_element ON teach.affectation_enseignement(id_ue_element);
CREATE INDEX idx_seance_planifiee_dates ON teach.seance_planifiee(date_debut, date_fin);

-- grade
CREATE INDEX idx_note_tentative ON grade.note(id_tentative);
CREATE INDEX idx_note_statut ON grade.note(statut_note);
CREATE INDEX idx_evaluation_affectation ON grade.evaluation(id_affectation);
CREATE INDEX idx_tentative_inscription_ec ON grade.tentative_evaluation(id_inscription_ec);
CREATE INDEX idx_resultat_ec_inscription ON grade.resultat_ec(id_inscription_ec);

-- imports
CREATE INDEX idx_ligne_matricule ON imports.ligne_importation(matricule_saisi);
CREATE INDEX idx_import_statut ON imports.importation(statut_global);
CREATE INDEX idx_anomalie_gravite ON imports.anomalie_import(gravite);
CREATE INDEX idx_fichier_empreinte ON imports.fichier_document(empreinte_sha256);

-- workflow
CREATE INDEX idx_campagne_dates ON workflow.campagne_saisie(date_ouverture, date_fermeture);
CREATE INDEX idx_decision_inscription ON workflow.decision_deliberation(id_inscription);

-- requests
CREATE INDEX idx_demande_etudiant ON requests.demande_etudiant(id_etudiant);
CREATE INDEX idx_demande_statut ON requests.demande_etudiant(statut_courant);

-- ============================================================================
-- 13. AUDIT, CONTRAINTES COMPLÉMENTAIRES ET VUES
-- ============================================================================

-- ============================================================================

-- ============================================================================
-- 15. COMMENTAIRES
-- ============================================================================

COMMENT ON SCHEMA ref IS 'G01 - Référentiel institutionnel et structure académique';
COMMENT ON SCHEMA ped IS 'G02 - Maquettes pédagogiques, inscriptions et groupes mixtes';
COMMENT ON SCHEMA iam IS 'G03 - Identités, comptes, rôles et habilitations';
COMMENT ON SCHEMA teach IS 'G04 - Affectations, salles, emplois du temps et cahier de textes';
COMMENT ON SCHEMA grade IS 'G05 - Évaluations, notes, tentatives et résultats versionnés';
COMMENT ON SCHEMA imports IS 'G06 - Modèles, fichiers, imports, anomalies et rapports';
COMMENT ON SCHEMA workflow IS 'G07 - Campagnes, validations, délibérations et décisions';
COMMENT ON SCHEMA requests IS 'G08 - Demandes et réclamations étudiantes';
COMMENT ON SCHEMA comms IS 'G09 - Communication départementale';
COMMENT ON SCHEMA audit IS 'Journal d''audit transversal append-only';

COMMENT ON COLUMN ped.ue_element.coefficient_ec IS 'Coefficient distinct des crédits (exigence réunion 23/11/2026)';
COMMENT ON COLUMN ped.groupe_pedagogique.type_groupe IS 'NORMAL ou MIXTE — groupes inter-classes autorisés';
COMMENT ON COLUMN grade.note.valeur IS 'NUMERIC pour précision exacte des notes (jamais FLOAT)';



-- ============================================================================
-- 13.1 COMPLÉMENTS AU MODÈLE V4.1 ET INTÉGRITÉ RÉFÉRENTIELLE
-- ============================================================================

-- Entités présentes dans le dictionnaire V4.1 mais absentes du script V1.0.
CREATE TABLE requests.modele_demande (
    id_modele_demande UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_type_demande UUID NOT NULL REFERENCES requests.type_demande(id_type_demande) ON DELETE RESTRICT,
    version VARCHAR(20) NOT NULL,
    champs_requis JSONB,
    pieces_requises JSONB,
    actif BOOLEAN NOT NULL DEFAULT TRUE,
    date_effet_debut DATE,
    date_effet_fin DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_modele_demande_version UNIQUE (id_type_demande, version),
    CONSTRAINT ck_modele_demande_dates CHECK (date_effet_fin IS NULL OR date_effet_debut IS NULL OR date_effet_debut <= date_effet_fin)
);

CREATE TABLE requests.affectation_demande (
    id_affectation_demande UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_demande UUID NOT NULL REFERENCES requests.demande_etudiant(id_demande) ON DELETE RESTRICT,
    id_utilisateur UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    date_affectation TIMESTAMPTZ NOT NULL DEFAULT now(),
    affecte_par UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    role_traitement VARCHAR(40),
    date_fin TIMESTAMPTZ,
    CONSTRAINT ck_affectation_demande_dates CHECK (date_fin IS NULL OR date_fin >= date_affectation)
);

CREATE TABLE requests.accuse_reception (
    id_accuse UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_demande UUID NOT NULL REFERENCES requests.demande_etudiant(id_demande) ON DELETE RESTRICT,
    date_emission TIMESTAMPTZ NOT NULL DEFAULT now(),
    canal VARCHAR(30),
    reference_accuse VARCHAR(80),
    id_fichier UUID REFERENCES imports.fichier_document(id_fichier) ON DELETE RESTRICT,
    statut_envoi VARCHAR(20)
);

CREATE TABLE requests.verification_piece (
    id_verification UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_piece_demande UUID NOT NULL REFERENCES requests.piece_jointe_demande(id_piece_demande) ON DELETE RESTRICT,
    verificateur_id UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    date_verification TIMESTAMPTZ NOT NULL DEFAULT now(),
    resultat VARCHAR(30) NOT NULL,
    commentaire TEXT
);

CREATE TABLE workflow.validation (
    id_validation UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type_objet VARCHAR(30) NOT NULL,
    objet_id UUID NOT NULL,
    id_utilisateur UUID NOT NULL REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    date_validation TIMESTAMPTZ NOT NULL DEFAULT now(),
    decision VARCHAR(25) NOT NULL,
    commentaire TEXT,
    reference_etape VARCHAR(50),
    version_objet INTEGER,
    CONSTRAINT ck_validation_version CHECK (version_objet IS NULL OR version_objet > 0)
);
COMMENT ON TABLE workflow.validation IS
'Validation générique issue du dictionnaire V4.1. La cible polymorphe (type_objet, objet_id) ne bénéficie pas d’une FK SQL ; le backend doit vérifier la cible. Préférer une table spécialisée si le périmètre se stabilise.';

CREATE TABLE workflow.releve_notes (
    id_releve UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    id_inscription UUID NOT NULL REFERENCES ped.inscription_pedagogique(id_inscription) ON DELETE RESTRICT,
    id_resultat_semestre UUID REFERENCES grade.resultat_semestre(id_resultat_semestre) ON DELETE RESTRICT,
    type_releve VARCHAR(30) NOT NULL,
    numero_version INTEGER NOT NULL,
    id_fichier UUID NOT NULL REFERENCES imports.fichier_document(id_fichier) ON DELETE RESTRICT,
    date_generation TIMESTAMPTZ NOT NULL DEFAULT now(),
    statut VARCHAR(25) NOT NULL DEFAULT 'GENERE',
    publie_par UUID REFERENCES iam.utilisateur(id_utilisateur) ON DELETE RESTRICT,
    date_publication TIMESTAMPTZ,
    CONSTRAINT uq_releve_version UNIQUE (id_inscription, type_releve, numero_version),
    CONSTRAINT ck_releve_version CHECK (numero_version > 0),
    CONSTRAINT ck_releve_publication CHECK (
        (date_publication IS NULL AND publie_par IS NULL)
        OR (date_publication IS NOT NULL AND publie_par IS NOT NULL)
    )
);

-- Colonnes de cohérence manquantes ou insuffisantes dans V1.0.
ALTER TABLE grade.note
    ADD COLUMN id_inscription_ec UUID,
    ADD COLUMN id_evaluation UUID;

ALTER TABLE grade.resultat_ec
    ADD COLUMN mcc NUMERIC(7,3),
    ADD COLUMN nef NUMERIC(7,3),
    ADD COLUMN id_regle UUID REFERENCES grade.regle_calcul(id_regle) ON DELETE RESTRICT;

ALTER TABLE grade.resultat_ue
    ADD COLUMN id_programme UUID,
    ADD COLUMN id_regle UUID REFERENCES grade.regle_calcul(id_regle) ON DELETE RESTRICT;

ALTER TABLE grade.resultat_semestre
    DROP COLUMN decision_jury;

-- Références composites : empêchent les résultats d'une UE étrangère au programme
-- de l'inscription, et les notes rattachées à une mauvaise tentative/évaluation.
ALTER TABLE ped.inscription_pedagogique
    ADD CONSTRAINT uq_inscription_programme UNIQUE (id_inscription, id_programme);

ALTER TABLE ped.programme_ue
    ADD CONSTRAINT uq_programme_ue_programme UNIQUE (id_programme_ue, id_programme);

ALTER TABLE grade.resultat_ue
    ADD CONSTRAINT fk_resultat_ue_inscription_programme
        FOREIGN KEY (id_inscription, id_programme)
        REFERENCES ped.inscription_pedagogique(id_inscription, id_programme)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_resultat_ue_programme_ue
        FOREIGN KEY (id_programme_ue, id_programme)
        REFERENCES ped.programme_ue(id_programme_ue, id_programme)
        ON DELETE RESTRICT,
    ADD CONSTRAINT ck_resultat_ue_version CHECK (version_resultat > 0);

ALTER TABLE grade.tentative_evaluation
    ADD CONSTRAINT uq_tentative_contexte UNIQUE (id_tentative, id_evaluation, id_inscription_ec);

ALTER TABLE grade.composante_evaluation
    ADD CONSTRAINT uq_composante_evaluation UNIQUE (id_composante, id_evaluation);

ALTER TABLE grade.note
    ALTER COLUMN id_inscription_ec SET NOT NULL,
    ALTER COLUMN id_evaluation SET NOT NULL,
    ADD CONSTRAINT fk_note_tentative_contexte
        FOREIGN KEY (id_tentative, id_evaluation, id_inscription_ec)
        REFERENCES grade.tentative_evaluation(id_tentative, id_evaluation, id_inscription_ec)
        ON DELETE RESTRICT,
    ADD CONSTRAINT fk_note_composante_evaluation
        FOREIGN KEY (id_composante, id_evaluation)
        REFERENCES grade.composante_evaluation(id_composante, id_evaluation)
        ON DELETE RESTRICT,
    ADD CONSTRAINT ck_note_valeur_non_negative CHECK (valeur IS NULL OR valeur >= 0);

-- L'identifiant du programme devient obligatoire pour un résultat UE.
ALTER TABLE grade.resultat_ue
    ALTER COLUMN id_programme SET NOT NULL;

-- Une génération de modèle destinée à la saisie de notes doit être liée à une
-- affectation et à une évaluation précises (V4.1).
ALTER TABLE imports.generation_modele
    ALTER COLUMN id_affectation SET NOT NULL,
    ALTER COLUMN id_evaluation SET NOT NULL;

ALTER TABLE grade.note
    ALTER COLUMN id_utilisateur_saisie SET NOT NULL;
ALTER TABLE workflow.campagne_saisie
    ALTER COLUMN id_responsable SET NOT NULL;
ALTER TABLE workflow.decision_deliberation
    ALTER COLUMN auteur_saisie SET NOT NULL;
ALTER TABLE workflow.generation_deliberation
    ALTER COLUMN id_fichier SET NOT NULL,
    ALTER COLUMN genere_par SET NOT NULL;
ALTER TABLE requests.piece_jointe_demande
    ALTER COLUMN ajoute_par SET NOT NULL;
ALTER TABLE teach.seance_realisee
    ALTER COLUMN saisi_par SET NOT NULL;
ALTER TABLE teach.cahier_texte
    ALTER COLUMN responsable_saisie SET NOT NULL;
ALTER TABLE teach.entree_cahier_texte
    ALTER COLUMN auteur_id SET NOT NULL;
ALTER TABLE teach.indisponibilite
    ALTER COLUMN auteur_id SET NOT NULL;

-- Les versions de résultats ne doivent pas se confondre.
CREATE UNIQUE INDEX uq_resultat_ec_version
    ON grade.resultat_ec(id_inscription_ec, version_resultat);
CREATE UNIQUE INDEX uq_resultat_ue_version
    ON grade.resultat_ue(id_inscription, id_programme_ue, version_resultat);
CREATE UNIQUE INDEX uq_resultat_semestre_version
    ON grade.resultat_semestre(id_inscription, id_semestre, version_resultat);

ALTER TABLE grade.resultat_ec
    ADD CONSTRAINT ck_resultat_ec_version CHECK (version_resultat > 0);

ALTER TABLE grade.composante_evaluation
    ADD CONSTRAINT ck_composante_bareme CHECK (bareme IS NULL OR bareme > 0),
    ADD CONSTRAINT ck_composante_poids CHECK (poids IS NULL OR poids >= 0);

ALTER TABLE grade.regle_calcul
    ADD CONSTRAINT uq_regle_calcul_version UNIQUE (code, version),
    ADD CONSTRAINT ck_regle_calcul_dates CHECK (date_effet_fin IS NULL OR date_effet_debut IS NULL OR date_effet_debut <= date_effet_fin);
ALTER TABLE grade.resultat_semestre
    ADD CONSTRAINT ck_resultat_semestre_version CHECK (version_resultat > 0),
    ADD CONSTRAINT uq_resultat_semestre_contexte UNIQUE (id_resultat_semestre, id_inscription);

ALTER TABLE workflow.decision_deliberation
    ADD CONSTRAINT fk_decision_resultat_inscription
        FOREIGN KEY (id_resultat_semestre, id_inscription)
        REFERENCES grade.resultat_semestre(id_resultat_semestre, id_inscription)
        ON DELETE RESTRICT,
    ADD CONSTRAINT uq_decision_deliberation_inscription
        UNIQUE (id_deliberation, id_inscription);

ALTER TABLE workflow.releve_notes
    ADD CONSTRAINT fk_releve_resultat_inscription
        FOREIGN KEY (id_resultat_semestre, id_inscription)
        REFERENCES grade.resultat_semestre(id_resultat_semestre, id_inscription)
        ON DELETE RESTRICT;

ALTER TABLE workflow.participation_jury
    ADD CONSTRAINT uq_participation_jury_membre UNIQUE (id_deliberation, id_utilisateur);

-- Compléments de contraintes sur les dates, quantités et valeurs.
ALTER TABLE ref.annee_academique
    ADD CONSTRAINT ck_annee_dates CHECK (date_debut IS NULL OR date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE ref.semestre
    ADD CONSTRAINT ck_semestre_dates CHECK (date_debut IS NULL OR date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE ref.programme_pedagogique
    ALTER COLUMN id_filiere SET NOT NULL,
    ALTER COLUMN id_classe SET NOT NULL;
ALTER TABLE ref.programme_pedagogique
    ADD CONSTRAINT uq_programme_version UNIQUE NULLS NOT DISTINCT
        (id_filiere, id_classe, id_parcours, version);
-- Pas d'unicité forcée sur (classe, année, parcours) à ce stade :
-- le dictionnaire V4.1 signale que plusieurs cohortes parallèles restent possibles.
ALTER TABLE ped.programme_ue
    ADD CONSTRAINT ck_programme_ue_credits CHECK (credits_ue IS NULL OR credits_ue >= 0);
ALTER TABLE ped.ue_element
    ADD CONSTRAINT ck_ue_element_coeff CHECK (coefficient_ec IS NULL OR coefficient_ec >= 0),
    ADD CONSTRAINT ck_ue_element_credits CHECK (credits_ec IS NULL OR credits_ec >= 0),
    ADD CONSTRAINT ck_ue_element_volumes CHECK (
        COALESCE(volume_cm,0) >= 0 AND COALESCE(volume_td,0) >= 0
        AND COALESCE(volume_tp,0) >= 0 AND COALESCE(volume_te,0) >= 0
        AND (volume_total_affiche IS NULL OR volume_total_affiche >= 0)
    );
ALTER TABLE ped.inscription_ec
    ADD CONSTRAINT ck_inscription_ec_dates CHECK (date_fin IS NULL OR date_debut IS NULL OR date_debut <= date_fin);
ALTER TABLE ped.membre_groupe_pedagogique
    DROP CONSTRAINT IF EXISTS membre_groupe_pedagogique_id_groupe_id_inscription_ec_key;
ALTER TABLE ped.membre_groupe_pedagogique
    ADD CONSTRAINT ck_membre_groupe_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
DROP INDEX IF EXISTS iam.uq_utilisateur_role_dept;
ALTER TABLE iam.utilisateur_role
    ADD CONSTRAINT ck_utilisateur_role_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE iam.intervention_departement
    ADD CONSTRAINT ck_intervention_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE iam.responsabilite_departement
    ADD CONSTRAINT ck_responsabilite_dept_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE iam.responsabilite_pedagogique
    ADD CONSTRAINT ck_responsabilite_pedago_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE teach.affectation_salle_departement
    ADD CONSTRAINT ck_affectation_salle_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE teach.affectation_enseignement
    ADD CONSTRAINT ck_affectation_enseignement_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE teach.salle_equipement
    ADD CONSTRAINT ck_salle_equipement_quantite CHECK (quantite > 0);
ALTER TABLE teach.reservation_salle
    ADD CONSTRAINT ck_reservation_salle_dates CHECK (debut < fin);
ALTER TABLE imports.fichier_document
    ADD CONSTRAINT uq_fichier_nom_stockage UNIQUE (nom_stockage),
    ADD CONSTRAINT ck_fichier_taille CHECK (taille_octets IS NULL OR taille_octets >= 0),
    ADD CONSTRAINT ck_fichier_sha256 CHECK (empreinte_sha256 ~ '^[0-9A-Fa-f]{64}$');
ALTER TABLE imports.execution_import
    ADD CONSTRAINT ck_execution_numero CHECK (numero_execution > 0);
ALTER TABLE imports.ligne_importation
    ADD CONSTRAINT ck_ligne_import_numero CHECK (numero_ligne > 0);
ALTER TABLE imports.rapport_import
    ADD CONSTRAINT ck_rapport_compteurs CHECK (
        nb_lignes_lues >= 0 AND nb_lignes_valides >= 0 AND nb_lignes_erreur >= 0 AND nb_avertissements >= 0
        AND nb_lignes_valides <= nb_lignes_lues
        AND nb_lignes_erreur <= nb_lignes_lues
    );
ALTER TABLE workflow.campagne_saisie
    ADD CONSTRAINT ck_campagne_dates CHECK (date_ouverture < date_fermeture);
ALTER TABLE workflow.autorisation_exceptionnelle
    ADD CONSTRAINT ck_autorisation_dates CHECK (date_fin IS NULL OR date_debut <= date_fin);
ALTER TABLE requests.demande_etudiant
    ADD CONSTRAINT ck_demande_priorite_non_vide CHECK (priorite IS NULL OR length(trim(priorite)) > 0);
ALTER TABLE comms.participation_espace
    DROP CONSTRAINT IF EXISTS participation_espace_id_espace_id_utilisateur_key;
ALTER TABLE comms.participation_espace
    ADD CONSTRAINT ck_participation_dates CHECK (date_sortie IS NULL OR date_entree <= date_sortie);

-- Périmètre de campagne : une ligne représente une cible principale. Les combinaisons
-- de dimensions se font par plusieurs lignes, sans FK polymorphe.
ALTER TABLE workflow.campagne_perimetre
    ADD CONSTRAINT ck_campagne_perimetre_cible CHECK (
        (type_perimetre = 'PROMOTION' AND id_promotion IS NOT NULL AND id_groupe IS NULL AND id_ec IS NULL AND id_evaluation IS NULL)
        OR (type_perimetre = 'GROUPE' AND id_promotion IS NULL AND id_groupe IS NOT NULL AND id_ec IS NULL AND id_evaluation IS NULL)
        OR (type_perimetre = 'EC' AND id_promotion IS NULL AND id_groupe IS NULL AND id_ec IS NOT NULL AND id_evaluation IS NULL)
        OR (type_perimetre = 'EVALUATION' AND id_promotion IS NULL AND id_groupe IS NULL AND id_ec IS NULL AND id_evaluation IS NOT NULL)
    );
CREATE UNIQUE INDEX uq_campagne_perimetre_cible
    ON workflow.campagne_perimetre (
        id_campagne,
        COALESCE(id_promotion, '00000000-0000-0000-0000-000000000000'::uuid),
        COALESCE(id_groupe, '00000000-0000-0000-0000-000000000000'::uuid),
        COALESCE(id_ec, '00000000-0000-0000-0000-000000000000'::uuid),
        COALESCE(id_evaluation, '00000000-0000-0000-0000-000000000000'::uuid)
    );

ALTER TABLE workflow.demande_correction
    ADD CONSTRAINT ck_demande_correction_cible CHECK (id_import IS NOT NULL OR id_note IS NOT NULL),
    ADD CONSTRAINT ck_demande_correction_decision CHECK (
        (date_decision IS NULL AND id_decideur IS NULL)
        OR (date_decision IS NOT NULL AND id_decideur IS NOT NULL)
    );
ALTER TABLE imports.version_soumission
    ADD CONSTRAINT ck_version_soumission_distincte CHECK (id_import_origine <> id_import_version);

-- Lien de génération vers campagne, absent dans le DDL initial.
ALTER TABLE imports.generation_modele
    ADD CONSTRAINT fk_generation_campagne
        FOREIGN KEY (id_campagne) REFERENCES workflow.campagne_saisie(id_campagne) ON DELETE RESTRICT;

ALTER TABLE imports.execution_import
    ADD CONSTRAINT uq_execution_import_contexte UNIQUE (id_execution, id_import);

ALTER TABLE imports.anomalie_import
    ADD CONSTRAINT fk_anomalie_execution_import
        FOREIGN KEY (id_execution, id_import)
        REFERENCES imports.execution_import(id_execution, id_import)
        ON DELETE CASCADE;

ALTER TABLE imports.rapport_import
    ADD CONSTRAINT fk_rapport_execution_import
        FOREIGN KEY (id_execution, id_import)
        REFERENCES imports.execution_import(id_execution, id_import)
        ON DELETE CASCADE;

ALTER TABLE imports.ligne_importation
    ADD CONSTRAINT uq_ligne_execution UNIQUE (id_ligne_import, id_execution);

ALTER TABLE imports.anomalie_import
    ADD CONSTRAINT fk_anomalie_ligne_execution
        FOREIGN KEY (id_ligne_import, id_execution)
        REFERENCES imports.ligne_importation(id_ligne_import, id_execution)
        ON DELETE CASCADE;

-- Le rattachement de l'évaluation à son affectation et le lien tentative/inscription
-- sont contrôlés par triggers, car le contexte est réparti sur plusieurs tables.

-- Un fil de discussion ne peut pas répondre à un message d'un autre espace.
ALTER TABLE comms.message
    ADD CONSTRAINT uq_message_espace UNIQUE (id_message, id_espace),
    ADD CONSTRAINT fk_message_parent_meme_espace
        FOREIGN KEY (id_message_parent, id_espace)
        REFERENCES comms.message(id_message, id_espace)
        ON DELETE RESTRICT;

-- ============================================================================
-- 13.2 CONTRÔLES DE COHÉRENCE MÉTIER TRANSVERSAUX
-- ============================================================================

CREATE OR REPLACE FUNCTION ped.fn_verifier_inscription_pedagogique()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_classe_promotion UUID;
    v_parcours_promotion UUID;
    v_classe_programme UUID;
    v_parcours_programme UUID;
    v_annee_promotion UUID;
BEGIN
    SELECT p.id_classe, p.id_parcours, p.id_annee
      INTO v_classe_promotion, v_parcours_promotion, v_annee_promotion
      FROM ref.promotion p WHERE p.id_promotion = NEW.id_promotion;

    SELECT pp.id_classe, pp.id_parcours
      INTO v_classe_programme, v_parcours_programme
      FROM ref.programme_pedagogique pp WHERE pp.id_programme = NEW.id_programme;

    IF v_classe_promotion IS DISTINCT FROM v_classe_programme
       OR v_parcours_promotion IS DISTINCT FROM v_parcours_programme THEN
        RAISE EXCEPTION 'La promotion et le programme pédagogique ne correspondent pas.';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_inscription_pedagogique
BEFORE INSERT OR UPDATE OF id_promotion, id_programme
ON ped.inscription_pedagogique
FOR EACH ROW EXECUTE FUNCTION ped.fn_verifier_inscription_pedagogique();

CREATE OR REPLACE FUNCTION ped.fn_verifier_inscription_ec()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_programme_inscription UUID;
    v_programme_ue UUID;
BEGIN
    SELECT ip.id_programme INTO v_programme_inscription
      FROM ped.inscription_pedagogique ip WHERE ip.id_inscription = NEW.id_inscription;
    SELECT pu.id_programme INTO v_programme_ue
      FROM ped.ue_element uel
      JOIN ped.programme_ue pu ON pu.id_programme_ue = uel.id_programme_ue
     WHERE uel.id_ue_element = NEW.id_ue_element;
    IF v_programme_inscription IS DISTINCT FROM v_programme_ue THEN
        RAISE EXCEPTION 'L''EC inscrit ne fait pas partie de la version de programme de l''inscription.';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_inscription_ec
BEFORE INSERT OR UPDATE OF id_inscription, id_ue_element
ON ped.inscription_ec
FOR EACH ROW EXECUTE FUNCTION ped.fn_verifier_inscription_ec();

CREATE OR REPLACE FUNCTION ped.fn_verifier_membre_groupe()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_groupe_ec UUID;
    v_inscription_ec UUID;
BEGIN
    SELECT g.id_ue_element INTO v_groupe_ec
      FROM ped.groupe_pedagogique g WHERE g.id_groupe = NEW.id_groupe;
    SELECT ie.id_ue_element INTO v_inscription_ec
      FROM ped.inscription_ec ie WHERE ie.id_inscription_ec = NEW.id_inscription_ec;
    IF v_groupe_ec IS DISTINCT FROM v_inscription_ec THEN
        RAISE EXCEPTION 'Le membre et le groupe pédagogique ne portent pas sur le même EC de programme.';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_membre_groupe
BEFORE INSERT OR UPDATE OF id_groupe, id_inscription_ec
ON ped.membre_groupe_pedagogique
FOR EACH ROW EXECUTE FUNCTION ped.fn_verifier_membre_groupe();

CREATE OR REPLACE FUNCTION teach.fn_verifier_affectation_enseignement()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_groupe_ec UUID;
BEGIN
    IF NEW.id_groupe IS NOT NULL THEN
        SELECT g.id_ue_element INTO v_groupe_ec
          FROM ped.groupe_pedagogique g WHERE g.id_groupe = NEW.id_groupe;
        IF v_groupe_ec IS DISTINCT FROM NEW.id_ue_element THEN
            RAISE EXCEPTION 'Le groupe ciblé ne correspond pas à l''EC de l''affectation.';
        END IF;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_affectation_enseignement
BEFORE INSERT OR UPDATE OF id_groupe, id_ue_element
ON teach.affectation_enseignement
FOR EACH ROW EXECUTE FUNCTION teach.fn_verifier_affectation_enseignement();

CREATE OR REPLACE FUNCTION teach.fn_verifier_seance_planifiee()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_affectation_groupe UUID;
    v_emploi_groupe UUID;
BEGIN
    SELECT ae.id_groupe INTO v_affectation_groupe
      FROM teach.affectation_enseignement ae
     WHERE ae.id_affectation = NEW.id_affectation;

    SELECT et.id_groupe INTO v_emploi_groupe
      FROM teach.emploi_temps et
     WHERE et.id_emploi_temps = NEW.id_emploi_temps;

    IF v_affectation_groupe IS NOT NULL AND v_emploi_groupe IS NOT NULL
       AND v_affectation_groupe IS DISTINCT FROM v_emploi_groupe THEN
        RAISE EXCEPTION 'Le groupe du planning ne correspond pas au groupe de l''affectation.';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_seance_planifiee
BEFORE INSERT OR UPDATE OF id_affectation
ON teach.seance_planifiee
FOR EACH ROW EXECUTE FUNCTION teach.fn_verifier_seance_planifiee();

CREATE OR REPLACE FUNCTION teach.fn_verifier_seance_realisee()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_affectation_planifiee UUID;
BEGIN
    IF NEW.id_seance IS NOT NULL THEN
        SELECT id_affectation INTO v_affectation_planifiee
          FROM teach.seance_planifiee WHERE id_seance = NEW.id_seance;
        IF v_affectation_planifiee IS DISTINCT FROM NEW.id_affectation THEN
            RAISE EXCEPTION 'La séance réalisée et la séance planifiée ne correspondent pas à la même affectation.';
        END IF;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_seance_realisee
BEFORE INSERT OR UPDATE OF id_seance, id_affectation
ON teach.seance_realisee
FOR EACH ROW EXECUTE FUNCTION teach.fn_verifier_seance_realisee();

CREATE OR REPLACE FUNCTION teach.fn_verifier_cahier_texte()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_annee_semestre UUID;
    v_annee_groupe UUID;
    v_ec_affectation UUID;
    v_ec_groupe UUID;
    v_semestre_groupe UUID;
BEGIN
    IF NEW.id_semestre IS NOT NULL THEN
        SELECT id_annee INTO v_annee_semestre
          FROM ref.semestre WHERE id_semestre = NEW.id_semestre;
        IF v_annee_semestre IS DISTINCT FROM NEW.id_annee THEN
            RAISE EXCEPTION 'Le semestre ne relève pas de l''année du cahier de textes.';
        END IF;
    END IF;

    IF NEW.id_groupe IS NOT NULL THEN
        SELECT id_ue_element, id_annee, id_semestre
          INTO v_ec_groupe, v_annee_groupe, v_semestre_groupe
          FROM ped.groupe_pedagogique WHERE id_groupe = NEW.id_groupe;
        SELECT id_ue_element INTO v_ec_affectation
          FROM teach.affectation_enseignement WHERE id_affectation = NEW.id_affectation;
        IF v_ec_groupe IS DISTINCT FROM v_ec_affectation THEN
            RAISE EXCEPTION 'Le groupe du cahier de textes ne correspond pas à l''EC de l''affectation.';
        END IF;
        IF v_annee_groupe IS DISTINCT FROM NEW.id_annee THEN
            RAISE EXCEPTION 'Le groupe du cahier de textes ne relève pas de la même année.';
        END IF;
        IF NEW.id_semestre IS NOT NULL AND v_semestre_groupe IS NOT NULL
           AND NEW.id_semestre IS DISTINCT FROM v_semestre_groupe THEN
            RAISE EXCEPTION 'Le groupe et le cahier de textes ne relèvent pas du même semestre.';
        END IF;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_cahier_texte
BEFORE INSERT OR UPDATE OF id_affectation, id_groupe, id_annee, id_semestre
ON teach.cahier_texte
FOR EACH ROW EXECUTE FUNCTION teach.fn_verifier_cahier_texte();

CREATE OR REPLACE FUNCTION teach.fn_verifier_entree_cahier_texte()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_affectation_cahier UUID;
    v_affectation_seance UUID;
BEGIN
    IF NEW.id_seance_realisee IS NOT NULL THEN
        SELECT id_affectation INTO v_affectation_cahier
          FROM teach.cahier_texte WHERE id_cahier = NEW.id_cahier;
        SELECT id_affectation INTO v_affectation_seance
          FROM teach.seance_realisee WHERE id_seance_realisee = NEW.id_seance_realisee;
        IF v_affectation_cahier IS DISTINCT FROM v_affectation_seance THEN
            RAISE EXCEPTION 'La séance réalisée et le cahier de textes ne correspondent pas à la même affectation.';
        END IF;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_entree_cahier_texte
BEFORE INSERT OR UPDATE OF id_cahier, id_seance_realisee
ON teach.entree_cahier_texte
FOR EACH ROW EXECUTE FUNCTION teach.fn_verifier_entree_cahier_texte();

CREATE OR REPLACE FUNCTION grade.fn_verifier_tentative_evaluation()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_ec_affectation UUID;
    v_ec_inscription UUID;
BEGIN
    SELECT ae.id_ue_element INTO v_ec_affectation
      FROM teach.affectation_enseignement ae
      WHERE ae.id_affectation = (
          SELECT ev.id_affectation FROM grade.evaluation ev WHERE ev.id_evaluation = NEW.id_evaluation
      );
    SELECT ie.id_ue_element INTO v_ec_inscription
      FROM ped.inscription_ec ie WHERE ie.id_inscription_ec = NEW.id_inscription_ec;
    IF v_ec_affectation IS DISTINCT FROM v_ec_inscription THEN
        RAISE EXCEPTION 'La tentative concerne une inscription EC différente de celle de l''évaluation.';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_tentative_evaluation
BEFORE INSERT OR UPDATE OF id_inscription_ec, id_evaluation
ON grade.tentative_evaluation
FOR EACH ROW EXECUTE FUNCTION grade.fn_verifier_tentative_evaluation();

CREATE OR REPLACE FUNCTION grade.fn_verifier_note()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_bareme NUMERIC(6,2);
BEGIN
    SELECT COALESCE(ce.bareme, ev.bareme)
      INTO v_bareme
      FROM grade.evaluation ev
      LEFT JOIN grade.composante_evaluation ce
        ON ce.id_evaluation = ev.id_evaluation
       AND ce.id_composante = NEW.id_composante
     WHERE ev.id_evaluation = NEW.id_evaluation;
    IF NEW.valeur IS NOT NULL AND NEW.valeur > v_bareme THEN
        RAISE EXCEPTION 'La note (%) dépasse le barème applicable (%).', NEW.valeur, v_bareme;
    END IF;
    IF NEW.valeur IS NULL AND NEW.statut_note = 'NOTEE' THEN
        RAISE EXCEPTION 'Une note au statut NOTEE doit posséder une valeur numérique.';
    END IF;
    IF NEW.id_composante IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM grade.composante_evaluation ce
         WHERE ce.id_composante = NEW.id_composante
           AND ce.id_evaluation = NEW.id_evaluation
    ) THEN
        RAISE EXCEPTION 'La composante ne dépend pas de l''évaluation indiquée.';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_note
BEFORE INSERT OR UPDATE OF id_tentative, id_evaluation, id_inscription_ec, id_composante, valeur, statut_note
ON grade.note
FOR EACH ROW EXECUTE FUNCTION grade.fn_verifier_note();

CREATE OR REPLACE FUNCTION grade.fn_verifier_resultat_semestre()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_annee_inscription UUID;
    v_annee_semestre UUID;
BEGIN
    SELECT pr.id_annee INTO v_annee_inscription
      FROM ped.inscription_pedagogique ip
      JOIN ref.promotion pr ON pr.id_promotion = ip.id_promotion
     WHERE ip.id_inscription = NEW.id_inscription;
    SELECT s.id_annee INTO v_annee_semestre
      FROM ref.semestre s WHERE s.id_semestre = NEW.id_semestre;
    IF v_annee_inscription IS DISTINCT FROM v_annee_semestre THEN
        RAISE EXCEPTION 'Le semestre du résultat ne correspond pas à l''année de la promotion inscrite.';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_verifier_resultat_semestre
BEFORE INSERT OR UPDATE OF id_inscription, id_semestre
ON grade.resultat_semestre
FOR EACH ROW EXECUTE FUNCTION grade.fn_verifier_resultat_semestre();

-- ============================================================================
-- 13.3 HISTORISATION DES DEMANDES ET OPÉRATIONS TRANSACTIONNELLES
-- ============================================================================

CREATE OR REPLACE FUNCTION requests.fn_initialiser_historique_demande()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO requests.historique_statut_demande
        (id_demande, ancien_statut, nouveau_statut, date_changement, auteur_id, motif)
    VALUES
        (NEW.id_demande, NULL, NEW.statut_courant, NEW.date_creation, NULL, 'Création initiale de la demande');
    RETURN NEW;
END $$;

CREATE TRIGGER trg_initialiser_historique_demande
AFTER INSERT ON requests.demande_etudiant
FOR EACH ROW EXECUTE FUNCTION requests.fn_initialiser_historique_demande();

CREATE OR REPLACE FUNCTION requests.fn_historiser_changement_statut()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_actor UUID;
    v_reason TEXT;
BEGIN
    IF NEW.statut_courant IS DISTINCT FROM OLD.statut_courant THEN
        v_actor := NULLIF(current_setting('app.user_id', TRUE), '')::UUID;
        v_reason := NULLIF(current_setting('app.change_reason', TRUE), '');
        IF v_actor IS NULL THEN
            RAISE EXCEPTION 'La transition de statut doit être attribuée à un utilisateur via app.user_id.';
        END IF;
        INSERT INTO requests.historique_statut_demande
            (id_demande, ancien_statut, nouveau_statut, date_changement, auteur_id, motif)
        VALUES
            (NEW.id_demande, OLD.statut_courant, NEW.statut_courant, now(), v_actor, v_reason);
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_historiser_changement_statut
AFTER UPDATE OF statut_courant ON requests.demande_etudiant
FOR EACH ROW EXECUTE FUNCTION requests.fn_historiser_changement_statut();

CREATE OR REPLACE FUNCTION requests.fn_changer_statut_demande(
    p_id_demande UUID,
    p_nouveau_statut VARCHAR,
    p_auteur UUID,
    p_motif TEXT DEFAULT NULL
)
RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    v_ancien_statut VARCHAR(30);
BEGIN
    IF p_nouveau_statut IS NULL OR length(trim(p_nouveau_statut)) = 0 THEN
        RAISE EXCEPTION 'Le nouveau statut est obligatoire.';
    END IF;
    IF p_auteur IS NULL THEN
        RAISE EXCEPTION 'L''auteur de la transition est obligatoire.';
    END IF;

    SELECT statut_courant INTO v_ancien_statut
      FROM requests.demande_etudiant
     WHERE id_demande = p_id_demande
     FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Demande inconnue : %', p_id_demande;
    END IF;

    PERFORM set_config('app.user_id', COALESCE(p_auteur::TEXT, ''), TRUE);
    PERFORM set_config('app.change_reason', COALESCE(p_motif, ''), TRUE);

    UPDATE requests.demande_etudiant
       SET statut_courant = p_nouveau_statut
     WHERE id_demande = p_id_demande;
END $$;

COMMENT ON FUNCTION requests.fn_changer_statut_demande(UUID, VARCHAR, UUID, TEXT) IS
'Procédure transactionnelle d''historisation des statuts. La matrice des transitions autorisées reste à définir par l''ENI-ABT ; la fonction ne l''invente pas.';

CREATE OR REPLACE FUNCTION imports.fn_creer_execution_import(
    p_id_import UUID,
    p_statut_initial VARCHAR DEFAULT 'A_TRAITER'
)
RETURNS UUID LANGUAGE plpgsql AS $$
DECLARE
    v_numero INTEGER;
    v_id_execution UUID;
BEGIN
    PERFORM 1 FROM imports.importation
     WHERE id_import = p_id_import
     FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Importation inconnue : %', p_id_import;
    END IF;

    SELECT COALESCE(MAX(numero_execution),0) + 1
      INTO v_numero
      FROM imports.execution_import
     WHERE id_import = p_id_import;

    INSERT INTO imports.execution_import(id_import, numero_execution, statut)
    VALUES (p_id_import, v_numero, p_statut_initial)
    RETURNING id_execution INTO v_id_execution;

    RETURN v_id_execution;
END $$;

COMMENT ON FUNCTION imports.fn_creer_execution_import(UUID, VARCHAR) IS
'Crée une exécution de contrôle numérotée sous verrou de l''import. Ne crée aucune note et ne publie aucun résultat.';

-- ============================================================================
-- 13.4 AUDIT CORRIGÉ, PARAMÉTRABLE ET SANS EXPOSITION DES SECRETS
-- ============================================================================

DROP TRIGGER IF EXISTS trg_audit_note ON grade.note;
DROP TRIGGER IF EXISTS trg_audit_inscription ON ped.inscription_pedagogique;
DROP TRIGGER IF EXISTS trg_audit_decision_deliberation ON workflow.decision_deliberation;
DROP TRIGGER IF EXISTS trg_audit_importation ON imports.importation;
DROP TRIGGER IF EXISTS trg_audit_utilisateur ON iam.utilisateur;

CREATE OR REPLACE FUNCTION audit.fn_log_change()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE
    v_row JSONB;
    v_old JSONB;
    v_id UUID;
    v_actor UUID;
    v_action TEXT := TG_OP;
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_row := to_jsonb(NEW);
        v_id := NULLIF(v_row ->> TG_ARGV[0], '')::UUID;
    ELSIF TG_OP = 'UPDATE' THEN
        v_row := to_jsonb(NEW);
        v_old := to_jsonb(OLD);
        v_id := NULLIF(v_row ->> TG_ARGV[0], '')::UUID;
    ELSE
        v_row := to_jsonb(OLD);
        v_id := NULLIF(v_row ->> TG_ARGV[0], '')::UUID;
    END IF;

    -- Ne jamais recopier les secrets ou empreintes de jetons dans le journal.
    v_row := v_row - 'mot_de_passe_hash' - 'jeton_contexte_hash' - 'token_hash';
    IF v_old IS NOT NULL THEN
        v_old := v_old - 'mot_de_passe_hash' - 'jeton_contexte_hash' - 'token_hash';
    END IF;

    v_actor := NULLIF(current_setting('app.user_id', TRUE), '')::UUID;

    INSERT INTO audit.journal_audit(id_utilisateur, action, type_entite, id_entite, date_action, details)
    VALUES (
        v_actor,
        v_action,
        TG_TABLE_SCHEMA || '.' || TG_TABLE_NAME,
        v_id,
        now(),
        CASE
            WHEN TG_OP = 'UPDATE' THEN jsonb_build_object('old', v_old, 'new', v_row)
            ELSE v_row
        END
    );

    IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION audit.fn_proteger_journal()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Le journal d''audit est append-only : UPDATE et DELETE interdits.';
    RETURN NULL;
END $$;

DROP TRIGGER IF EXISTS trg_journal_audit_immutable ON audit.journal_audit;
CREATE TRIGGER trg_journal_audit_immutable
BEFORE UPDATE OR DELETE ON audit.journal_audit
FOR EACH ROW EXECUTE FUNCTION audit.fn_proteger_journal();

-- Le nom réel de la PK est fourni explicitement à chaque déclencheur.
CREATE TRIGGER trg_audit_note
AFTER INSERT OR UPDATE OR DELETE ON grade.note
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_note');

CREATE TRIGGER trg_audit_inscription
AFTER INSERT OR UPDATE OR DELETE ON ped.inscription_pedagogique
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_inscription');

CREATE TRIGGER trg_audit_decision_deliberation
AFTER INSERT OR UPDATE OR DELETE ON workflow.decision_deliberation
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_decision');

CREATE TRIGGER trg_audit_importation
AFTER INSERT OR UPDATE OR DELETE ON imports.importation
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_import');

CREATE TRIGGER trg_audit_utilisateur
AFTER INSERT OR UPDATE OR DELETE ON iam.utilisateur
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_utilisateur');

CREATE TRIGGER trg_audit_validation
AFTER INSERT OR UPDATE OR DELETE ON workflow.validation
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_validation');

CREATE TRIGGER trg_audit_releve
AFTER INSERT OR UPDATE OR DELETE ON workflow.releve_notes
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_releve');

CREATE TRIGGER trg_audit_campagne
AFTER INSERT OR UPDATE OR DELETE ON workflow.campagne_saisie
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_campagne');

CREATE TRIGGER trg_audit_decision_demande
AFTER INSERT OR UPDATE OR DELETE ON requests.decision_demande
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_decision_demande');

CREATE TRIGGER trg_audit_demande
AFTER INSERT OR UPDATE OR DELETE ON requests.demande_etudiant
FOR EACH ROW EXECUTE FUNCTION audit.fn_log_change('id_demande');

-- ============================================================================
-- 13.5 UPDATED_AT AUTOMATIQUE
-- ============================================================================

CREATE OR REPLACE FUNCTION audit.fn_touch_updated_at()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END $$;

CREATE TRIGGER trg_touch_etablissement
BEFORE UPDATE ON ref.etablissement
FOR EACH ROW EXECUTE FUNCTION audit.fn_touch_updated_at();

CREATE TRIGGER trg_touch_departement
BEFORE UPDATE ON ref.departement
FOR EACH ROW EXECUTE FUNCTION audit.fn_touch_updated_at();

CREATE TRIGGER trg_touch_personne
BEFORE UPDATE ON iam.personne
FOR EACH ROW EXECUTE FUNCTION audit.fn_touch_updated_at();

-- ============================================================================
-- 13.6 INDEX COMPLÉMENTAIRES ET INDEX MÉTIER
-- ============================================================================


CREATE INDEX IF NOT EXISTS ix_resultat_ue_regle ON grade.resultat_ue(id_regle);
CREATE INDEX IF NOT EXISTS ix_modele_demande_type ON requests.modele_demande(id_type_demande);
CREATE INDEX IF NOT EXISTS ix_affectation_demande_utilisateur ON requests.affectation_demande(id_utilisateur, date_fin);
CREATE INDEX IF NOT EXISTS ix_accuse_demande_date ON requests.accuse_reception(id_demande, date_emission DESC);
CREATE INDEX IF NOT EXISTS ix_verification_piece_piece_date ON requests.verification_piece(id_piece_demande, date_verification DESC);
CREATE INDEX IF NOT EXISTS ix_releve_resultat ON workflow.releve_notes(id_resultat_semestre);
CREATE INDEX IF NOT EXISTS ix_releve_fichier ON workflow.releve_notes(id_fichier);
CREATE INDEX IF NOT EXISTS ix_decision_resultat_inscription ON workflow.decision_deliberation(id_resultat_semestre, id_inscription);
CREATE INDEX IF NOT EXISTS ix_anomalie_ligne_execution ON imports.anomalie_import(id_ligne_import, id_execution);
CREATE INDEX IF NOT EXISTS ix_rapport_execution_import ON imports.rapport_import(id_execution, id_import);

CREATE UNIQUE INDEX IF NOT EXISTS uq_seance_realisee_seance
    ON teach.seance_realisee(id_seance) WHERE id_seance IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_note_inscription_ec ON grade.note(id_inscription_ec);
CREATE INDEX IF NOT EXISTS ix_note_evaluation ON grade.note(id_evaluation);
CREATE INDEX IF NOT EXISTS ix_resultat_ue_programme ON grade.resultat_ue(id_programme);
CREATE INDEX IF NOT EXISTS ix_releve_inscription_date ON workflow.releve_notes(id_inscription, date_generation DESC);
CREATE INDEX IF NOT EXISTS ix_releve_publication ON workflow.releve_notes(statut, date_publication);
CREATE INDEX IF NOT EXISTS ix_validation_objet ON workflow.validation(type_objet, objet_id, date_validation DESC);
CREATE INDEX IF NOT EXISTS ix_affectation_demande_active ON requests.affectation_demande(id_demande, date_fin);
CREATE INDEX IF NOT EXISTS ix_historique_demande_date ON requests.historique_statut_demande(id_demande, date_changement DESC);
CREATE INDEX IF NOT EXISTS ix_notification_destinataire_statut ON requests.notification(destinataire_id, statut, date_creation DESC);
CREATE INDEX IF NOT EXISTS ix_execution_import_date ON imports.execution_import(id_import, date_execution DESC);
CREATE INDEX IF NOT EXISTS ix_anomalie_execution_gravite ON imports.anomalie_import(id_execution, gravite);
CREATE INDEX IF NOT EXISTS ix_campagne_periode_statut ON workflow.campagne_saisie(statut, date_ouverture, date_fermeture);
CREATE INDEX IF NOT EXISTS ix_decision_deliberation_inscription ON workflow.decision_deliberation(id_inscription, date_decision DESC);
CREATE INDEX IF NOT EXISTS ix_message_espace_date ON comms.message(id_espace, date_envoi DESC);
CREATE INDEX IF NOT EXISTS ix_participation_espace_utilisateur ON comms.participation_espace(id_utilisateur, statut);

-- L'exclusivité temporelle d'appartenance à un groupe EC reste à valider.
-- Le dictionnaire V4.1 la conditionne explicitement à une confirmation métier.
ALTER TABLE iam.utilisateur_role
    ADD CONSTRAINT ex_utilisateur_role_periode
    EXCLUDE USING gist (
        id_utilisateur WITH =,
        id_role WITH =,
        (COALESCE(id_departement, '00000000-0000-0000-0000-000000000000'::uuid)) WITH =,
        daterange(date_debut, date_fin, '[]') WITH &&
    );

-- Les participations successives à un espace restent historisées sans bloquer
-- une réadhésion ultérieure.
ALTER TABLE comms.participation_espace
    ADD CONSTRAINT ex_participation_espace_periode
    EXCLUDE USING gist (
        id_espace WITH =,
        id_utilisateur WITH =,
        tstzrange(date_entree, date_sortie, '[)') WITH &&
    ) WHERE (statut = 'ACTIF');


-- Indexation des clés étrangères : PostgreSQL ne les indexe pas automatiquement.
CREATE INDEX IF NOT EXISTS ixf_espace_communication_departement_id_departement ON comms.espace_communication_departement(id_departement);
CREATE INDEX IF NOT EXISTS ixf_message_auteur_utilisateur_id ON comms.message(auteur_utilisateur_id);
CREATE INDEX IF NOT EXISTS ixf_message_id_message_parent ON comms.message(id_message_parent);
CREATE INDEX IF NOT EXISTS ixf_participation_espace_id_espace ON comms.participation_espace(id_espace);
CREATE INDEX IF NOT EXISTS ixf_composante_evaluation_id_evaluation ON grade.composante_evaluation(id_evaluation);
CREATE INDEX IF NOT EXISTS ixf_evaluation_id_type_evaluation ON grade.evaluation(id_type_evaluation);
CREATE INDEX IF NOT EXISTS ixf_note_id_composante ON grade.note(id_composante);
CREATE INDEX IF NOT EXISTS ixf_note_id_utilisateur_saisie ON grade.note(id_utilisateur_saisie);
CREATE INDEX IF NOT EXISTS ixf_resultat_semestre_id_semestre ON grade.resultat_semestre(id_semestre);
CREATE INDEX IF NOT EXISTS ixf_resultat_ue_id_programme_ue ON grade.resultat_ue(id_programme_ue);
CREATE INDEX IF NOT EXISTS ixf_tentative_evaluation_id_evaluation ON grade.tentative_evaluation(id_evaluation);
CREATE INDEX IF NOT EXISTS ixf_enseignant_id_personne ON iam.enseignant(id_personne);
CREATE INDEX IF NOT EXISTS ixf_etudiant_id_personne ON iam.etudiant(id_personne);
CREATE INDEX IF NOT EXISTS ixf_intervention_departement_id_departement ON iam.intervention_departement(id_departement);
CREATE INDEX IF NOT EXISTS ixf_intervention_departement_id_enseignant ON iam.intervention_departement(id_enseignant);
CREATE INDEX IF NOT EXISTS ixf_responsabilite_departement_id_departement ON iam.responsabilite_departement(id_departement);
CREATE INDEX IF NOT EXISTS ixf_responsabilite_departement_id_utilisateur ON iam.responsabilite_departement(id_utilisateur);
CREATE INDEX IF NOT EXISTS ixf_responsabilite_pedagogique_id_departement ON iam.responsabilite_pedagogique(id_departement);
CREATE INDEX IF NOT EXISTS ixf_responsabilite_pedagogique_id_promotion ON iam.responsabilite_pedagogique(id_promotion);
CREATE INDEX IF NOT EXISTS ixf_responsabilite_pedagogique_id_utilisateur ON iam.responsabilite_pedagogique(id_utilisateur);
CREATE INDEX IF NOT EXISTS ixf_role_permission_id_permission ON iam.role_permission(id_permission);
CREATE INDEX IF NOT EXISTS ixf_role_permission_id_role ON iam.role_permission(id_role);
CREATE INDEX IF NOT EXISTS ixf_utilisateur_id_personne ON iam.utilisateur(id_personne);
CREATE INDEX IF NOT EXISTS ixf_utilisateur_role_id_departement ON iam.utilisateur_role(id_departement);
CREATE INDEX IF NOT EXISTS ixf_utilisateur_role_id_role ON iam.utilisateur_role(id_role);
CREATE INDEX IF NOT EXISTS ixf_anomalie_import_id_ligne_import ON imports.anomalie_import(id_ligne_import);
CREATE INDEX IF NOT EXISTS ixf_fichier_document_depose_par ON imports.fichier_document(depose_par);
CREATE INDEX IF NOT EXISTS ixf_generation_modele_id_affectation ON imports.generation_modele(id_affectation);
CREATE INDEX IF NOT EXISTS ixf_generation_modele_id_evaluation ON imports.generation_modele(id_evaluation);
CREATE INDEX IF NOT EXISTS ixf_generation_modele_id_modele ON imports.generation_modele(id_modele);
CREATE INDEX IF NOT EXISTS ixf_generation_modele_id_utilisateur ON imports.generation_modele(id_utilisateur);
CREATE INDEX IF NOT EXISTS ixf_importation_id_fichier ON imports.importation(id_fichier);
CREATE INDEX IF NOT EXISTS ixf_importation_id_generation ON imports.importation(id_generation);
CREATE INDEX IF NOT EXISTS ixf_importation_id_utilisateur ON imports.importation(id_utilisateur);
CREATE INDEX IF NOT EXISTS ixf_ligne_importation_id_etudiant_resolu ON imports.ligne_importation(id_etudiant_resolu);
CREATE INDEX IF NOT EXISTS ixf_ligne_importation_id_execution ON imports.ligne_importation(id_execution);
CREATE INDEX IF NOT EXISTS ixf_ligne_importation_id_inscription_ec ON imports.ligne_importation(id_inscription_ec);
CREATE INDEX IF NOT EXISTS ixf_modele_colonne_id_modele ON imports.modele_colonne(id_modele);
CREATE INDEX IF NOT EXISTS ixf_rapport_import_id_execution ON imports.rapport_import(id_execution);
CREATE INDEX IF NOT EXISTS ixf_rapport_import_id_import ON imports.rapport_import(id_import);
CREATE INDEX IF NOT EXISTS ixf_version_soumission_id_import_origine ON imports.version_soumission(id_import_origine);
CREATE INDEX IF NOT EXISTS ixf_version_soumission_id_import_version ON imports.version_soumission(id_import_version);
CREATE INDEX IF NOT EXISTS ixf_version_soumission_id_utilisateur ON imports.version_soumission(id_utilisateur);
CREATE INDEX IF NOT EXISTS ixf_alias_ec_id_ec ON ped.alias_ec(id_ec);
CREATE INDEX IF NOT EXISTS ixf_alias_ec_valide_par ON ped.alias_ec(valide_par);
CREATE INDEX IF NOT EXISTS ixf_groupe_pedagogique_id_annee ON ped.groupe_pedagogique(id_annee);
CREATE INDEX IF NOT EXISTS ixf_groupe_pedagogique_id_semestre ON ped.groupe_pedagogique(id_semestre);
CREATE INDEX IF NOT EXISTS ixf_inscription_pedagogique_id_promotion ON ped.inscription_pedagogique(id_promotion);
CREATE INDEX IF NOT EXISTS ixf_programme_ue_id_programme ON ped.programme_ue(id_programme);
CREATE INDEX IF NOT EXISTS ixf_programme_ue_id_ue ON ped.programme_ue(id_ue);
CREATE INDEX IF NOT EXISTS ixf_ue_element_id_ec ON ped.ue_element(id_ec);
CREATE INDEX IF NOT EXISTS ixf_ue_element_id_programme_ue ON ped.ue_element(id_programme_ue);
CREATE INDEX IF NOT EXISTS ixf_filiere_id_departement ON ref.filiere(id_departement);
CREATE INDEX IF NOT EXISTS ixf_filiere_id_mention ON ref.filiere(id_mention);
CREATE INDEX IF NOT EXISTS ixf_mention_id_domaine ON ref.mention(id_domaine);
CREATE INDEX IF NOT EXISTS ixf_parcours_id_specialite ON ref.parcours(id_specialite);
CREATE INDEX IF NOT EXISTS ixf_programme_pedagogique_id_parcours ON ref.programme_pedagogique(id_parcours);
CREATE INDEX IF NOT EXISTS ixf_promotion_id_classe ON ref.promotion(id_classe);
CREATE INDEX IF NOT EXISTS ixf_promotion_id_parcours ON ref.promotion(id_parcours);
CREATE INDEX IF NOT EXISTS ixf_semestre_id_annee ON ref.semestre(id_annee);
CREATE INDEX IF NOT EXISTS ixf_specialite_id_filiere ON ref.specialite(id_filiere);
CREATE INDEX IF NOT EXISTS ixf_accuse_reception_id_demande ON requests.accuse_reception(id_demande);
CREATE INDEX IF NOT EXISTS ixf_accuse_reception_id_fichier ON requests.accuse_reception(id_fichier);
CREATE INDEX IF NOT EXISTS ixf_affectation_demande_affecte_par ON requests.affectation_demande(affecte_par);
CREATE INDEX IF NOT EXISTS ixf_affectation_demande_id_utilisateur ON requests.affectation_demande(id_utilisateur);
CREATE INDEX IF NOT EXISTS ixf_decision_demande_decideur_id ON requests.decision_demande(decideur_id);
CREATE INDEX IF NOT EXISTS ixf_decision_demande_id_demande ON requests.decision_demande(id_demande);
CREATE INDEX IF NOT EXISTS ixf_decision_demande_id_fichier ON requests.decision_demande(id_fichier);
CREATE INDEX IF NOT EXISTS ixf_demande_etudiant_id_annee ON requests.demande_etudiant(id_annee);
CREATE INDEX IF NOT EXISTS ixf_demande_etudiant_id_departement ON requests.demande_etudiant(id_departement);
CREATE INDEX IF NOT EXISTS ixf_demande_etudiant_id_type_demande ON requests.demande_etudiant(id_type_demande);
CREATE INDEX IF NOT EXISTS ixf_echange_demande_auteur_id ON requests.echange_demande(auteur_id);
CREATE INDEX IF NOT EXISTS ixf_echange_demande_id_demande ON requests.echange_demande(id_demande);
CREATE INDEX IF NOT EXISTS ixf_historique_statut_demande_auteur_id ON requests.historique_statut_demande(auteur_id);
CREATE INDEX IF NOT EXISTS ixf_modele_demande_id_type_demande ON requests.modele_demande(id_type_demande);
CREATE INDEX IF NOT EXISTS ixf_notification_id_demande ON requests.notification(id_demande);
CREATE INDEX IF NOT EXISTS ixf_piece_jointe_demande_ajoute_par ON requests.piece_jointe_demande(ajoute_par);
CREATE INDEX IF NOT EXISTS ixf_piece_jointe_demande_id_demande ON requests.piece_jointe_demande(id_demande);
CREATE INDEX IF NOT EXISTS ixf_piece_jointe_demande_id_fichier ON requests.piece_jointe_demande(id_fichier);
CREATE INDEX IF NOT EXISTS ixf_verification_piece_id_piece_demande ON requests.verification_piece(id_piece_demande);
CREATE INDEX IF NOT EXISTS ixf_verification_piece_verificateur_id ON requests.verification_piece(verificateur_id);
CREATE INDEX IF NOT EXISTS ixf_affectation_enseignement_id_groupe ON teach.affectation_enseignement(id_groupe);
CREATE INDEX IF NOT EXISTS ixf_affectation_salle_departement_id_departement ON teach.affectation_salle_departement(id_departement);
CREATE INDEX IF NOT EXISTS ixf_affectation_salle_departement_id_salle ON teach.affectation_salle_departement(id_salle);
CREATE INDEX IF NOT EXISTS ixf_cahier_texte_id_affectation ON teach.cahier_texte(id_affectation);
CREATE INDEX IF NOT EXISTS ixf_cahier_texte_id_annee ON teach.cahier_texte(id_annee);
CREATE INDEX IF NOT EXISTS ixf_cahier_texte_id_groupe ON teach.cahier_texte(id_groupe);
CREATE INDEX IF NOT EXISTS ixf_cahier_texte_id_semestre ON teach.cahier_texte(id_semestre);
CREATE INDEX IF NOT EXISTS ixf_cahier_texte_responsable_saisie ON teach.cahier_texte(responsable_saisie);
CREATE INDEX IF NOT EXISTS ixf_emploi_temps_id_annee ON teach.emploi_temps(id_annee);
CREATE INDEX IF NOT EXISTS ixf_emploi_temps_id_departement ON teach.emploi_temps(id_departement);
CREATE INDEX IF NOT EXISTS ixf_emploi_temps_id_groupe ON teach.emploi_temps(id_groupe);
CREATE INDEX IF NOT EXISTS ixf_emploi_temps_id_promotion ON teach.emploi_temps(id_promotion);
CREATE INDEX IF NOT EXISTS ixf_emploi_temps_id_semestre ON teach.emploi_temps(id_semestre);
CREATE INDEX IF NOT EXISTS ixf_entree_cahier_texte_auteur_id ON teach.entree_cahier_texte(auteur_id);
CREATE INDEX IF NOT EXISTS ixf_entree_cahier_texte_id_cahier ON teach.entree_cahier_texte(id_cahier);
CREATE INDEX IF NOT EXISTS ixf_entree_cahier_texte_id_seance_realisee ON teach.entree_cahier_texte(id_seance_realisee);
CREATE INDEX IF NOT EXISTS ixf_indisponibilite_auteur_id ON teach.indisponibilite(auteur_id);
CREATE INDEX IF NOT EXISTS ixf_reservation_salle_demandeur_id ON teach.reservation_salle(demandeur_id);
CREATE INDEX IF NOT EXISTS ixf_reservation_salle_id_salle ON teach.reservation_salle(id_salle);
CREATE INDEX IF NOT EXISTS ixf_reservation_salle_valide_par ON teach.reservation_salle(valide_par);
CREATE INDEX IF NOT EXISTS ixf_salle_id_type_salle ON teach.salle(id_type_salle);
CREATE INDEX IF NOT EXISTS ixf_salle_equipement_id_equipement ON teach.salle_equipement(id_equipement);
CREATE INDEX IF NOT EXISTS ixf_salle_equipement_id_salle ON teach.salle_equipement(id_salle);
CREATE INDEX IF NOT EXISTS ixf_seance_planifiee_id_affectation ON teach.seance_planifiee(id_affectation);
CREATE INDEX IF NOT EXISTS ixf_seance_planifiee_id_creneau ON teach.seance_planifiee(id_creneau);
CREATE INDEX IF NOT EXISTS ixf_seance_planifiee_id_emploi_temps ON teach.seance_planifiee(id_emploi_temps);
CREATE INDEX IF NOT EXISTS ixf_seance_planifiee_id_salle ON teach.seance_planifiee(id_salle);
CREATE INDEX IF NOT EXISTS ixf_seance_realisee_id_affectation ON teach.seance_realisee(id_affectation);
CREATE INDEX IF NOT EXISTS ixf_seance_realisee_id_seance ON teach.seance_realisee(id_seance);
CREATE INDEX IF NOT EXISTS ixf_seance_realisee_saisi_par ON teach.seance_realisee(saisi_par);
CREATE INDEX IF NOT EXISTS ixf_autorisation_exceptionnelle_id_autorisateur ON workflow.autorisation_exceptionnelle(id_autorisateur);
CREATE INDEX IF NOT EXISTS ixf_autorisation_exceptionnelle_id_campagne ON workflow.autorisation_exceptionnelle(id_campagne);
CREATE INDEX IF NOT EXISTS ixf_autorisation_exceptionnelle_id_utilisateur_concerne ON workflow.autorisation_exceptionnelle(id_utilisateur_concerne);
CREATE INDEX IF NOT EXISTS ixf_campagne_perimetre_id_ec ON workflow.campagne_perimetre(id_ec);
CREATE INDEX IF NOT EXISTS ixf_campagne_perimetre_id_evaluation ON workflow.campagne_perimetre(id_evaluation);
CREATE INDEX IF NOT EXISTS ixf_campagne_perimetre_id_groupe ON workflow.campagne_perimetre(id_groupe);
CREATE INDEX IF NOT EXISTS ixf_campagne_perimetre_id_promotion ON workflow.campagne_perimetre(id_promotion);
CREATE INDEX IF NOT EXISTS ixf_campagne_saisie_id_annee ON workflow.campagne_saisie(id_annee);
CREATE INDEX IF NOT EXISTS ixf_campagne_saisie_id_departement ON workflow.campagne_saisie(id_departement);
CREATE INDEX IF NOT EXISTS ixf_campagne_saisie_id_responsable ON workflow.campagne_saisie(id_responsable);
CREATE INDEX IF NOT EXISTS ixf_decision_deliberation_auteur_saisie ON workflow.decision_deliberation(auteur_saisie);
CREATE INDEX IF NOT EXISTS ixf_decision_deliberation_id_deliberation ON workflow.decision_deliberation(id_deliberation);
CREATE INDEX IF NOT EXISTS ixf_decision_deliberation_id_resultat_semestre ON workflow.decision_deliberation(id_resultat_semestre);
CREATE INDEX IF NOT EXISTS ixf_deliberation_id_annee ON workflow.deliberation(id_annee);
CREATE INDEX IF NOT EXISTS ixf_deliberation_id_departement ON workflow.deliberation(id_departement);
CREATE INDEX IF NOT EXISTS ixf_deliberation_id_semestre ON workflow.deliberation(id_semestre);
CREATE INDEX IF NOT EXISTS ixf_demande_correction_id_decideur ON workflow.demande_correction(id_decideur);
CREATE INDEX IF NOT EXISTS ixf_demande_correction_id_demandeur ON workflow.demande_correction(id_demandeur);
CREATE INDEX IF NOT EXISTS ixf_demande_correction_id_import ON workflow.demande_correction(id_import);
CREATE INDEX IF NOT EXISTS ixf_demande_correction_id_note ON workflow.demande_correction(id_note);
CREATE INDEX IF NOT EXISTS ixf_generation_deliberation_genere_par ON workflow.generation_deliberation(genere_par);
CREATE INDEX IF NOT EXISTS ixf_generation_deliberation_id_deliberation ON workflow.generation_deliberation(id_deliberation);
CREATE INDEX IF NOT EXISTS ixf_generation_deliberation_id_fichier ON workflow.generation_deliberation(id_fichier);
CREATE INDEX IF NOT EXISTS ixf_generation_deliberation_id_modele_deliberation ON workflow.generation_deliberation(id_modele_deliberation);
CREATE INDEX IF NOT EXISTS ixf_participation_jury_id_deliberation ON workflow.participation_jury(id_deliberation);
CREATE INDEX IF NOT EXISTS ixf_participation_jury_id_utilisateur ON workflow.participation_jury(id_utilisateur);
CREATE INDEX IF NOT EXISTS ixf_releve_notes_id_fichier ON workflow.releve_notes(id_fichier);
CREATE INDEX IF NOT EXISTS ixf_releve_notes_id_resultat_semestre ON workflow.releve_notes(id_resultat_semestre);
CREATE INDEX IF NOT EXISTS ixf_releve_notes_publie_par ON workflow.releve_notes(publie_par);
CREATE INDEX IF NOT EXISTS ixf_validation_id_utilisateur ON workflow.validation(id_utilisateur);

-- ============================================================================
-- 13.7 VUES DE CONSULTATION ET DE PILOTAGE
-- ============================================================================


CREATE OR REPLACE VIEW ped.v_groupes_mixtes AS
SELECT
    g.id_groupe,
    g.libelle,
    g.type_groupe,
    COUNT(m.id_membre_groupe) FILTER (WHERE m.statut = 'ACTIF') AS effectif,
    ec.code_ec,
    ec.intitule
FROM ped.groupe_pedagogique g
JOIN ped.ue_element uel ON uel.id_ue_element = g.id_ue_element
JOIN ped.element_constitutif ec ON ec.id_ec = uel.id_ec
LEFT JOIN ped.membre_groupe_pedagogique m ON m.id_groupe = g.id_groupe
WHERE g.type_groupe = 'MIXTE'
GROUP BY g.id_groupe, g.libelle, g.type_groupe, ec.code_ec, ec.intitule;

CREATE OR REPLACE VIEW ped.v_synthese_etudiant AS
SELECT
    et.id_etudiant,
    et.matricule,
    pe.nom,
    pe.prenoms,
    pr.libelle AS promotion,
    prog.version AS version_programme,
    ip.statut AS statut_inscription,
    COUNT(DISTINCT ie.id_inscription_ec) AS nb_ec_inscrits
FROM iam.etudiant et
JOIN iam.personne pe ON pe.id_personne = et.id_personne
JOIN ped.inscription_pedagogique ip ON ip.id_etudiant = et.id_etudiant
JOIN ref.promotion pr ON pr.id_promotion = ip.id_promotion
JOIN ref.programme_pedagogique prog ON prog.id_programme = ip.id_programme
LEFT JOIN ped.inscription_ec ie ON ie.id_inscription = ip.id_inscription
GROUP BY et.id_etudiant, et.matricule, pe.nom, pe.prenoms, pr.libelle, prog.version, ip.statut;

CREATE OR REPLACE VIEW grade.v_notes_detaillees AS
SELECT
    n.id_note,
    n.id_inscription_ec,
    n.id_evaluation,
    n.id_tentative,
    n.id_composante,
    n.valeur,
    n.statut_note,
    n.source_saisie,
    n.date_saisie,
    n.id_utilisateur_saisie,
    et.matricule,
    pe.nom,
    pe.prenoms,
    ev.libelle AS evaluation,
    ev.bareme,
    ec.code_ec,
    ec.intitule AS element_constitutif,
    ce.libelle AS composante
FROM grade.note n
JOIN grade.tentative_evaluation te ON te.id_tentative = n.id_tentative
JOIN ped.inscription_ec ie ON ie.id_inscription_ec = n.id_inscription_ec
JOIN ped.inscription_pedagogique ip ON ip.id_inscription = ie.id_inscription
JOIN iam.etudiant et ON et.id_etudiant = ip.id_etudiant
JOIN iam.personne pe ON pe.id_personne = et.id_personne
JOIN grade.evaluation ev ON ev.id_evaluation = n.id_evaluation
JOIN ped.ue_element uel ON uel.id_ue_element = ie.id_ue_element
JOIN ped.element_constitutif ec ON ec.id_ec = uel.id_ec
LEFT JOIN grade.composante_evaluation ce ON ce.id_composante = n.id_composante;

-- Cette vue ne donne accès qu'aux relevés explicitement publiés.
-- Le statut exact de publication doit être harmonisé avec le workflow applicatif.
CREATE OR REPLACE VIEW grade.v_resultats_publies AS
SELECT
    rn.id_releve,
    rn.type_releve,
    rn.numero_version,
    rn.date_publication,
    rn.id_fichier,
    et.id_etudiant,
    et.matricule,
    pe.nom,
    pe.prenoms,
    ip.id_inscription,
    rs.id_semestre,
    rs.moyenne,
    rs.credits_acquis,
    rs.decision_provisoire
FROM workflow.releve_notes rn
JOIN ped.inscription_pedagogique ip ON ip.id_inscription = rn.id_inscription
JOIN iam.etudiant et ON et.id_etudiant = ip.id_etudiant
JOIN iam.personne pe ON pe.id_personne = et.id_personne
LEFT JOIN grade.resultat_semestre rs ON rs.id_resultat_semestre = rn.id_resultat_semestre
WHERE rn.date_publication IS NOT NULL
  AND rn.publie_par IS NOT NULL;

CREATE OR REPLACE VIEW imports.v_suivi_import AS
SELECT
    i.id_import,
    i.statut_global,
    i.date_depot,
    i.format,
    i.id_utilisateur,
    f.nom_original,
    f.empreinte_sha256,
    COUNT(DISTINCT ex.id_execution) AS nb_executions,
    MAX(ex.date_execution) AS derniere_execution,
    COUNT(DISTINCT an.id_anomalie) FILTER (WHERE an.gravite = 'BLOQUANTE') AS nb_anomalies_bloquantes,
    COUNT(DISTINCT an.id_anomalie) FILTER (WHERE an.gravite = 'AVERTISSEMENT') AS nb_avertissements
FROM imports.importation i
JOIN imports.fichier_document f ON f.id_fichier = i.id_fichier
LEFT JOIN imports.execution_import ex ON ex.id_import = i.id_import
LEFT JOIN imports.anomalie_import an ON an.id_execution = ex.id_execution
GROUP BY i.id_import, i.statut_global, i.date_depot, i.format, i.id_utilisateur,
         f.nom_original, f.empreinte_sha256;

CREATE OR REPLACE VIEW workflow.v_campagnes_dans_fenetre AS
SELECT
    c.id_campagne,
    c.libelle,
    c.id_annee,
    c.id_departement,
    c.date_ouverture,
    c.date_fermeture,
    c.statut,
    COUNT(cp.id_campagne_perimetre) AS nb_perimetres
FROM workflow.campagne_saisie c
LEFT JOIN workflow.campagne_perimetre cp ON cp.id_campagne = c.id_campagne
WHERE now() BETWEEN c.date_ouverture AND c.date_fermeture
GROUP BY c.id_campagne;

-- ============================================================================
-- 13.8 COMMENTAIRES DE GOUVERNANCE
-- ============================================================================

COMMENT ON TABLE grade.note IS
'Note brute/état d''une tentative et d''une évaluation. Les calculs EC/UE/semestre ne sont pas automatisés sans règle académique validée.';
COMMENT ON COLUMN grade.regle_calcul.formule_expression IS
'Expression descriptive/versionnée uniquement ; ne jamais exécuter comme SQL arbitraire. Une interprétation contrôlée et approuvée est requise.';
COMMENT ON TABLE grade.resultat_ec IS
'Résultat EC versionné. mcc, nef et moyenne sont des valeurs conservées ; aucune formule universelle n''est imposée par le schéma.';
COMMENT ON TABLE grade.resultat_ue IS
'Résultat UE versionné avec intégrité composite garantissant le rattachement au programme de l''inscription.';
COMMENT ON TABLE workflow.releve_notes IS
'Document de relevé versionné. Sa génération ne vaut pas publication ; date_publication et publie_par matérialisent la publication.';
COMMENT ON TABLE audit.journal_audit IS
'Journal append-only des opérations sensibles. L''acteur est transmis par SET LOCAL app.user_id par le backend au sein de la transaction.';
COMMENT ON COLUMN ped.ue_element.coefficient_ec IS
'Coefficient pédagogique distinct des crédits ; valeur et niveau de portage à confirmer avec les responsables compétents.';
COMMENT ON COLUMN ped.groupe_pedagogique.type_groupe IS
'Type de groupe, notamment NORMAL ou MIXTE ; règles exactes de constitution et de chevauchement à confirmer.';

-- ============================================================================
-- FIN DU SCRIPT DE STRUCTURE V1.1
-- ============================================================================
-- À exécuter uniquement dans une base vide. La création de base est séparée.
-- Les données de référence, règles de calcul, transitions de workflow et droits
-- institutionnels doivent être chargés/configurés après validation.
-- Aucun calcul de note ni décision académique n'est automatisé ici.
