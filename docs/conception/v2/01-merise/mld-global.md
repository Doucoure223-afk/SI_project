# MLD global — modèle relationnel logique

## 1. Statut et conventions

Ce MLD logique dérive des [MCD](./mcd-global.mmd) et sous-modèles. Il décrit des relations et clés, pas le SQL PostgreSQL final. Les clés sont des identifiants techniques stables; les références métier (matricule, code de document) restent des contraintes d'unicité distinctes. Les colonnes d'audit système communes (créé le/par, modifié le/par) ne sont pas répétées ci-dessous pour ne pas masquer les relations métier.

`PK` = clé primaire; `FK` = clé étrangère; `UQ` = unicité; `NULL` est permis uniquement lorsque indiqué. Les noms sont en `snake_case`. Les champs de portée facultatifs de `role_assignment` ne remplacent jamais le contrôle d'accès sur les affectations pédagogiques réelles.

## 2. Relations

### Organisation, identité et sécurité

- `institution(id PK, code UQ, name)`
- `department(id PK, institution_id FK→institution, code, name, active, UQ(institution_id, code))`
- `person(id PK, family_name, given_names, birth_date NULL, email NULL, phone NULL, address_line NULL, city NULL, identity_reference NULL)`
- `user_account(id PK, person_id FK→person UQ, login UQ, password_hash, status, activated_at NULL, disabled_at NULL)`
- `role(id PK, code UQ, label)`
- `permission(id PK, code UQ, action, resource)`
- `role_permission(role_id PK/FK→role, permission_id PK/FK→permission)`
- `role_assignment(id PK, user_account_id FK→user_account, role_id FK→role, department_id FK→department NULL, valid_from, valid_until NULL, status)`
- `login_session(id PK, user_account_id FK→user_account, opened_at, expires_at, closed_at NULL, client_fingerprint NULL)`
- `password_reset(id PK, user_account_id FK→user_account, requested_at, expires_at, used_at NULL, token_hash UQ)`
- `audit_event(id PK, actor_account_id FK→user_account NULL, action, resource_type, resource_id, occurred_at, outcome, correlation_id, details_redacted)`

### Référentiels et scolarité

- `academic_year(id PK, code UQ, starts_on, ends_on, status)`
- `academic_period(id PK, academic_year_id FK→academic_year, code, period_type, starts_on, ends_on, UQ(academic_year_id, code))`
- `diploma(id PK, code UQ, label)`
- `study_level(id PK, code UQ, label, order_index)`
- `training_program(id PK, department_id FK→department, diploma_id FK→diploma, code, name, UQ(department_id, code))`
- `program_version(id PK, training_program_id FK→training_program, version_code, effective_from, effective_until NULL, status, UQ(training_program_id, version_code))`
- `academic_class(id PK, program_version_id FK→program_version, academic_year_id FK→academic_year, study_level_id FK→study_level, code, label, status, UQ(academic_year_id, code))`
- `teaching_group(id PK, academic_class_id FK→academic_class, code, label, UQ(academic_class_id, code))`
- `student_profile(id PK, person_id FK→person UQ, matricule UQ, status, entered_on NULL, left_on NULL)`
- `academic_enrollment(id PK, student_profile_id FK→student_profile, academic_year_id FK→academic_year, enrolled_at, status, admin_reference NULL, UQ(student_profile_id, academic_year_id))`
- `enrollment_class_assignment(id PK, academic_enrollment_id FK→academic_enrollment, academic_class_id FK→academic_class, valid_from, valid_until NULL, reason NULL)`
- `group_placement(id PK, enrollment_class_assignment_id FK→enrollment_class_assignment, teaching_group_id FK→teaching_group, valid_from, valid_until NULL)`
- `course_enrollment(id PK, academic_enrollment_id FK→academic_enrollment, course_offering_id FK→course_offering, enrolled_at, status, UQ(academic_enrollment_id, course_offering_id))`

### Pédagogie et affectations

- `teaching_unit(id PK, code UQ, name, description NULL)`
- `teaching_module(id PK, code UQ, name, description NULL, nominal_hours NULL)`
- `program_period(id PK, program_version_id FK→program_version, code, period_type, order_index, UQ(program_version_id, code))`
- `program_unit(id PK, program_period_id FK→program_period, teaching_unit_id FK→teaching_unit, display_order, credits NULL, coefficient NULL, UQ(program_period_id, teaching_unit_id))`
- `unit_module(id PK, teaching_unit_id FK→teaching_unit, teaching_module_id FK→teaching_module, display_order, credits NULL, coefficient NULL, UQ(teaching_unit_id, teaching_module_id))`
- `course_offering(id PK, program_unit_id FK→program_unit, unit_module_id FK→unit_module, academic_class_id FK→academic_class, academic_period_id FK→academic_period, code, status, nominal_hours NULL, UQ(academic_class_id, academic_period_id, code))`
- `teacher_profile(id PK, person_id FK→person UQ, staff_reference NULL UQ, status)`
- `teacher_department_assignment(id PK, teacher_profile_id FK→teacher_profile, department_id FK→department, duty, valid_from, valid_until NULL, status)`
- `teaching_assignment(id PK, teacher_profile_id FK→teacher_profile, course_offering_id FK→course_offering, duty, valid_from, valid_until NULL, status, UQ(teacher_profile_id, course_offering_id, duty, valid_from))`
- `assessment(id PK, course_offering_id FK→course_offering, label, assessment_type, weight, maximum_score, planned_at NULL, status)`

