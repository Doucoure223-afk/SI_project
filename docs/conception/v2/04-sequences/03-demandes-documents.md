# Séquences — demandes, documents et interactions étudiantes

## 12. Demande de relevé de notes par un étudiant

```mermaid
sequenceDiagram
  actor E as Étudiant / ancien étudiant
  participant UI as Portail étudiant
  participant API as API Documents
  participant S as TranscriptRequestService
  participant Auth as AuthorizationService
  participant Repo as Request/DocumentRepository
  participant DB as PostgreSQL
  E->>UI: Demander relevé pour période
  UI->>API: POST /transcript-requests
  API->>Auth: authorize(request, dossier personnel)
  Auth-->>API: décision
  API->>S: createRequest(student, period)
  S->>Repo: vérifier inscription, résultat publié, demande existante
  Repo->>DB: SELECT
  DB-->>S: états autorisés
  alt Résultat disponible
    S->>Repo: créer demande ou générer document si voie automatique autorisée
    Repo->>DB: INSERT demande + événement initial
    DB-->>API: numéro et statut
    API-->>UI: suivi de demande
  else Résultat non publié ou période non autorisée
    API-->>UI: indisponible avec explication non sensible
  end
```

## 13. Réclamation d'une note

```mermaid
sequenceDiagram
  actor E as Étudiant
  participant UI as Portail étudiant
  participant API as API Réclamations
  participant S as GradeAppealService
  participant Auth as AuthorizationService
  participant Repo as Appeal/GradeRepository
  participant DB as PostgreSQL
  E->>UI: Choisir résultat publié et saisir motif
  UI->>API: POST /grade-appeals
  API->>Auth: authorize(appeal, note personnelle)
  Auth-->>API: décision
  API->>S: submit(appeal)
  S->>Repo: vérifier résultat publié, fenêtre de recours, absence de doublon
  Repo->>DB: SELECT note/version et réclamations
  DB-->>S: état
  S->>Repo: créer dossier lié à la version contestée
  Note over S,DB: Aucune écriture de note dans ce scénario
  Repo->>DB: INSERT réclamation + audit
  DB-->>API: numéro de suivi
  API-->>UI: réclamation soumise
```

L'échéance de recours et l'autorité de traitement sont à valider; le système ne change pas la note par simple soumission.

## 14. Traitement d'une demande administrative

```mermaid
sequenceDiagram
  actor E as Demandeur
  actor A as Agent du service
  participant UI as Portail
  participant API as API Demandes
  participant S as RequestWorkflowService
  participant Auth as AuthorizationService
  participant Repo as RequestRepository
  participant DB as PostgreSQL
  participant Notify as NotificationService
  E->>UI: Soumettre demande et pièces
  UI->>API: POST /requests
  API->>S: submit(command)
  S->>Auth: vérifier demandeur et catégorie
  Auth-->>S: décision
  S->>Repo: enregistrer demande et événement SUBMITTED
  Repo->>DB: transaction
  DB-->>API: référence
  API-->>UI: confirmation
  Notify-->>E: accusé de réception
  A->>UI: Ouvrir file de demandes affectées
  UI->>API: GET /requests?queue=authorized
  API->>Auth: filtrer selon rôle, service et département
  Auth-->>API: filtre
  API->>Repo: rechercher demandes dans le périmètre
  Repo->>DB: SELECT scoped
  DB-->>UI: file autorisée
  A->>UI: Demander complément / approuver / rejeter / terminer
  UI->>API: POST /requests/{id}/transition
  API->>S: transition + réponse
  S->>Auth: autoriser transition et périmètre
  S->>Repo: enregistrer événement et statut atomiquement
  Repo->>DB: UPDATE statut + INSERT historique/audit
  DB-->>API: nouveau statut
  API-->>UI: confirmation
  Notify-->>E: notification sans pièce sensible
```

## 15. Consultation de l'emploi du temps

```mermaid
sequenceDiagram
  actor U as Étudiant ou enseignant
  participant UI as Portail web
  participant API as API Planning
  participant S as TimetableQueryService
  participant Auth as AuthorizationService
  participant Repo as TimetableRepository
  participant DB as PostgreSQL
  U->>UI: Choisir semaine
  UI->>API: GET /timetable?week=...
  API->>Auth: résoudre classe ou affectations de l'utilisateur
  Auth-->>API: périmètre autorisé
  API->>S: findForPrincipal(principal, week, scope)
  S->>Repo: lire séances confirmées et références minimales
  Repo->>DB: SELECT scoped
  DB-->>Repo: séances
  Repo-->>S: calendrier filtré
  S->>S: masquer données non autorisées, trier fuseau
  S-->>API: TimetableView
  API-->>UI: 200 emploi du temps
```

## 16. Affectation d'une salle et contrôle des conflits

```mermaid
sequenceDiagram
  actor H as Responsable planning habilité
  participant UI as Vue Planning
  participant API as API Séances
  participant S as SchedulingService
  participant Auth as AuthorizationService
  participant Repo as SessionRepository
  participant DB as PostgreSQL
  H->>UI: Choisir classe, cours, salle, enseignants et intervalle
  UI->>API: POST /sessions
  API->>Auth: authorize(schedule, département)
  Auth-->>API: décision
  API->>S: schedule(command)
  S->>S: vérifier début < fin, capacité, affectations et fuseau
  S->>Repo: rechercher conflits sur intervalle [début, fin)
  Repo->>DB: requête conflits salle + enseignants + classe
  DB-->>Repo: conflits éventuels
  alt Aucun conflit
    S->>Repo: insérer séance et enseignants
    Repo->>DB: transaction + exclusion temporelle
    DB-->>API: séance confirmée
    API-->>UI: 201 créée
  else Conflit ou contrainte concurrente
    API-->>UI: 409 conflits détaillés, aucune affectation
  end
```

La transaction/base protège contre deux planifications concurrentes qui passeraient simultanément un contrôle applicatif.
