# Séquences — identité, inscription et imports

Les appels sont authentifiés côté API; chaque mutation vérifie son périmètre et écrit ses événements d'audit dans la même transaction métier lorsque cela est possible.

## 1. Authentification et redirection par profil

```mermaid
sequenceDiagram
  actor U as Utilisateur
  participant UI as Vue Web
  participant API as API Auth
  participant S as AuthenticationService
  participant R as AccountRepository
  participant DB as PostgreSQL
  U->>UI: Identifiant et mot de passe
  UI->>API: POST /sessions
  API->>S: authenticate(credentials)
  S->>R: findByLogin(login)
  R->>DB: Lire compte + empreinte
  DB-->>R: Compte / état
  R-->>S: Account
  S->>S: Vérifier secret, état, MFA si exigée
  alt Compte actif et secret valide
    S->>R: créer session et journal de connexion
    R->>DB: transaction session + audit
    DB-->>R: Session créée
    S-->>API: jetons/cookie sûr + espaces permis
    API-->>UI: 200 SessionView
    UI->>UI: Redirection vers espace autorisé
  else Échec
    S-->>API: Refus générique + motif interne audité
    API-->>UI: 401 sans révéler l'existence du compte
  end
```

Le backend renvoie les espaces utilisables à titre d'ergonomie; chaque requête ultérieure réévalue ses permissions et son contexte.

## 2. Création d'un étudiant et inscription annuelle

```mermaid
sequenceDiagram
  actor A as Agent habilité
  participant UI as Vue Scolarité
  participant API as API Étudiants
  participant S as EnrollmentService
  participant Auth as AuthorizationService
  participant Repo as Student/EnrollmentRepository
  participant DB as PostgreSQL
  A->>UI: Saisir identité et inscription
  UI->>API: POST /students + enrollment
  API->>Auth: authorize(create, département)
  Auth-->>API: décision
  API->>S: registerStudentAndYearlyEnrollment(command)
  S->>S: valider champs, année, classe, matricule
  S->>Repo: rechercher identité/matricule
  Repo->>DB: recherche d'unicité
  DB-->>Repo: résultat
  alt Identité/matricule valide
    S->>Repo: transaction Person + StudentProfile + AcademicEnrollment + ClassPlacement
    Repo->>DB: INSERT sous contraintes
    DB-->>Repo: identifiants
    Repo-->>S: Enrollment
    S-->>API: EnrollmentReceipt
    API-->>UI: 201 créé
  else Doublon ou règle non satisfaite
    S-->>API: Erreur métier explicite
    API-->>UI: 409/422 avec champs concernés
  end
```

La génération de matricule, les justificatifs et les règles d'admission sont des décisions à valider avant de fixer le parcours.

## 3. Import massif d'un fichier Excel

```mermaid
sequenceDiagram
  actor O as Opérateur d'import
  participant UI as Vue Import
  participant API as API Imports
  participant S as ImportService
  participant Scan as Contrôle fichiers
  participant Parser as ExcelParser
  participant Repo as ImportRepository
  participant DB as PostgreSQL
  participant FS as Stockage protégé
  O->>UI: Choisir fichier + type + mapping
  UI->>API: POST multipart /imports
  API->>S: createBatch(file, mapping, actor)
  S->>Scan: vérifier taille, extension, MIME, antivirus
  Scan-->>S: résultat
  alt Fichier accepté
    S->>FS: stocker fichier sous clé aléatoire
    FS-->>S: clé + empreinte
    S->>Parser: analyser classeur, feuilles, colonnes
    Parser-->>S: lignes normalisées + avertissements
    S->>Repo: créer lot et lignes en état ANALYZED
    Repo->>DB: INSERT lot + lignes/anomalies
    DB-->>Repo: lot persisté
    API-->>UI: 202 lot analysé
  else Fichier invalide ou dangereux
    S-->>API: rejet documenté, sans intégration
    API-->>UI: 400/413 avec motif
  end
```

Le fichier brut n'est jamais exécuté; les cellules sont traitées comme données. Les limites de taille, types supportés et politique d'antivirus sont à établir.

## 4. Détection des doublons et validation d'un import

```mermaid
sequenceDiagram
  actor O as Opérateur habilité
  participant UI as Vue Import
  participant API as API Imports
  participant S as ImportValidationService
  participant Match as StudentMatcher
  participant Repo as ImportRepository
  participant DB as PostgreSQL
  O->>UI: Demander prévisualisation
  UI->>API: GET /imports/{id}/preview
  API->>S: preview(batchId)
  S->>Repo: charger lignes et référentiels
  Repo->>DB: SELECT lot, étudiants, inscriptions
  DB-->>Repo: données candidates
  Repo-->>S: lignes
  S->>Match: appariement matricule + signaux secondaires
  Match-->>S: correspondances / ambiguïtés / doublons
  S-->>API: ImportReport sans intégration
  API-->>UI: tableau de prévisualisation
  O->>UI: Confirmer validation
  UI->>API: POST /imports/{id}/validate
  API->>S: validate(batchId, actor)
  S->>S: revérifier permission, lot inchangé et anomalies bloquantes
  alt Aucune ambiguïté bloquante et validation autorisée
    S->>Repo: transaction intégrer lignes validées + provenance + audit
    Repo->>DB: INSERT/UPDATE append-only et état VALIDATED
    DB-->>Repo: commit
    API-->>UI: 200 rapport d'intégration
  else Doublon ambigu ou lot modifié
    API-->>UI: 409 actions requises, aucune ligne intégrée
  end
```

L'appariement automatique ne fusionne jamais silencieusement deux personnes; les cas ambigus exigent une résolution humaine habilitée.
