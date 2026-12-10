# Séquences — campagnes, notes et résultats

## 5. Ouverture d'une campagne de saisie

```mermaid
sequenceDiagram
  actor H as Chef de département
  participant UI as Vue Département
  participant API as API Campagnes
  participant S as GradeCampaignService
  participant Auth as AuthorizationService
  participant Repo as CampaignRepository
  participant DB as PostgreSQL
  H->>UI: Choisir offre, évaluations et échéance
  UI->>API: POST /grade-campaigns
  API->>Auth: authorize(open, offre, département)
  Auth-->>API: décision
  API->>S: open(command)
  S->>S: vérifier affectations, période, évaluations et dates
  S->>Repo: chercher campagne concurrente + effectif cible
  Repo->>DB: SELECT conflits
  DB-->>Repo: état
  alt Paramètres valides et autorisés
    S->>Repo: créer campagne + audit
    Repo->>DB: transaction INSERT
    DB-->>Repo: campagne OPEN
    S-->>API: CampaignView
    API-->>UI: 201 ouverte
  else Conflit ou validation invalide
    API-->>UI: 409/422, aucune ouverture
  end
```

## 6. Saisie et soumission des notes

```mermaid
sequenceDiagram
  actor T as Enseignant affecté
  participant UI as Vue Enseignant
  participant API as API Notes
  participant S as GradeWorkflowService
  participant Auth as AuthorizationService
  participant Repo as GradeRepository
  participant DB as PostgreSQL
  T->>UI: Saisir brouillon
  UI->>API: PUT /grade-entries/{id}
  API->>Auth: authorize(write, cours, classe)
  Auth-->>API: décision
  API->>S: saveDraft(command)
  S->>Repo: vérifier campagne OPEN, échéance, inscription, barème
  Repo->>DB: lire campagne + affectation + note courante
  DB-->>Repo: état
  S->>Repo: append GradeRevision DRAFT
  Repo->>DB: INSERT révision
  DB-->>API: 200 brouillon
  T->>UI: Soumettre lot
  UI->>API: POST /grade-submissions
  API->>S: submit(entries, actor)
  S->>S: revérifier deadline et complétude
  S->>Repo: créer soumission et lier révisions exactes
  Repo->>DB: transaction + audit
  DB-->>API: statut SUBMITTED
  API-->>UI: accusé de soumission
```

Un refus d'accès ou une campagne fermée n'est pas compensé par un brouillon sauvegardé côté navigateur.

## 7. Fermeture automatique après expiration

```mermaid
sequenceDiagram
  participant Job as Scheduler backend
  participant S as CampaignClosureService
  participant Repo as CampaignRepository
  participant DB as PostgreSQL
  participant Notify as NotificationService
  Job->>S: closeExpired(now)
  S->>Repo: trouver campagnes OPEN dont deadline <= now
  Repo->>DB: SELECT ... FOR UPDATE SKIP LOCKED
  DB-->>Repo: campagnes échues
  loop Chaque campagne
    S->>S: vérifier heure serveur + état encore OPEN
    S->>Repo: transition OPEN -> CLOSED + audit
    Repo->>DB: transaction compare-and-set
    DB-->>Repo: transition confirmée
    S->>Notify: notifier enseignants et responsable
  end
  S-->>Job: nombre fermé + erreurs explicites
```

Le scheduler est idempotent; l'API vérifie également l'échéance pour ne pas dépendre de l'exécution ponctuelle du job.

## 8. Réouverture exceptionnelle par le chef de département

```mermaid
sequenceDiagram
  actor H as Chef habilité
  participant UI as Vue Département
  participant API as API Campagnes
  participant S as GradeCampaignService
  participant Auth as AuthorizationService
  participant Repo as CampaignRepository
  participant DB as PostgreSQL
  H->>UI: Demander réouverture + motif + durée
  UI->>API: POST /grade-campaigns/{id}/reopen
  API->>Auth: authorize(reopen, campagne, département)
  Auth-->>API: décision
  API->>S: reopen(id, reason, until)
  S->>S: vérifier CLOSED, motif, durée et séparation des tâches requise
  S->>Repo: verrouiller campagne et historique
  Repo->>DB: SELECT FOR UPDATE
  DB-->>Repo: campagne
  alt Autorité et conditions validées
    S->>Repo: enregistrer exception, auteur, échéance et audit
    Repo->>DB: transition atomique CLOSED -> REOPENED
    DB-->>API: nouvelle échéance
    API-->>UI: réouverture tracée
  else Règle locale exige approbateur supplémentaire
    API-->>UI: demande d'approbation / refus
  end
```