### Notes, import et résultats

- `grade_campaign(id PK, course_offering_id FK→course_offering, status, opens_at, deadline_at, closed_at NULL)`
- `campaign_event(id PK, grade_campaign_id FK→grade_campaign, actor_account_id FK→user_account, old_status NULL, new_status, reason NULL, occurred_at, reopened_until NULL)`
- `campaign_assessment(campaign_id PK/FK→grade_campaign, assessment_id PK/FK→assessment)`
- `grade_submission(id PK, campaign_id FK→grade_campaign, teacher_account_id FK→user_account, submitted_at, status, version_number, UQ(campaign_id, teacher_account_id, version_number))`
- `grade_entry(id PK, course_enrollment_id FK→course_enrollment, assessment_id FK→assessment, created_at, UQ(course_enrollment_id, assessment_id))`
- `grade_revision(id PK, grade_entry_id FK→grade_entry, supersedes_revision_id FK→grade_revision NULL, revision_number, score NULL, status, source_kind, import_row_id FK→import_row NULL, author_account_id FK→user_account, reason NULL, created_at, approved_by FK→user_account NULL, approved_at NULL, UQ(grade_entry_id, revision_number))`
- `grade_submission_line(submission_id PK/FK→grade_submission, grade_entry_id PK/FK→grade_entry, revision_id FK→grade_revision UQ)`
- `import_batch(id PK, import_type, original_filename, file_hash, status, initiated_by FK→user_account, created_at, validated_by FK→user_account NULL, validated_at NULL)`
- `import_row(id PK, import_batch_id FK→import_batch, row_number, raw_payload_redacted, status, anomaly_code NULL, anomaly_detail NULL, matched_student_id FK→student_profile NULL, UQ(import_batch_id, row_number))`
- `deliberation(id PK, academic_class_id FK→academic_class, academic_period_id FK→academic_period, reference UQ, held_at NULL, status, ruleset_version, approved_by FK→user_account NULL, approved_at NULL)`
- `deliberation_participant(id PK, deliberation_id FK→deliberation, user_account_id FK→user_account, duty, attendance_status, recorded_at, UQ(deliberation_id, user_account_id))`
- `academic_result(id PK, academic_enrollment_id FK→academic_enrollment, academic_period_id FK→academic_period, supersedes_result_id FK→academic_result NULL, version_number, average NULL, status, calculated_at, published_at NULL, UQ(academic_enrollment_id, academic_period_id, version_number))`
- `deliberation_decision(id PK, deliberation_id FK→deliberation, academic_result_id FK→academic_result UQ, decision_code, reason NULL, recorded_by FK→user_account, recorded_at)`
- `result_line(id PK, academic_result_id FK→academic_result, course_enrollment_id FK→course_enrollment, module_average NULL, credits_earned NULL, UQ(academic_result_id, course_enrollment_id))`

### Emplois du temps, demandes et documents

- `room(id PK, department_id FK→department NULL, code UQ, name, capacity, status)`
- `teacher_availability(id PK, teacher_profile_id FK→teacher_profile, starts_at, ends_at, status, recurrence_rule NULL, time_zone)`
- `class_session(id PK, course_offering_id FK→course_offering, room_id FK→room, starts_at, ends_at, time_zone, session_type, status, created_by FK→user_account)`
- `session_teacher(session_id PK/FK→class_session, teacher_profile_id PK/FK→teacher_profile, duty)`
- `student_request(id PK, student_profile_id FK→student_profile, number UQ, request_type, responsible_department_id FK→department NULL, assigned_to_account_id FK→user_account NULL, description, status, created_at, completed_at NULL)`
- `request_event(id PK, student_request_id FK→student_request, actor_account_id FK→user_account, old_status NULL, new_status, comment NULL, created_at)`
- `request_message(id PK, student_request_id FK→student_request, author_account_id FK→user_account, body, visible_to_requester, sent_at)`
- `stored_file(id PK, storage_key UQ, original_name, media_type, byte_size, sha256, scan_status, created_at, uploaded_by FK→user_account)`
- `request_attachment(request_id PK/FK→student_request, stored_file_id PK/FK→stored_file, category)`
- `student_document(id PK, student_profile_id FK→student_profile, stored_file_id FK→stored_file, category, uploaded_at, verification_status, verified_by FK→user_account NULL, verified_at NULL)`
- `official_document(id PK, person_id FK→person, source_request_id FK→student_request NULL, stored_file_id FK→stored_file, document_type, number UQ, status, issued_at NULL, issued_by FK→user_account NULL, revoked_at NULL, revoked_by FK→user_account NULL, revocation_reason NULL, verification_token_hash UQ)`
- `announcement(id PK, department_id FK→department NULL, author_account_id FK→user_account, title, body, published_at NULL, expires_at NULL, status)`
- `notification(id PK, user_account_id FK→user_account, channel, event_type, payload_minimal, status, created_at, delivered_at NULL, attempts)`

