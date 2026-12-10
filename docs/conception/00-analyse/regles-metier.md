# Règles métier candidates

Ces règles traduisent les contraintes explicites de la mission. Les règles signalées **À valider** ne doivent pas être codées comme décisions institutionnelles avant accord.

| ID | Règle | Statut |
| --- | --- | --- |
| ENI-RM-001 | Une personne possède un dossier étudiant unique pérenne; ses inscriptions successives ne créent pas un nouveau dossier à chaque niveau. | Explicite |
| ENI-RM-002 | Une inscription annuelle et une inscription pédagogique sont des faits distincts et historisés. | Explicite |
| ENI-RM-003 | Un programme pédagogique est versionné; les résultats historiques restent associés à la version utilisée au moment des études. | Explicite |
| ENI-RM-004 | Une affectation pédagogique lie un enseignant à une offre d'enseignement et à son périmètre avant saisie de notes. | Explicite |
| ENI-RM-005 | La saisie de notes est autorisée uniquement pour un enseignant affecté, dans une campagne ouverte et dans son périmètre. | Explicite |
| ENI-RM-006 | La fermeture d'une campagne bloque les modifications. Une réouverture est exceptionnelle, autorisée et auditée. | Explicite; autorité et durée à valider |
| ENI-RM-007 | Une note soumise ne devient pas automatiquement un résultat publié. Vérification, validation, délibération et publication sont des transitions distinctes. | Explicite |
| ENI-RM-008 | Toute correction d'une note après publication est une nouvelle version avec auteur, date, motif et approbation; aucune écriture destructive silencieuse. | Explicite |
| ENI-RM-009 | Les données d'un import non vérifiées restent marquées comme telles et ne sont pas présentées comme officiellement certifiées. | Explicite |
| ENI-RM-010 | Une réclamation de note crée un dossier de traitement; elle ne modifie pas la note. Une modification éventuelle suit ENI-RM-008. | Explicite |
| ENI-RM-011 | Un résultat ne peut être rendu visible à l'étudiant avant publication autorisée. | Explicite |
| ENI-RM-012 | Un utilisateur ne peut accéder aux données que si rôle, permission et contexte/périmètre l'autorisent. | Explicite |
| ENI-RM-013 | Une séance active ne peut chevaucher une autre séance active partageant le même enseignant, la même salle ou la même classe. | Explicite |
| ENI-RM-014 | Un document officiel émis possède une référence vérifiable et un historique; sa révocation ne supprime pas sa trace. | Explicite |
| ENI-RM-015 | Les données métier et historiques ne sont pas supprimées en cascade à la suppression d'un compte utilisateur. | Proposition de conservation à faire confirmer |
| ENI-RM-016 | Les barèmes, arrondis, crédits, compensations, règles de passage et décisions de jury sont déterminés par une configuration de règles versionnée. | Besoin explicite, contenu des règles à valider |
| ENI-RM-017 | Les droits du Directeur des études et de la Direction générale sont attribués explicitement et ne découlent pas automatiquement de leur titre. | Explicite |
| ENI-RM-018 | Les phases admission, paiement distant et chatbot ne sont activées qu'après décision explicite de périmètre. | Arbitrage, pas encore règle métier |
| ENI-RM-019 | Une note rejetée peut être corrigée par un nouvel import; la valeur précédente, le statut, l'auteur, la date et le motif de correction restent historisés. | Explicite |
| ENI-RM-020 | Un compte étudiant est lié à un seul dossier actif; les demandes sont rattachées au dossier du compte authentifié, jamais à un identifiant étudiant fourni par le navigateur. | Explicite |
| ENI-RM-021 | Le MCC d’un module avec TP vaut 0,40 × TP + 0,60 × devoir; sans TP, le MCC est la note du devoir. | Confirmé par le commanditaire |
| ENI-RM-022 | La note finale sur 20 vaut (MCC + 2 × examen) ÷ 3. Les notes sont arrondies à deux décimales. | Confirmé par le commanditaire |
| ENI-RM-023 | Une session de rattrapage est proposée pour les modules dont la note finale est inférieure à 10; la meilleure note finale est conservée. | Confirmé par le commanditaire |
| ENI-RM-024 | La moyenne semestrielle est pondérée par les coefficients de la maquette. Les coefficients sont distincts des crédits; un coefficient manquant doit être configuré avant calcul. | Confirmé par le commanditaire |
| ENI-RM-025 | Les crédits d’un module ne sont acquis que si ce module est validé; aucune compensation automatique d’un module non validé n’est appliquée. | Confirmé par le commanditaire |
| ENI-RM-026 | Une absence justifiée donne lieu à une évaluation individuelle de remplacement organisée par l’enseignant; une absence non justifiée reçoit zéro à l’évaluation manquée. | Confirmé par le commanditaire |
| ENI-RM-027 | Seuls les résultats publiés par le chef de département sont visibles par l’étudiant. Celui-ci peut déposer une seule réclamation par module publié, avant l’échéance fixée par le chef, avec une pièce PDF/JPEG/PNG de 10 Mio maximum; la décision et son commentaire lui sont présentés dans son portail. | Confirmé par le commanditaire |
| ENI-RM-028 | Si une réclamation est acceptée, le chef saisit la valeur corrigée de l’évaluation concernée; le SI recalcule le MCC, la note finale, la moyenne semestrielle et les crédits selon les règles confirmées, en conservant une trace de l’ancienne et de la nouvelle valeur. | Confirmé par le commanditaire |
| ENI-RM-029 | Le rattrapage est généralement organisé après les deux semestres. Le chef de département en fixe la date, qui doit être postérieure à la fin des deux semestres; les évaluations de rattrapage ne peuvent être programmées avant cette date. | Confirmé par le commanditaire |

## Transitions à faire approuver

- Campagne : planifiée → ouverte → fermée; réouverture exceptionnelle, puis nouvelle fermeture.
- Note : brouillon → soumise → vérifiée/validée → incluse à la délibération. Une modification post-publication produit une révision.
- Résultat : calculé → à délibérer → délibéré → approuvé → publié; les libellés et autorités exactes restent à confirmer.
- Demande : les statuts de mission sont proposés; règles d'accès, transition, délais et annulation restent à définir.
- Inscription : brouillon → soumise → pièces à compléter/en vérification → validée ou rejetée → active; ce flux est une proposition.
- Import : téléversé → analysé → à corriger → prêt à valider → validé/intégré ou rejeté.
- Après rejet d'une soumission, une correction crée une nouvelle version d'import et ne remplace jamais silencieusement l'historique de la note.
- Document : préparé → vérifié → approuvé → émis → révoqué/expiré; selon type et délégation.

Les diagrammes d'états proposent des transitions minimales et signalent les transitions dépendantes d'une décision institutionnelle.
