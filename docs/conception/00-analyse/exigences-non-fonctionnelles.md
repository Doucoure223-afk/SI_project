# Exigences non fonctionnelles

Les exigences ci-dessous sont référencées dans le [catalogue initial](exigences-initiales.md), section 3; ce catalogue en reste la source canonique.

| Axe | Identifiants | Attente documentée | À compléter avant recette |
|---|---|---|---|
| Architecture | `ENI-NFR-ARC-*` | Trois tiers, monolithe modulaire | Frontières de modules, dépendances autorisées |
| API | `ENI-NFR-API-*` | Clients web/mobile via backend central | Contrat, versionnement, quotas |
| Sécurité | `ENI-NFR-SEC-*` | Autorisation serveur, moindre privilège, isolation | Menaces, MFA, politique secrets, durées de session |
| Données | `ENI-NFR-DATA-*` | Relationnel, intégrité, transactions, migrations | Volumétrie, conservation, RPO/RTO |
| Documents | `ENI-NFR-DOC-*` | Stockage séparé avec accès contrôlé | Chiffrement, antivirus, taille, rétention |
| Ergonomie | `ENI-NFR-UX-*` | Interface responsive | Accessibilité, navigateurs supportés, tests utilisateurs |
| Mobilité | `ENI-NFR-MOB-*` | Client mobile ultérieur sans règles dupliquées | Capacités hors ligne et stratégie de notifications |
| Exploitation | `ENI-NFR-OPS-001` | Mesures non chiffrées à recueillir | SLO de disponibilité/performance, sauvegarde et restauration |

Il n'est pas proposé de seuil arbitraire de disponibilité, de temps de réponse ou de nombre d'utilisateurs. Ces valeurs doivent être définies à partir de la charge observée et des moyens d'hébergement retenus.
