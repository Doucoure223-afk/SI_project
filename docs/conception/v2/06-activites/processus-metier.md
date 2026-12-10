# Diagrammes d'activités

Les processus exposent contrôles métier et branches d'échec. Les règles non confirmées sont isolées dans les décisions à valider plutôt que présumées.

## 1. Importation des données historiques

```mermaid
flowchart TD
  Start([Début]) --> Upload
  subgraph Operateur["Opérateur habilité"]
    Upload["Choisir fichier, type et mapping"]
    Review["Examiner prévisualisation"]
    Resolve["Résoudre correspondances ambiguës"]
    Confirm["Confirmer intégration"]
  end
  subgraph Backend["Backend monolithe"]
    ValidateFile["Contrôler droits, format, taille et fichier"]
    Parse["Parser et normaliser les lignes"]
    Match["Apparier par matricule et règles approuvées"]
    Detect["Détecter doublons, manques, incohérences"]
    Report["Produire rapport par ligne"]
    Gate{"Anomalies bloquantes ?"}
    Persist["Intégrer en transaction avec provenance"]
    Audit["Auditer opérateur, lot, date et résultat"]
  end
  Upload --> ValidateFile
  ValidateFile -->|refus| Reject["Rejeter et expliquer"]
  ValidateFile -->|accepté| Parse --> Match --> Detect --> Report --> Review --> Gate
  Gate -->|oui| Resolve --> Match
  Gate -->|non| Confirm --> Persist --> Audit --> Done([Lot intégré, source traçable])
  Reject --> End([Fin sans intégration])
```

## 2. Traitement complet des notes

```mermaid
flowchart TD
  Start([Début]) --> A
  subgraph Head["Chef de département / autorité"]
    A["Affecter enseignants"]
    B["Ouvrir campagne avec échéance"]
    H["Vérifier soumissions"]
    J{"Notes conformes ?"}
    R["Retourner avec motif"]
  end
  subgraph Teacher["Enseignant affecté"]
    C["Saisir brouillons"]
    D["Soumettre valeurs"]
  end
  subgraph Backend["Backend"]
    P["Vérifier périmètre, affectation, barème et campagne"]
    E{"Échéance passée ?"}
    F["Bloquer écriture et auditer"]
    G["Enregistrer révisions de notes"]
    I["Fermer campagne à l'échéance"]
    K["Valider les valeurs soumises"]
    L["Préparer résultats versionnés"]
  end
  subgraph Jury["Jury / autorité déléguée"]
    M["Délibérer selon règlement versionné"]
    N["Approuver décision"]
    O["Autoriser publication"]
  end
  A --> B --> C --> P --> E
  E -->|oui| F
  E -->|non| G --> D --> P
  D --> H --> J
  J -->|non| R --> C
  J -->|oui| K --> L --> M --> N --> O --> Done([Résultat publié et audité])
  B -. échéance atteinte .-> I
  I -. réouverture exceptionnelle autorisée .-> C
```

L'autorité de validation, le workflow de réouverture et le quorum du jury restent à confirmer.

## 3. Délibération

```mermaid
flowchart TD
  Start([Dossier prêt]) --> Check["Vérifier complétude des notes validées"]
  Check --> Complete{"Toutes les données requises sont-elles présentes ?"}
  Complete -->|non| Block["Bloquer la délibération, produire les anomalies"]
  Complete -->|oui| Calc["Calculer avec version du règlement applicable"]
  Calc --> Review["Présenter propositions et alertes au jury"]
  Review --> Decision{"Décision du jury"}
  Decision -->|complément/correction| Resolve["Enregistrer instruction motivée"]
  Resolve --> Recheck["Corriger via workflow autorisé puis recalculer"]
  Recheck --> Check
  Decision -->|ajustement autorisé| Adjust["Enregistrer décision individuelle, auteur et motif"]
  Adjust --> Approve["Faire approuver procès-verbal et résultats"]
  Decision -->|sans ajustement| Approve
  Approve --> Approved{"Autorité d'approbation confirmée ?"}
  Approved -->|non| Hold["Garder résultats non publiés"]
  Approved -->|oui| Snapshot["Créer version immuable des résultats"]
  Snapshot --> Publish["Publier selon délégation"]
  Publish --> Audit["Tracer session, règle, décisions et publication"]
  Audit --> End([Terminé])
```

## 4. Génération des bulletins

```mermaid
flowchart TD
  Start([Résultat publié]) --> Event["Émettre événement idempotent avec version"]
  Event --> Read["Lire résultat et programme/version applicables"]
  Read --> Perm{"Éligible à génération ?"}
  Perm -->|non| Quarantine["Signaler erreur, ne pas générer de document"]
  Perm -->|oui| Render["Rendre le modèle PDF approuvé"]
  Render --> Verify["Contrôler champs, référence et version"]
  Verify --> Valid{"Document conforme ?"}
  Valid -->|non| Error["Tracer échec et ouvrir alerte opérationnelle"]
  Valid -->|oui| Store["Stocker fichier protégé et empreinte"]
  Store --> Register["Créer document officiel et numéro"]
  Register --> Notify["Notifier disponibilité sans pièce jointe sensible"]
  Notify --> End([Bulletin disponible dans l'espace autorisé])
```

Le format, le signataire, le modèle et la numérotation sont à confirmer pour chaque type de document.

## 5. Demande administrative

```mermaid
flowchart TD
  Start([Demandeur]) --> Draft["Choisir type, saisir informations et justificatifs"]
  Draft --> Submit["Soumettre demande"]
  Submit --> Validate["Vérifier session, périmètre, formulaire et pièces"]
  Validate --> Valid{"Demande recevable ?"}
  Valid -->|non| Explain["Retourner erreurs de saisie sans créer dossier incomplet"]
  Valid -->|oui| Queue["Créer référence, statut et historique initial"]
  Queue --> Assign["Affecter au service/agent habilité"]
  Assign --> Review["Examiner dossier"]
  Review --> Info{"Informations supplémentaires nécessaires ?"}
  Info -->|oui| Ask["Demander complément et notifier"]
  Ask --> Wait["Attendre réponse / appliquer délai approuvé"]
  Wait --> Review
  Info -->|non| Decision{"Décision selon délégation"}
  Decision -->|rejet| Reject["Enregistrer motif et notifier"]
  Decision -->|approbation| Fulfill["Exécuter traitement ou préparer document"]
  Fulfill --> Check["Contrôle/signature si requis"]
  Check --> Complete["Terminer, historiser et notifier"]
```

## 6. Organisation des emplois du temps

```mermaid
flowchart TD
  Start([Demande de planification]) --> Input["Sélectionner cours, classe, enseignants, salle et intervalle"]
  Input --> Auth["Vérifier rôle et département"]
  Auth --> Allowed{"Autorisé ?"}
  Allowed -->|non| Deny["Refuser et auditer"]
  Allowed -->|oui| Validate["Vérifier durée, capacité, affectations et fuseau"]
  Validate --> Conflicts["Rechercher chevauchements salle, enseignant, classe"]
  Conflicts --> Found{"Conflit ?"}
  Found -->|oui| Explain["Retourner ressources et intervalles en conflit"]
  Found -->|non| Tx["Insérer en transaction avec contraintes temporelles"]
  Tx --> Race{"Contrainte concurrente satisfaite ?"}
  Race -->|non| Explain
  Race -->|oui| Publish["Confirmer séance et historiser changement"]
  Publish --> Notify["Notifier les profils concernés selon préférences"]
  Notify --> End([Séance planifiée])
```
