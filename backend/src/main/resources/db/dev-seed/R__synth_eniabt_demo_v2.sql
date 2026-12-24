-- DONNÉES DE DÉMONSTRATION SYNTHÉTIQUES (profil dev uniquement — zéro donnée personnelle réelle)
-- Lot : SYNTH_ENIABT_DEMO_V2 (idempotent, compatible base neuve V1..V19 et base locale existante)

DO $$
DECLARE
  v_etab_id UUID;
  v_dept_git_id UUID;
  v_year_id UUID;
  v_sem_s5_id UUID;
  v_filiere_id UUID;
  v_classe_l3_id UUID;
  v_promo_l3_id UUID;
  v_prog_l3_id UUID;
  v_admin_id UUID;
  v_type_dev_id UUID;
  v_type_tp_id UUID;
  v_type_exam_id UUID;
  v_ue1_id UUID;
  v_ue2_id UUID;
  v_ue3_id UUID;
  v_pue1_id UUID;
  v_pue2_id UUID;
  v_pue3_id UUID;
  v_ec1_id UUID;
  v_ec2_id UUID;
  v_ec3_id UUID;
  v_ec4_id UUID;
  v_ec5_id UUID;
  v_uel1_id UUID;
  v_uel2_id UUID;
  v_uel3_id UUID;
  v_uel4_id UUID;
  v_uel5_id UUID;
  v_ens1_id UUID;
  v_ens2_id UUID;
  v_ens3_id UUID;
  v_aff1_id UUID;
  v_aff2_id UUID;
  v_aff3_id UUID;
  v_aff4_id UUID;
  v_aff5_id UUID;
  v_camp_open_id UUID;
  v_camp_closed_id UUID;
  v_ev1_id UUID;
  v_ev2_id UUID;
  v_ev3_id UUID;
  v_ev4_id UUID;
  v_ev5_id UUID;
  v_ev6_id UUID;
  v_delib_pub_id UUID;
  v_delib_prep_id UUID;
  v_stud_rec RECORD;
  v_first_stud_id UUID;
  v_first_res_ec_id UUID;
  v_second_stud_id UUID;
  v_second_res_ec_id UUID;
  v_third_stud_id UUID;
  v_third_res_ec_id UUID;
  v_ins_id UUID;
  v_iec_id UUID;
  v_idx INTEGER := 0;
  v_score NUMERIC(6,2);