## 3. Contraintes logiques centrales

1. Une personne a au plus un profil étudiant et un profil enseignant; plusieurs comptes pour une même personne sont interdits sauf décision institutionnelle contraire.
2. `student_profile.matricule`, codes de référentiel et numéros de documents sont uniques dans leur portée institutionnelle.
3. La fin d'effet doit être postérieure au début pour les périodes, affectations et rôles.
4. Chaque inscription annuelle possède au moins une affectation historisée à une classe; les périodes d'affectation d'une même inscription ne se chevauchent pas. Les affectations doivent respecter programme/version/niveau et année; les règles de changement de parcours restent à confirmer.
5. Une inscription pédagogique doit correspondre à la classe active de l'inscription à la date pertinente et à une offre compatible avec sa classe et période.
6. Chaque offre référence un `program_unit` et un `unit_module` de la même UE/programme versionné; la période académique réelle doit correspondre à la période de programme choisie.
7. Les périodes d'affectation à un groupe d'une même affectation de classe ne se chevauchent pas.
8. Les lignes soumises référencent la même note que la révision soumise; une campagne ne couvre que des évaluations de son offre.
9. Une note est unique par inscription pédagogique et évaluation; toute nouvelle valeur ajoute une ligne `grade_revision`.
10. Les notes hors barème, nulles/absentes, absences et rattrapages exigent des codes métier approuvés; `score NULL` n'est pas assimilé à zéro.
11. Une ligne de note importée conserve le lien au lot et à la ligne source; la vérification d'import ne vaut pas validation pédagogique.
12. Un résultat publié est immuable dans sa version. Une correction crée un nouveau résultat/révision lié au précédent avec approbation et audit.
13. Les séances actives ne doivent pas se chevaucher pour une salle, un enseignant ou une classe. Une simple contrainte `UNIQUE` ne suffit pas pour l'intervalle temporel.
14. Une décision de délibération référence une seule version de résultat et une session; la compatibilité étudiant/classe/période entre les deux doit être vérifiée transactionnellement.
15. Une pièce jointe référencée ne doit pas être supprimée en cascade depuis une demande ou un dossier; la suppression de fichier suit une politique de conservation et de preuve.
16. La révocation d'un document change son statut et enregistre qui, quand et pourquoi; elle ne supprime ni son numéro ni son historique.

## 4. Normalisation et règles de suppression

- Les relations d'association (`role_permission`, `program_unit`, `unit_module`, `session_teacher`, `request_attachment`, `grade_submission_line`) résolvent les N:N sans listes de valeurs dans une colonne.
- Les données descriptives des référentiels sont stockées une seule fois. Les libellés de règles/version applicables aux résultats doivent cependant être figés par version de règlement afin d'assurer la reproductibilité.
- Les colonnes calculées persistées (moyennes, crédits acquis) sont des instantanés versionnés du calcul officiel; leur algorithme et sa version doivent être référencés.
- Aucun effacement en cascade depuis `person`, `student_profile`, `grade_entry`, `academic_result`, `official_document` ou `audit_event`. Préférer désactivation/anonymisation contrôlée et conservation.
- Suppression physique des brouillons ou fichiers non validés seulement après une politique de rétention approuvée; les références d'audit et empreintes ne doivent pas être détruites sans décision légale.
- La conformité exacte à la 3FN est attendue pour les données maîtres; les instantanés de résultats sont une dénormalisation intentionnelle de traçabilité, pas une table de calcul mutable.

## 5. Notes de mise en œuvre différées

Le SQL PostgreSQL devra ajouter checks de bornes, index de recherche, index partiels d'état, contraintes temporelles d'exclusion (par exemple avec `btree_gist`), stratégie d'identifiants, chiffrement et politiques de sauvegarde. Ces choix techniques ne font pas partie du MLD conceptuel et doivent être testés sur le schéma physique avant mise en production.
