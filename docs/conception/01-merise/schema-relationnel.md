# Schéma relationnel et intégrité

Le détail des relations, PK, FK, unicités et politiques logiques est dans le [MLD global](mld-global.md). Le présent document fixe les contrôles du schéma physique à produire après validation du MLD; il ne constitue pas un script SQL ni une migration à exécuter.

## Contraintes de domaine attendues

- Dates : début strictement antérieur à fin; clôture/révocation postérieure à création; valeurs d'intervalle de cours cohérentes avec le fuseau enregistré.
- Scores : valeurs entre zéro et maximum selon le barème/version applicable; absence/dispense/non-noté sont des états métier distincts d'un zéro.
- Coefficients, pondérations et crédits : valeurs positives ou nulles seulement si la règle l'autorise; somme de pondérations contrôlée au niveau de la configuration de l'évaluation.
- Capacité salle : entier positif; cours ne dépassant pas la capacité sauf dérogation journalisée.
- Identifiants de référence : unicité tenant compte de la portée institutionnelle, du département ou de l'année selon la nomenclature validée.
- Révisions : unicité `(grade_entry_id, revision_number)` et séquence monotone contrôlée transactionnellement; chaque révision référence la précédente pour la même note.
- Historique de classe/groupe : aucun intervalle concurrent pour une même inscription/affectation; aucune suppression d'une affectation passée.
- Résultat : unicité étudiant-inscription/période/version; lien de remplacement vers une version antérieure du même étudiant et de la même période.
- Réponses de demande : auteur connu, date et visibilité explicite; seules les réponses visibles sont exposées au demandeur.
- Fichiers : clé opaque unique, empreinte cryptographique, taille et type validés; accès aux octets via service document, jamais par chemin fourni directement par un utilisateur.

## Intégrité temporelle des emplois du temps

Les contrôles doivent comparer les intervalles semi-ouverts `[starts_at, ends_at)` afin que deux séances qui se touchent sans se chevaucher soient valides. Une validation uniquement applicative est insuffisante en cas de requêtes concurrentes.

1. Une contrainte PostgreSQL d'exclusion sur `room_id` et `tstzrange(starts_at, ends_at, '[)')` protège les collisions de salle.
2. Les collisions de classe/enseignant nécessitent un verrouillage et contrôle transactionnels ou une conception physique avec réservations temporelles dédiées; elles ne peuvent pas être garanties par un simple `UNIQUE` sur les créneaux.
3. La règle doit s'appliquer seulement aux séances qui occupent réellement une ressource (statuts planifié/confirmé), sans traiter les séances annulées comme réservées.
4. Les fonctions de planification doivent obtenir des verrous cohérents par ressources, puis refaire la détection dans la transaction avant l'insertion.

Le choix concret (exclusion, trigger, verrou ou table de réservation) sera sélectionné après validation du modèle physique et test de concurrence.

## Politique de clés étrangères et suppressions

| Relation / donnée | Politique logique |
|---|---|
| Personne, étudiant, inscription, note, résultat, délibération | Pas de suppression en cascade; désactivation/rectification selon procédure, historique préservé |
| Compte utilisateur | Désactivation; conserver l'identifiant d'acteur dans l'audit |
| Attribution de rôle / affectation | Fin de validité ou révocation historisée |
| Référentiel utilisé dans un parcours ancien | Inactivation/version suivante, jamais suppression destructive |
| Pièce jointe ou document officiel | Révocation/quarantaine; suppression physique selon calendrier légal approuvé |
| Brouillon non soumis | Nettoyage après durée approuvée, avec audit minimal si nécessaire |
| Import | Lot rejeté conservé selon rétention; aucune ligne source n'écrase l'historique académique |
| Audit / événement de publication | Append-only; accès de lecture séparé et surveillé |

## Normalisation

Le MLD sépare les identités, référentiels, affectations et historiques; les associations N:N sont matérialisées. Les relations maîtres visent la 3FN. Les répétitions suivantes sont intentionnelles et doivent rester immuables/versionnées :

- Snapshot d'un résultat officiellement publié et références vers ses règles/programmes.
- Historique de grade et provenance de l'import.
- Métadonnées de document et empreinte d'un fichier.

Les chaînes de révisions et de résultats ne doivent pas former des branches concurrentes : un prédécesseur a au plus un successeur officiel; le numéro de version est cohérent avec le parent. Un résultat/décision de jury et la classe/période délibérée doivent être compatibles dans la même transaction.

Tout champ calculé ou recopié doit avoir un motif documenté, une source de vérité, une règle de recalcul et une version. Les champs relationnels dénormalisés ne seront ajoutés qu'après mesure et validation des invariants.