BEGIN
  SELECT id INTO v_etab_id FROM etablissement WHERE code = 'ENI-ABT' LIMIT 1;
  SELECT id INTO v_year_id FROM annee_academique WHERE statut = 'OUVERTE' ORDER BY date_debut DESC LIMIT 1;
  SELECT id INTO v_admin_id FROM utilisateur WHERE login = 'admin' LIMIT 1;
  SELECT id INTO v_type_dev_id FROM type_evaluation WHERE code = 'DEVOIR' LIMIT 1;
  SELECT id INTO v_type_tp_id FROM type_evaluation WHERE code = 'TRAVAUX_PRATIQUES' LIMIT 1;
  SELECT id INTO v_type_exam_id FROM type_evaluation WHERE code = 'EXAMEN' LIMIT 1;

  IF v_etab_id IS NULL OR v_year_id IS NULL THEN
    RETURN;
  END IF;

  -- 1. Département GIT + Filière + Classe + Promotion + Programme + Semestre S5
  INSERT INTO departement (id, etablissement_id, code, libelle, actif)
  VALUES ('20000000-0000-0000-0000-000000000010', v_etab_id, 'GIT', 'Génie Informatique et Télécommunications [SYNTH_ENIABT_DEMO_V2]', true)
  ON CONFLICT (code) DO NOTHING;
  SELECT id INTO v_dept_git_id FROM departement WHERE code = 'GIT';

  INSERT INTO filiere (id, departement_id, code, libelle, actif)
  VALUES ('20000000-0000-0000-0000-000000000020', v_dept_git_id, 'SYNTH-GIT-LIC', 'Licence GIT [DONNÉES DE DÉMONSTRATION]', true)
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_filiere_id FROM filiere WHERE departement_id = v_dept_git_id ORDER BY code LIMIT 1;

  INSERT INTO classe (id, code, libelle, cycle, niveau)
  VALUES ('20000000-0000-0000-0000-000000000030', 'SYNTH-L3', 'Licence 3 GIT [DONNÉES DE DÉMONSTRATION]', 'Licence', 'L3')
  ON CONFLICT (code) DO NOTHING;
  SELECT id INTO v_classe_l3_id FROM classe WHERE code = 'SYNTH-L3';

  INSERT INTO promotion (id, classe_id, annee_id, code, libelle, statut)
  VALUES ('20000000-0000-0000-0000-000000000040', v_classe_l3_id, v_year_id, 'SYNTH-L3-GL-2026', 'L3 Génie Logiciel 2026-2027 [DEMO]', 'ACTIVE')
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_promo_l3_id FROM promotion WHERE code = 'SYNTH-L3-GL-2026' LIMIT 1;
  IF v_promo_l3_id IS NULL THEN
    SELECT id INTO v_promo_l3_id FROM promotion WHERE classe_id = v_classe_l3_id LIMIT 1;
  END IF;

  INSERT INTO programme_pedagogique (id, filiere_id, classe_id, code, version, date_effet_debut, statut)
  VALUES ('20000000-0000-0000-0000-000000000050', v_filiere_id, v_classe_l3_id, 'SYNTH-PROG-GL-L3', '2026.1', '2026-10-01', 'ACTIF')
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_prog_l3_id FROM programme_pedagogique WHERE code = 'SYNTH-PROG-GL-L3' LIMIT 1;
  IF v_prog_l3_id IS NULL THEN
    SELECT id INTO v_prog_l3_id FROM programme_pedagogique WHERE filiere_id = v_filiere_id LIMIT 1;
  END IF;

  INSERT INTO semestre (id, annee_id, code, libelle, date_debut, date_fin, ordre)
  VALUES ('20000000-0000-0000-0000-000000000060', v_year_id, 'SYNTH-S5', 'Semestre 5 GIT [DEMO]', '2026-10-01', '2027-02-20', 5)
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_sem_s5_id FROM semestre WHERE code = 'SYNTH-S5' LIMIT 1;
  IF v_sem_s5_id IS NULL THEN
    SELECT id INTO v_sem_s5_id FROM semestre WHERE annee_id = v_year_id ORDER BY ordre LIMIT 1;
  END IF;

  -- 2. UE & EC synthétiques GIT
  INSERT INTO unite_enseignement (id, code_ue, intitule, credits_prevus, semestre_id)
  VALUES
    ('20000000-0000-0000-0000-000000000101', 'SYNTH-UE-GL1', 'Génie Logiciel Avancé [DEMO]', 6, v_sem_s5_id),
    ('20000000-0000-0000-0000-000000000102', 'SYNTH-UE-BDD1', 'Systèmes de Données [DEMO]', 6, v_sem_s5_id),
    ('20000000-0000-0000-0000-000000000103', 'SYNTH-UE-RES1', 'Réseaux & Sécurité [DEMO]', 4, v_sem_s5_id)
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_ue1_id FROM unite_enseignement WHERE code_ue = 'SYNTH-UE-GL1' LIMIT 1;
  SELECT id INTO v_ue2_id FROM unite_enseignement WHERE code_ue = 'SYNTH-UE-BDD1' LIMIT 1;
  SELECT id INTO v_ue3_id FROM unite_enseignement WHERE code_ue = 'SYNTH-UE-RES1' LIMIT 1;

  INSERT INTO element_constitutif (id, code_ec, intitule, volume_cm, volume_td, volume_tp, volume_total_affiche, credits_prevus)
  VALUES
    ('20000000-0000-0000-0000-000000000111', 'SYNTH-EC-POO', 'Programmation Orientée Objet [DEMO]', 20, 10, 20, 50, 3),
    ('20000000-0000-0000-0000-000000000112', 'SYNTH-EC-UML', 'Modélisation UML [DEMO]', 15, 15, 10, 40, 3),
    ('20000000-0000-0000-0000-000000000113', 'SYNTH-EC-SQL', 'Bases de Données Relationnelles [DEMO]', 20, 10, 15, 45, 3),
    ('20000000-0000-0000-0000-000000000114', 'SYNTH-EC-NOSQL', 'Bases NoSQL [DEMO]', 15, 10, 15, 40, 3),
    ('20000000-0000-0000-0000-000000000115', 'SYNTH-EC-NET', 'Administration Réseaux [DEMO]', 20, 10, 20, 50, 4)
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_ec1_id FROM element_constitutif WHERE code_ec = 'SYNTH-EC-POO' LIMIT 1;
  SELECT id INTO v_ec2_id FROM element_constitutif WHERE code_ec = 'SYNTH-EC-UML' LIMIT 1;
  SELECT id INTO v_ec3_id FROM element_constitutif WHERE code_ec = 'SYNTH-EC-SQL' LIMIT 1;
  SELECT id INTO v_ec4_id FROM element_constitutif WHERE code_ec = 'SYNTH-EC-NOSQL' LIMIT 1;
  SELECT id INTO v_ec5_id FROM element_constitutif WHERE code_ec = 'SYNTH-EC-NET' LIMIT 1;

  INSERT INTO programme_ue (id, programme_id, ue_id, ordre, credits_programme)
  VALUES
    ('20000000-0000-0000-0000-000000000121', v_prog_l3_id, v_ue1_id, 1, 6),
    ('20000000-0000-0000-0000-000000000122', v_prog_l3_id, v_ue2_id, 2, 6),
    ('20000000-0000-0000-0000-000000000123', v_prog_l3_id, v_ue3_id, 3, 4)
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_pue1_id FROM programme_ue WHERE programme_id = v_prog_l3_id AND ue_id = v_ue1_id LIMIT 1;
  SELECT id INTO v_pue2_id FROM programme_ue WHERE programme_id = v_prog_l3_id AND ue_id = v_ue2_id LIMIT 1;
  SELECT id INTO v_pue3_id FROM programme_ue WHERE programme_id = v_prog_l3_id AND ue_id = v_ue3_id LIMIT 1;

  INSERT INTO ue_element (id, programme_ue_id, ec_id, ordre, credits_ec_dans_ue, coefficient)
  VALUES
    ('20000000-0000-0000-0000-000000000131', v_pue1_id, v_ec1_id, 1, 3, 2.000),
    ('20000000-0000-0000-0000-000000000132', v_pue1_id, v_ec2_id, 2, 3, 1.500),
    ('20000000-0000-0000-0000-000000000133', v_pue2_id, v_ec3_id, 1, 3, 2.000),
    ('20000000-0000-0000-0000-000000000134', v_pue2_id, v_ec4_id, 2, 3, 1.500),
    ('20000000-0000-0000-0000-000000000135', v_pue3_id, v_ec5_id, 1, 4, 2.000)
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_uel1_id FROM ue_element WHERE programme_ue_id = v_pue1_id AND ec_id = v_ec1_id LIMIT 1;
  SELECT id INTO v_uel2_id FROM ue_element WHERE programme_ue_id = v_pue1_id AND ec_id = v_ec2_id LIMIT 1;
  SELECT id INTO v_uel3_id FROM ue_element WHERE programme_ue_id = v_pue2_id AND ec_id = v_ec3_id LIMIT 1;
  SELECT id INTO v_uel4_id FROM ue_element WHERE programme_ue_id = v_pue2_id AND ec_id = v_ec4_id LIMIT 1;
  SELECT id INTO v_uel5_id FROM ue_element WHERE programme_ue_id = v_pue3_id AND ec_id = v_ec5_id LIMIT 1;

  -- 3. Enseignants & Étudiants synthétiques (100% fictifs .example.test)
  INSERT INTO enseignant (id, matricule_enseignant, nom, prenoms, email, statut)
  VALUES
    ('20000000-0000-0000-0000-000000000201', 'SYNTH-ENS-201', 'Keïta', 'Sékou [DEMO]', 'sekou.keita@example.test', 'ACTIF'),
    ('20000000-0000-0000-0000-000000000202', 'SYNTH-ENS-202', 'Ballo', 'Mariam [DEMO]', 'mariam.ballo@example.test', 'ACTIF'),
    ('20000000-0000-0000-0000-000000000203', 'SYNTH-ENS-203', 'Cissé', 'Oumar [DEMO]', 'oumar.cisse@example.test', 'ACTIF')
  ON CONFLICT (matricule_enseignant) DO NOTHING;
  SELECT id INTO v_ens1_id FROM enseignant WHERE matricule_enseignant = 'SYNTH-ENS-201' LIMIT 1;
  SELECT id INTO v_ens2_id FROM enseignant WHERE matricule_enseignant = 'SYNTH-ENS-202' LIMIT 1;
  SELECT id INTO v_ens3_id FROM enseignant WHERE matricule_enseignant = 'SYNTH-ENS-203' LIMIT 1;

  INSERT INTO etudiant (id, matricule, nom, prenoms, email, statut)
  VALUES
    ('20000000-0000-0000-0000-000000000301', 'SYNTH-2026-201', 'Sidibé', 'Fatoumata [DEMO]', 'fatoumata.sidibe@example.test', 'ACTIF'),
    ('20000000-0000-0000-0000-000000000302', 'SYNTH-2026-202', 'Maïga', 'Ibrahim [DEMO]', 'ibrahim.maiga@example.test', 'ACTIF'),
    ('20000000-0000-0000-0000-000000000303', 'SYNTH-2026-203', 'Sangare', 'Kadiatou [DEMO]', 'kadiatou.sangare@example.test', 'ACTIF'),
    ('20000000-0000-0000-0000-000000000304', 'SYNTH-2026-204', 'Togola', 'Mamadou [DEMO]', 'mamadou.togola@example.test', 'ACTIF'),
    ('20000000-0000-0000-0000-000000000305', 'SYNTH-2026-205', 'Doumbia', 'Aïssata [DEMO]', 'aissata.doumbia@example.test', 'ACTIF')
  ON CONFLICT (matricule) DO NOTHING;

  -- 4. Affectations pédagogiques
  INSERT INTO affectation_enseignement (id, enseignant_id, ue_element_id, date_debut, role_enseignement, statut)
  VALUES
    ('20000000-0000-0000-0000-000000000401', v_ens1_id, v_uel1_id, '2026-10-01', 'TITULAIRE', 'ACTIVE'),
    ('20000000-0000-0000-0000-000000000402', v_ens1_id, v_uel2_id, '2026-10-01', 'TITULAIRE', 'ACTIVE'),
    ('20000000-0000-0000-0000-000000000403', v_ens2_id, v_uel3_id, '2026-10-01', 'TITULAIRE', 'ACTIVE'),
    ('20000000-0000-0000-0000-000000000404', v_ens2_id, v_uel4_id, '2026-10-01', 'TITULAIRE', 'ACTIVE'),
    ('20000000-0000-0000-0000-000000000405', v_ens3_id, v_uel5_id, '2026-10-01', 'TITULAIRE', 'ACTIVE')
  ON CONFLICT DO NOTHING;
  SELECT id INTO v_aff1_id FROM affectation_enseignement WHERE ue_element_id = v_uel1_id LIMIT 1;
  SELECT id INTO v_aff2_id FROM affectation_enseignement WHERE ue_element_id = v_uel2_id LIMIT 1;
  SELECT id INTO v_aff3_id FROM affectation_enseignement WHERE ue_element_id = v_uel3_id LIMIT 1;
  SELECT id INTO v_aff4_id FROM affectation_enseignement WHERE ue_element_id = v_uel4_id LIMIT 1;
  SELECT id INTO v_aff5_id FROM affectation_enseignement WHERE ue_element_id = v_uel5_id LIMIT 1;

  -- 5. Campagnes & Évaluations
  INSERT INTO campagne_saisie (id, libelle, annee_id, date_ouverture, date_fermeture, statut, responsable_id)
  VALUES
    ('20000000-0000-0000-0000-000000000501', 'Campagne S5 GIT — Session Normale [DEMO]', v_year_id, now() - interval '15 days', now() + interval '15 days', 'OUVERTE', v_admin_id),
    ('20000000-0000-0000-0000-000000000502', 'Campagne S5 GIT — Devoirs [DEMO]', v_year_id, now() - interval '45 days', now() - interval '20 days', 'FERMEE', v_admin_id)
  ON CONFLICT (id) DO NOTHING;
  v_camp_open_id := '20000000-0000-0000-0000-000000000501';
  v_camp_closed_id := '20000000-0000-0000-0000-000000000502';

  INSERT INTO evaluation (id, affectation_id, type_evaluation_id, libelle, date_evaluation, bareme, session, statut)
  VALUES
    ('20000000-0000-0000-0000-000000000601', v_aff1_id, v_type_dev_id, 'Devoir 1 POO [DEMO]', now() - interval '30 days', 20, 'NORMALE', 'VALIDEE'),
    ('20000000-0000-0000-0000-000000000602', v_aff1_id, v_type_tp_id, 'TP 1 POO [DEMO]', now() - interval '25 days', 20, 'NORMALE', 'VALIDEE'),
    ('20000000-0000-0000-0000-000000000603', v_aff1_id, v_type_exam_id, 'Examen Final POO [DEMO]', now() - interval '10 days', 20, 'NORMALE', 'VALIDEE'),
    ('20000000-0000-0000-0000-000000000604', v_aff2_id, v_type_dev_id, 'Devoir UML [DEMO]', now() - interval '18 days', 20, 'NORMALE', 'SOUMISE'),
    ('20000000-0000-0000-0000-000000000605', v_aff3_id, v_type_dev_id, 'Devoir SQL [DEMO]', now() - interval '12 days', 20, 'NORMALE', 'BROUILLON'),
    ('20000000-0000-0000-0000-000000000606', v_aff5_id, v_type_exam_id, 'Examen Réseaux [DEMO]', now() - interval '8 days', 20, 'NORMALE', 'VALIDEE')
  ON CONFLICT (id) DO NOTHING;
  v_ev1_id := '20000000-0000-0000-0000-000000000601';
  v_ev2_id := '20000000-0000-0000-0000-000000000602';
  v_ev3_id := '20000000-0000-0000-0000-000000000603';
  v_ev4_id := '20000000-0000-0000-0000-000000000604';
  v_ev5_id := '20000000-0000-0000-0000-000000000605';
  v_ev6_id := '20000000-0000-0000-0000-000000000606';

  -- 6. Délibérations (1 PUBLIEE, 1 PREPAREE) + Rattrapage
  INSERT INTO deliberation (id, annee_id, semestre_id, departement_id, date_deliberation, type_session, statut, date_limite_reclamation)
  VALUES
    ('20000000-0000-0000-0000-000000000701', v_year_id, v_sem_s5_id, v_dept_git_id, now() - interval '5 days', 'NORMALE', 'PUBLIEE', now() + interval '10 days'),
    ('20000000-0000-0000-0000-000000000702', v_year_id, v_sem_s5_id, v_dept_git_id, now() - interval '1 day', 'RATTRAPAGE', 'PREPAREE', now() + interval '15 days')
  ON CONFLICT (id) DO NOTHING;
  v_delib_pub_id := '20000000-0000-0000-0000-000000000701';
  v_delib_prep_id := '20000000-0000-0000-0000-000000000702';

  IF v_admin_id IS NOT NULL THEN
    INSERT INTO calendrier_rattrapage (id, departement_id, annee_id, date_session, defini_par_id)
    VALUES ('20000000-0000-0000-0000-000000000750', v_dept_git_id, v_year_id, '2027-08-15 08:30:00+00', v_admin_id)
    ON CONFLICT (departement_id, annee_id) DO NOTHING;
  END IF;

  -- 7. Inscriptions + Notes + Résultats EC + Réclamations pour les étudiants SYNTH-2026-20x
  FOR v_stud_rec IN
    SELECT id, matricule FROM etudiant WHERE matricule LIKE 'SYNTH-2026-20%' ORDER BY matricule
  LOOP
    v_idx := v_idx + 1;

    SELECT id INTO v_ins_id
    FROM inscription_pedagogique
    WHERE etudiant_id = v_stud_rec.id AND promotion_id = v_promo_l3_id
    LIMIT 1;

    IF v_ins_id IS NULL THEN
      v_ins_id := gen_random_uuid();
      INSERT INTO inscription_pedagogique (id, etudiant_id, promotion_id, programme_id, date_inscription, statut, numero_inscription)
      VALUES (v_ins_id, v_stud_rec.id, v_promo_l3_id, v_prog_l3_id, '2026-10-05', 'VALIDEE', 'SYNTH-INS-' || v_stud_rec.matricule)
      ON CONFLICT DO NOTHING;
    END IF;

    -- Inscription EC pour POO (v_uel1_id)
    SELECT id INTO v_iec_id FROM inscription_ec WHERE inscription_id = v_ins_id AND ue_element_id = v_uel1_id LIMIT 1;
    IF v_iec_id IS NULL THEN
      v_iec_id := gen_random_uuid();
      INSERT INTO inscription_ec (id, inscription_id, ue_element_id, origine, statut)
      VALUES (v_iec_id, v_ins_id, v_uel1_id, 'OBLIGATOIRE', 'INSCRIT')
      ON CONFLICT DO NOTHING;
    END IF;

    v_score := LEAST(19.0, 9.5 + (v_idx * 1.75));
    IF NOT EXISTS (SELECT 1 FROM note WHERE inscription_ec_id = v_iec_id AND evaluation_id = v_ev1_id) THEN
      INSERT INTO note (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie, utilisateur_saisie_id)
      VALUES (v_iec_id, v_ev1_id, v_score, 'VALIDEE', 'PORTAIL_ENSEIGNANT', v_admin_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM note WHERE inscription_ec_id = v_iec_id AND evaluation_id = v_ev2_id) THEN
      INSERT INTO note (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie, utilisateur_saisie_id)
      VALUES (v_iec_id, v_ev2_id, LEAST(19.5, v_score + 0.5), 'VALIDEE', 'PORTAIL_ENSEIGNANT', v_admin_id);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM note WHERE inscription_ec_id = v_iec_id AND evaluation_id = v_ev3_id) THEN
      INSERT INTO note (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie, utilisateur_saisie_id)
      VALUES (v_iec_id, v_ev3_id, LEAST(18.5, v_score - 0.5), 'VALIDEE', 'PORTAIL_ENSEIGNANT', v_admin_id);
    END IF;

    -- Résultat EC de démonstration (rattaché à la délibération publiée)
    IF NOT EXISTS (SELECT 1 FROM resultat_ec WHERE inscription_ec_id = v_iec_id AND deliberation_id = v_delib_pub_id) THEN
      INSERT INTO resultat_ec (id, inscription_ec_id, mcc, nef, moyenne, coefficient_applique, statut_validation, credits_obtenus, deliberation_id, version_resultat)
      VALUES (
        gen_random_uuid(),
        v_iec_id,
        v_score,
        LEAST(18.5, v_score - 0.5),
        v_score,
        2.000,
        CASE WHEN v_score >= 10 THEN 'VALIDE' ELSE 'NON_VALIDE' END,
        CASE WHEN v_score >= 10 THEN 3 ELSE 0 END,
        v_delib_pub_id,
        'SYNTH_DEMO_V2'
      );
    END IF;

    IF v_idx = 1 THEN
      v_first_stud_id := v_stud_rec.id;
      SELECT id INTO v_first_res_ec_id FROM resultat_ec WHERE inscription_ec_id = v_iec_id AND deliberation_id = v_delib_pub_id LIMIT 1;
    ELSIF v_idx = 2 THEN
      v_second_stud_id := v_stud_rec.id;
      SELECT id INTO v_second_res_ec_id FROM resultat_ec WHERE inscription_ec_id = v_iec_id AND deliberation_id = v_delib_pub_id LIMIT 1;
    ELSIF v_idx = 3 THEN
      v_third_stud_id := v_stud_rec.id;
      SELECT id INTO v_third_res_ec_id FROM resultat_ec WHERE inscription_ec_id = v_iec_id AND deliberation_id = v_delib_pub_id LIMIT 1;
    END IF;

    -- Inscription EC pour UML (SOUMISE) & SQL (BROUILLON)
    SELECT id INTO v_iec_id FROM inscription_ec WHERE inscription_id = v_ins_id AND ue_element_id = v_uel2_id LIMIT 1;
    IF v_iec_id IS NULL THEN
      v_iec_id := gen_random_uuid();
      INSERT INTO inscription_ec (id, inscription_id, ue_element_id, origine, statut)
      VALUES (v_iec_id, v_ins_id, v_uel2_id, 'OBLIGATOIRE', 'INSCRIT')
      ON CONFLICT DO NOTHING;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM note WHERE inscription_ec_id = v_iec_id AND evaluation_id = v_ev4_id) THEN
      INSERT INTO note (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie, utilisateur_saisie_id)
      VALUES (v_iec_id, v_ev4_id, LEAST(18.0, 10.0 + v_idx * 1.2), 'SOUMISE', 'PORTAIL_ENSEIGNANT', v_admin_id);
    END IF;

    SELECT id INTO v_iec_id FROM inscription_ec WHERE inscription_id = v_ins_id AND ue_element_id = v_uel3_id LIMIT 1;
    IF v_iec_id IS NULL THEN
      v_iec_id := gen_random_uuid();
      INSERT INTO inscription_ec (id, inscription_id, ue_element_id, origine, statut)
      VALUES (v_iec_id, v_ins_id, v_uel3_id, 'OBLIGATOIRE', 'INSCRIT')
      ON CONFLICT DO NOTHING;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM note WHERE inscription_ec_id = v_iec_id AND evaluation_id = v_ev5_id) THEN
      INSERT INTO note (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie, utilisateur_saisie_id)
      VALUES (v_iec_id, v_ev5_id, LEAST(17.5, 9.0 + v_idx * 1.3), 'BROUILLON', 'PORTAIL_ENSEIGNANT', v_admin_id);
    END IF;
  END LOOP;

  -- 8. Réclamations étudiantes de démonstration (SOUMISE, ACCEPTEE, REJETEE)
  IF v_first_stud_id IS NOT NULL AND v_first_res_ec_id IS NOT NULL THEN
    INSERT INTO reclamation_note (reference_unique, resultat_ec_id, deliberation_id, etudiant_id, motif, statut)
    VALUES ('SYNTH-REC-2026-001', v_first_res_ec_id, v_delib_pub_id, v_first_stud_id, 'Vérification souhaitée de la note de TP1 POO [DONNÉES DE DÉMONSTRATION].', 'SOUMISE')
    ON CONFLICT (reference_unique) DO NOTHING;
  END IF;

  IF v_second_stud_id IS NOT NULL AND v_second_res_ec_id IS NOT NULL AND v_admin_id IS NOT NULL THEN
    INSERT INTO reclamation_note (reference_unique, resultat_ec_id, deliberation_id, etudiant_id, motif, statut, decideur_id, date_decision, commentaire_decision)
    VALUES ('SYNTH-REC-2026-002', v_second_res_ec_id, v_delib_pub_id, v_second_stud_id, 'Erreur de report sur la copie de devoir 1 [DEMO].', 'ACCEPTEE', v_admin_id, now() - interval '2 days', 'Note corrigée après vérification de la copie.')
    ON CONFLICT (reference_unique) DO NOTHING;
  END IF;

  IF v_third_stud_id IS NOT NULL AND v_third_res_ec_id IS NOT NULL AND v_admin_id IS NOT NULL THEN
    INSERT INTO reclamation_note (reference_unique, resultat_ec_id, deliberation_id, etudiant_id, motif, statut, decideur_id, date_decision, commentaire_decision)
    VALUES ('SYNTH-REC-2026-003', v_third_res_ec_id, v_delib_pub_id, v_third_stud_id, 'Demande de révision du barème [DEMO].', 'REJETEE', v_admin_id, now() - interval '1 day', 'Barème conforme au procès-verbal d’examen.')
    ON CONFLICT (reference_unique) DO NOTHING;
  END IF;
END $$;
