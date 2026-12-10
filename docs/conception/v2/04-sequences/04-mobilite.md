# Séquence — consultation depuis l'application mobile

## 17. Consultation des résultats publiés depuis mobile

```mermaid
sequenceDiagram
  actor E as Étudiant
  participant App as Application mobile
  participant API as API REST centrale
  participant Auth as Spring Security / AuthorizationService
  participant S as PublishedResultQueryService
  participant Repo as ResultRepository
  participant DB as PostgreSQL
  E->>App: Ouvrir les résultats
  App->>API: GET /me/results (jeton sûr)
  API->>Auth: valider jeton, compte, action et propriétaire
  Auth-->>API: principal et périmètre
  API->>S: findPublishedForStudent(principal)
  S->>Repo: rechercher résultats au statut PUBLISHED
  Repo->>DB: SELECT scoped et versions publiées
  DB-->>Repo: résultats publiés
  Repo-->>S: données filtrées
  S-->>API: DTO mobile stable
  API-->>App: 200 résultats autorisés
  App-->>E: Affichage sécurisé
  Note over App,API: Les règles métier restent dans le backend commun au web.
```

L'accès hors ligne aux notes et le stockage local éventuel ne sont pas inclus sans décision explicite; aucune donnée de résultat ne doit être mise en cache durablement par défaut.