L'autorité exacte, la possibilité de double approbation et la durée maximale restent **à valider**.

## 9. Validation des notes

```mermaid
sequenceDiagram
  actor V as Vérificateur habilité
  participant UI as Vue Vérification
  participant API as API Notes
  participant S as GradeWorkflowService
  participant Auth as AuthorizationService
  participant Repo as GradeRepository
  participant DB as PostgreSQL
  V->>UI: Ouvrir soumission
  UI->>API: GET /submissions/{id}
  API->>Auth: authorize(review, soumission)
  Auth-->>API: décision + périmètre filtré
  API->>Repo: charger soumission et valeurs versionnées
  Repo->>DB: SELECT
  DB-->>UI: notes et anomalies
  V->>UI: Valider ou retourner avec motif
  UI->>API: POST /submissions/{id}/decision
  API->>S: decide(id, decision, reason)
  S->>S: vérifier complétude, barème, délégation, conflit d'intérêts
  S->>Repo: transition et audit
  Repo->>DB: transaction, aucune note hors soumission modifiée
  DB-->>API: décision persistée
  API-->>UI: statut et motif
```

## 10. Délibération et publication des résultats

```mermaid
sequenceDiagram
  actor J as Jury / autorité déléguée
  participant UI as Vue Résultats
  participant API as API Délibérations
  participant S as DeliberationService
  participant Calc as ResultCalculationService
  participant Auth as AuthorizationService
  participant Repo as ResultRepository
  participant DB as PostgreSQL
  J->>UI: Ouvrir session de délibération
  UI->>API: POST /deliberations/{id}/calculate
  API->>Auth: authorize(deliberate, classe/période)
  Auth-->>API: décision
  API->>S: prepare(id)
  S->>Calc: calculer avec règlement versionné
  Calc->>Repo: lire notes validées et inscriptions
  Repo->>DB: SELECT résultats et règle applicable
  DB-->>Calc: données
  Calc-->>S: propositions + alertes
  S-->>UI: résultats provisoires non publiés
  J->>UI: Enregistrer décision du jury
  UI->>API: POST /deliberations/{id}/approve
  API->>S: approve(decisions, procès-verbal)
  S->>Repo: enregistrer décision, version résultat, approbation, audit
  Repo->>DB: transaction
  DB-->>API: résultats approuvés
  J->>UI: Autoriser publication si habilité
  UI->>API: POST /results/{id}/publish
  API->>Auth: authorize(publish, résultats)
  Auth-->>API: décision
  API->>S: publish(id)
  S->>Repo: enregistrer publication datée et audit
  Repo->>DB: commit
  API-->>UI: confirmation, résultats visibles selon permissions
```

La séparation jury/approbateur/publicateur dépend de la procédure officielle à confirmer. Sans décision de jury, le résultat reste non publié.

## 11. Génération automatique d'un bulletin

```mermaid
sequenceDiagram
  participant Event as Événement résultat publié
  participant S as TranscriptGenerationService
  participant Repo as Result/DocumentRepository
  participant DB as PostgreSQL
  participant Render as PDF Renderer
  participant Store as Stockage documentaire
  participant Notify as NotificationService
  Event->>S: ResultPublished(resultId, version)
  S->>Repo: lire résultat immuable + version programme
  Repo->>DB: SELECT
  DB-->>S: données minimales autorisées
  S->>Render: rendre bulletin à partir du modèle versionné
  Render-->>S: PDF
  S->>Store: stocker PDF protégé + empreinte
  Store-->>S: clé de stockage
  S->>Repo: créer document officiel lié au résultat/version
  Repo->>DB: INSERT numéro, référence, trace
  DB-->>S: document émis
  S->>Notify: annoncer disponibilité sans joindre le document
```

La génération est idempotente pour une même version de résultat et modèle; toute régénération crée une nouvelle émission/version traçable.
