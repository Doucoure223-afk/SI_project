# Conception du SI de l'ENI-ABT

Ce dossier regroupe les livrables d'analyse et de conception. Il ne contient pas de code applicatif. Les décisions métier encore inconnues sont marquées **À valider**; elles ne doivent pas être interprétées comme des règles officielles de l'ENI-ABT.

## Parcours des livrables

| Étape | Dossier | Livrables |
|---|---|---|
| 0. Analyse | [00-analyse/](00-analyse/) | [Catalogue initial des exigences](00-analyse/exigences-initiales.md), acteurs, règles, hypothèses |
| 1. Merise | [01-merise/](01-merise/) | MCD global et sous-domaines, MLD et schéma relationnel |
| 2. UML | [02-uml/](02-uml/) | Classes métier et services |
| 3. Cas d'utilisation | [03-cas-utilisation/](03-cas-utilisation/) | SI global, étudiant, enseignant, chef, Directeur des études, Direction générale, Secrétariat général et administration/sécurité |
| 4. Séquences | [04-sequences/](04-sequences/) | 17 scénarios demandés |
| 5. États | [05-etats/](05-etats/) | 8 cycles de vie |
| 6. Activités | [06-activites/](06-activites/) | 6 processus transverses |
| 7. Architecture | [07-architecture/](07-architecture/) | Vue globale, 3 tiers, composants, déploiement, interactions et frontières des modules |
| 8. Vérification | [08-validation/](08-validation/) | [Matrice de traçabilité](08-validation/matrice-exigences-diagrammes.md), décisions ouvertes, [revue](08-validation/revue-architecturale.md), glossaire |

## Comment lire les modèles

- Les fichiers `.mmd` contiennent des diagrammes Mermaid; les fichiers `.puml` contiennent PlantUML.
- Les diagrammes doivent être lus avec les notes de leur document associé, notamment pour les cardinalités, invariants et choix de modélisation qui ne tiennent pas dans le dessin.
- Le catalogue [exigences-initiales.md](00-analyse/exigences-initiales.md) reste la source canonique des identifiants `ENI-*`.
- La présente conception est une **base de revue**, pas un schéma prêt à migrer en production. La nomenclature et les règles locales doivent être confirmées avec l'encadreur et les responsables compétents avant implémentation.

## Générer les diagrammes (Windows)

Prérequis : Node.js avec npm et un JDK Java. Graphviz n'est pas nécessaire : PlantUML utilise Smetana. Après l'installation initiale, les rendus s'exécutent localement.

Depuis la racine du dépôt :

```powershell
Set-Location docs\conception
npm ci
npm run install:plantuml
npm run render
```

`npm run render:mermaid` et `npm run render:plantuml` permettent aussi de ne générer qu'un format. Les SVG sont écrits dans `rendus\` par sous-dossier de livrable; ce dossier est ignoré par Git et peut être régénéré à tout moment. La première installation télécharge Mermaid CLI, Chromium et le JAR PlantUML.

## Ordre et statut

La demande « fais tout » autorise la production d'un premier ensemble complet de livrables malgré la méthode par étapes. Cette livraison ne vaut pas validation institutionnelle des hypothèses ou délégations métier. Le MCD, le MLD et l'UML partagent une même proposition de modèle; les divergences et limites connues sont consignées dans [la revue architecturale](08-validation/revue-architecturale.md).
