package ml.eniabt.si.teacher;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/enseignants/me")
public class TeacherPortalController {
  private static final BigDecimal TWENTY = BigDecimal.valueOf(20);

  private final JdbcTemplate jdbc;
  private final TeacherAccessGuard accessGuard;

  public TeacherPortalController(JdbcTemplate jdbc, TeacherAccessGuard accessGuard) {
    this.jdbc = jdbc;
    this.accessGuard = accessGuard;
  }

  @GetMapping("/profil")
  public Map<String, Object> profile(Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    return jdbc.query("""
        select e.id, e.matricule_enseignant as code, e.nom, e.prenoms, e.email,
               u.login, count(distinct i.departement_id) as departments
        from enseignant e
        join utilisateur u on u.enseignant_id = e.id
        left join intervention_departement i on i.enseignant_id = e.id
          and i.statut = 'ACTIVE' and i.date_debut <= current_date
          and (i.date_fin is null or i.date_fin >= current_date)
        where e.id = ?
        group by e.id, u.login
        """, rs -> {
      if (!rs.next()) throw notFound("Fiche enseignant introuvable.");
      return Map.of(
          "id", rs.getObject("id"),
          "code", rs.getString("code"),
          "nom", rs.getString("nom"),
          "prenoms", rs.getString("prenoms"),
          "email", rs.getString("email") == null ? "" : rs.getString("email"),
          "login", rs.getString("login"),
          "departments", rs.getInt("departments"));
    }, teacherId);
  }

  @GetMapping("/cours")
  public List<Map<String, Object>> courses(Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    return jdbc.queryForList("""
        select ae.id as assignment_id, ae.ue_element_id as course_unit_id,
               ae.role_enseignement as duty, ae.date_debut as valid_from, ae.date_fin as valid_until,
               ec.code_ec as course_code, ec.intitule as course_label,
               p.id as program_id, p.code as program_code, c.id as class_id,
               c.code as class_code, c.libelle as class_label,
               d.id as department_id, d.code as department_code, d.libelle as department_label,
               count(distinct ip.id) filter (where ip.statut = 'VALIDEE') as enrolled_students
        from affectation_enseignement ae
        join enseignant e on e.id = ae.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id and p.statut = 'ACTIF'
        join classe c on c.id = p.classe_id
        join filiere f on f.id = p.filiere_id
        join departement d on d.id = f.departement_id
        left join inscription_pedagogique ip on ip.programme_id = p.id
        where ae.enseignant_id = ? and e.statut = 'ACTIF' and ae.statut = 'ACTIVE'
          and ae.date_debut <= current_date and (ae.date_fin is null or ae.date_fin >= current_date)
        group by ae.id, ec.code_ec, ec.intitule, p.id, p.code, c.id, c.code, c.libelle,
                 d.id, d.code, d.libelle, f.libelle
        order by f.libelle, c.code, ec.code_ec
        """, teacherId);
  }

  @GetMapping("/emploi-du-temps")
  public List<Map<String, Object>> schedule(
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate until,
      Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    LocalDate start = from == null ? LocalDate.now().minusDays(30) : from;
    LocalDate end = until == null ? LocalDate.now().plusMonths(6) : until;
    if (end.isBefore(start) || end.isAfter(start.plusYears(1))) {
      throw badRequest("La période doit être cohérente et ne pas dépasser un an.");
    }
    return jdbc.queryForList("""
        select s.id, s.date_seance, s.type_seance, s.statut,
               c.heure_debut, c.heure_fin, ec.code_ec as course_code, ec.intitule as course,
               p.code as promotion, p.libelle as promotion_label,
               sa.code_salle as room_code, sa.nom as room,
               et.reference as timetable_reference, et.version as timetable_version
        from seance_cours s
        join emploi_temps et on et.id = s.emploi_temps_id
        join creneau_horaire c on c.id = s.creneau_id
        join element_constitutif ec on ec.id = s.element_constitutif_id
        join promotion p on p.id = s.promotion_id
        join salle sa on sa.id = s.salle_id
        where s.enseignant_id = ? and s.date_seance between ? and ?
          and upper(s.statut) not in ('ANNULEE', 'ANNULE', 'CANCELLED')
        order by s.date_seance, c.heure_debut
        """, teacherId, start, end);
  }

  @GetMapping("/evaluations")
  public List<Map<String, Object>> evaluations(Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    return jdbc.queryForList("""
        select ev.id, ev.libelle, ev.date_evaluation, ev.bareme, ev.session, ev.statut,
               te.code as type_code, te.libelle as type_label, te.categorie,
               ec.code_ec as course_code, ec.intitule as course_label,
               p.code as program_code, c.code as class_code, c.libelle as class_label,
               d.id as department_id, d.libelle as department_label,
               (select count(*) from note n where n.evaluation_id = ev.id) as graded_students,
               (select count(*) from inscription_pedagogique ip
                join inscription_ec ie on ie.inscription_id = ip.id
                where ip.programme_id = p.id and ip.statut = 'VALIDEE'
                  and ie.ue_element_id = ae.ue_element_id and ie.statut in ('INSCRITE', 'VALIDEE'))
                  as enrolled_students,
               (select count(*) from campagne_saisie cs
                where cs.perimetre_json ->> 'departmentId' = d.id::text
                  and cs.statut = 'OUVERTE' and now() between cs.date_ouverture and cs.date_fermeture)
                  as open_campaigns
        from evaluation ev
        join type_evaluation te on te.id = ev.type_evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join classe c on c.id = p.classe_id
        join filiere f on f.id = p.filiere_id
        join departement d on d.id = f.departement_id
        join element_constitutif ec on ec.id = ue.ec_id
        where ae.enseignant_id = ?
        order by ev.date_evaluation desc
        """, teacherId);
  }

  @GetMapping("/evaluations/{evaluationId}/notes")
  public List<Map<String, Object>> grades(
      @PathVariable UUID evaluationId, Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    UUID courseUnitId = requireOwnedEvaluation(teacherId, evaluationId);
    return jdbc.queryForList("""
        select ie.id as inscription_ec_id, e.id as student_id, e.matricule,
               e.nom, e.prenoms, n.id as note_id,
               case when n.id is null then null
                    else round(n.valeur * 20 / ev.bareme, 2) end as score,
               n.statut_note as grade_status,
               coalesce(abs.statut, 'AUCUNE') as absence_status,
               abs.motif as absence_reason
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join inscription_pedagogique ip on ip.programme_id = pu.programme_id and ip.statut = 'VALIDEE'
        join etudiant e on e.id = ip.etudiant_id and e.statut = 'ACTIF'
        join inscription_ec ie on ie.inscription_id = ip.id and ie.ue_element_id = ue.id
          and ie.statut in ('INSCRITE', 'VALIDEE')
        left join note n on n.inscription_ec_id = ie.id and n.evaluation_id = ev.id
          and n.composante_id is null
        left join absence_evaluation abs on abs.inscription_ec_id = ie.id and abs.evaluation_id = ev.id
        where ev.id = ? and ue.id = ?
        order by e.nom, e.prenoms, e.matricule
        """, evaluationId, courseUnitId);
  }

  @PutMapping("/evaluations/{evaluationId}/notes")
  @Transactional
  public Map<String, Object> saveGrades(
      @PathVariable UUID evaluationId,
      @RequestBody GradeBatch input,
      Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    UUID actorId = userId(authentication);
    UUID courseUnitId = requireOwnedEvaluation(teacherId, evaluationId);
    requireWriteAccess(teacherId, evaluationId);
    if (input == null || input.grades() == null || input.grades().isEmpty()) {
      throw badRequest("Saisissez au moins une note ou une absence.");
    }
    jdbc.update("""
        update soumission_note set statut = 'SUPERSEDEE'
        where evaluation_id = ? and enseignant_id = ? and statut = 'SOUMISE'
        """, evaluationId, teacherId);
    Integer scale = jdbc.queryForObject("select round(bareme)::int from evaluation where id = ?",
        Integer.class, evaluationId);
    if (scale == null || scale <= 0) throw conflict("Le barème de l’évaluation est invalide.");
    int saved = 0;
    for (GradeInput grade : input.grades()) {
      if (grade == null || grade.inscriptionEcId() == null) {
        throw badRequest("Chaque ligne doit identifier un étudiant inscrit au cours.");
      }
      requireStudentEnrollment(courseUnitId, grade.inscriptionEcId());
      linkExceptionalReplacement(teacherId, evaluationId, courseUnitId, grade);
      String absence = grade.absenceStatus() == null ? "AUCUNE" : grade.absenceStatus().trim().toUpperCase();
      if (!List.of("AUCUNE", "JUSTIFIEE", "NON_JUSTIFIEE").contains(absence)) {
        throw badRequest("Le statut d’absence est invalide.");
      }
      BigDecimal score;
      if ("JUSTIFIEE".equals(absence)) {
        if (grade.reason() == null || grade.reason().isBlank()) {
          throw badRequest("Le motif de l’absence justifiée est obligatoire.");
        }
        score = BigDecimal.ZERO;
      } else if ("NON_JUSTIFIEE".equals(absence)) {
        score = BigDecimal.ZERO;
      } else {
        if (grade.score() == null || grade.score().signum() < 0
            || grade.score().compareTo(TWENTY) > 0 || grade.score().scale() > 2) {
          throw badRequest("La note doit être comprise entre 0 et 20, avec au plus deux décimales.");
        }
        score = grade.score().multiply(BigDecimal.valueOf(scale))
            .divide(TWENTY, 2, RoundingMode.HALF_UP);
      }
      saveGrade(evaluationId, teacherId, actorId, grade, absence, score);
      saved++;
    }
    return Map.of("saved", saved, "status", "BROUILLON");
  }

  @PostMapping("/evaluations/{evaluationId}/soumissions")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> submitGrades(
      @PathVariable UUID evaluationId, Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    requireOwnedEvaluation(teacherId, evaluationId);
    UUID campaignId = requireWriteAccess(teacherId, evaluationId);
    UUID submissionId = UUID.randomUUID();
    jdbc.update("""
        update soumission_note set statut = 'SUPERSEDEE'
        where evaluation_id = ? and enseignant_id = ? and statut = 'SOUMISE'
        """, evaluationId, teacherId);
    jdbc.update("""
        insert into soumission_note (id, evaluation_id, enseignant_id, campagne_id, statut)
        values (?, ?, ?, ?, 'SOUMISE')
        """, submissionId, evaluationId, teacherId, campaignId);
    int lines = jdbc.update("""
        insert into soumission_note_ligne (soumission_id, note_id, valeur_soumise)
        select ?, n.id, n.valeur
        from note n
        where n.evaluation_id = ? and n.statut_note in ('BROUILLON', 'A_VALIDER', 'VALIDEE')
          and n.composante_id is null
        """, submissionId, evaluationId);
    if (lines == 0) throw badRequest("Aucune note saisie n’est disponible pour soumission.");
    jdbc.update("""
        update note set statut_note = 'A_VALIDER'
        where id in (select note_id from soumission_note_ligne where soumission_id = ?)
        """, submissionId);
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'TEACHER_GRADES_SUBMITTED', 'soumission_note', ?, 'Soumission de notes par l’enseignant')
        """, userId(authentication), submissionId);
    return Map.of("id", submissionId, "status", "SOUMISE", "lines", lines);
  }

  @GetMapping("/soumissions")
  public List<Map<String, Object>> submissions(Authentication authentication) {
    UUID teacherId = accessGuard.teacherId(authentication);
    return jdbc.queryForList("""
        select sn.id, sn.evaluation_id, sn.statut, sn.date_soumission, sn.date_decision,
               sn.commentaire_decision, ev.libelle as evaluation, ec.code_ec as course_code,
               ec.intitule as course_label, count(snl.note_id) as lines
        from soumission_note sn
        join evaluation ev on ev.id = sn.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        left join soumission_note_ligne snl on snl.soumission_id = sn.id
        where sn.enseignant_id = ?
        group by sn.id, ev.libelle, ec.code_ec, ec.intitule
        order by sn.date_soumission desc
        """, teacherId);
  }

  private void saveGrade(
      UUID evaluationId, UUID teacherId, UUID actorId, GradeInput input,
      String absence, BigDecimal score) {
    UUID noteId = jdbc.query("""
        select id from note
        where inscription_ec_id = ? and evaluation_id = ? and composante_id is null
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, input.inscriptionEcId(), evaluationId);
    String status = "JUSTIFIEE".equals(absence) ? "ABSENT_JUSTIFIE" : "BROUILLON";
    if (noteId == null) {
      noteId = UUID.randomUUID();
      jdbc.update("""
          insert into note
            (id, inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie,
             utilisateur_saisie_id, composante_id)
          values (?, ?, ?, ?, ?, 'MANUEL', ?, null)
          """, noteId, input.inscriptionEcId(), evaluationId, score, status, actorId);
      jdbc.update("""
          insert into revision_note_enseignant
            (note_id, nouvelle_valeur, nouveau_statut, enseignant_id, motif)
          values (?, ?, ?, ?, ?)
          """, noteId, score, status, teacherId, normalize(input.reason()));
    } else {
      BigDecimal oldValue = jdbc.queryForObject("select valeur from note where id = ?", BigDecimal.class, noteId);
      String oldStatus = jdbc.queryForObject("select statut_note from note where id = ?", String.class, noteId);
      jdbc.update("""
          update note set valeur = ?, statut_note = ?, source_saisie = 'MANUEL',
                          utilisateur_saisie_id = ?, date_saisie = now()
          where id = ?
          """, score, status, actorId, noteId);
      jdbc.update("""
          insert into revision_note_enseignant
            (note_id, ancienne_valeur, nouvelle_valeur, ancien_statut, nouveau_statut,
             enseignant_id, motif)
          values (?, ?, ?, ?, ?, ?, ?)
          """, noteId, oldValue, score, oldStatus, status, teacherId, normalize(input.reason()));
    }
    if ("AUCUNE".equals(absence)) {
      jdbc.update("""
          delete from absence_evaluation where inscription_ec_id = ? and evaluation_id = ?
          """, input.inscriptionEcId(), evaluationId);
    } else {
      jdbc.update("""
          insert into absence_evaluation
            (inscription_ec_id, evaluation_id, statut, motif, enregistre_par_id)
          values (?, ?, ?, ?, ?)
          on conflict (inscription_ec_id, evaluation_id)
          do update set statut = excluded.statut, motif = excluded.motif,
                        enregistre_par_id = excluded.enregistre_par_id,
                        date_enregistrement = now(), remplacement_par_id = null, date_remplacement = null
          """, input.inscriptionEcId(), evaluationId,
          "JUSTIFIEE".equals(absence) ? "JUSTIFIEE" : "NON_JUSTIFIEE",
          normalize(input.reason()), actorId);
    }
  }

  private void linkExceptionalReplacement(
      UUID teacherId, UUID evaluationId, UUID courseUnitId, GradeInput input) {
    String session = jdbc.queryForObject(
        "select upper(coalesce(session, 'NORMALE')) from evaluation where id = ?",
        String.class, evaluationId);
    if (input.replacementForEvaluationId() == null) {
      if ("EXCEPTIONNELLE".equals(session)) {
        throw badRequest("Associez l’évaluation exceptionnelle à l’évaluation manquée.");
      }
      return;
    }
    if (!"EXCEPTIONNELLE".equals(session)) {
      throw badRequest("Seule une évaluation exceptionnelle peut remplacer une note manquante.");
    }
    Integer matchingAbsence = jdbc.queryForObject("""
        select count(*) from absence_evaluation abs
        join evaluation source on source.id = abs.evaluation_id
        join affectation_enseignement source_ae on source_ae.id = source.affectation_id
        join type_evaluation source_type on source_type.id = source.type_evaluation_id
        join evaluation replacement on replacement.id = ?
        join affectation_enseignement replacement_ae on replacement_ae.id = replacement.affectation_id
        join type_evaluation replacement_type on replacement_type.id = replacement.type_evaluation_id
        where abs.inscription_ec_id = ? and abs.evaluation_id = ? and abs.statut = 'JUSTIFIEE'
          and source_ae.ue_element_id = ? and replacement_ae.ue_element_id = ?
          and replacement_ae.enseignant_id = ?
          and upper(source_type.categorie) = upper(replacement_type.categorie)
        """, Integer.class, evaluationId, input.inscriptionEcId(),
        input.replacementForEvaluationId(), courseUnitId, courseUnitId, teacherId);
    if (matchingAbsence == null || matchingAbsence == 0) {
      throw badRequest("L’évaluation remplacée doit correspondre à une absence justifiée dans cette matière.");
    }
    Integer existing = jdbc.queryForObject("""
        select count(*) from tentative_evaluation
        where inscription_ec_id = ? and evaluation_initiale_id = ?
        """, Integer.class, input.inscriptionEcId(), input.replacementForEvaluationId());
    if (existing != null && existing > 0) {
      jdbc.update("""
          update tentative_evaluation set evaluation_tentative_id = ?,
              motif = 'Évaluation exceptionnelle après absence justifiée',
              date_tentative = current_date
          where inscription_ec_id = ? and evaluation_initiale_id = ?
          """, evaluationId, input.inscriptionEcId(), input.replacementForEvaluationId());
    } else {
      jdbc.update("""
          insert into tentative_evaluation
            (inscription_ec_id, evaluation_initiale_id, evaluation_tentative_id,
             numero_tentative, motif, date_tentative)
          values (?, ?, ?, 1, 'Évaluation exceptionnelle après absence justifiée', current_date)
          """, input.inscriptionEcId(), input.replacementForEvaluationId(), evaluationId);
    }
  }

  private UUID requireOwnedEvaluation(UUID teacherId, UUID evaluationId) {
    UUID courseUnitId = jdbc.query("""
        select ae.ue_element_id
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        where ev.id = ? and ae.enseignant_id = ? and ae.statut = 'ACTIVE'
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, evaluationId, teacherId);
    if (courseUnitId == null) throw notFound("Cette évaluation n’appartient pas à vos affectations.");
    return courseUnitId;
  }

  private void requireStudentEnrollment(UUID courseUnitId, UUID enrollmentCourseId) {
    Integer found = jdbc.queryForObject("""
        select count(*) from inscription_ec ie
        join inscription_pedagogique ip on ip.id = ie.inscription_id
        join ue_element ue on ue.id = ie.ue_element_id
        where ie.id = ? and ue.id = ? and ip.statut = 'VALIDEE'
          and ie.statut in ('INSCRITE', 'VALIDEE')
        """, Integer.class, enrollmentCourseId, courseUnitId);
    if (found == null || found == 0) throw badRequest("L’étudiant n’est pas inscrit activement à ce cours.");
  }

  private UUID requireWriteAccess(UUID teacherId, UUID evaluationId) {
    var evaluation = jdbc.query("""
        select f.id as department_id
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ev.id = ? and ae.enseignant_id = ?
        """, rs -> rs.next() ? (UUID) rs.getObject("department_id") : null, evaluationId, teacherId);
    if (evaluation == null) throw notFound("Évaluation introuvable.");
    UUID campaignId = jdbc.query("""
        select id from campagne_saisie
        where perimetre_json ->> 'departmentId' = ?::text and statut = 'OUVERTE'
          and now() between date_ouverture and date_fermeture
        order by date_ouverture desc limit 1
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, evaluation);
    if (campaignId != null) return campaignId;
    Integer temporaryAccess = jdbc.queryForObject("""
        select count(*) from autorisation_correction_enseignant
        where enseignant_id = ? and evaluation_id = ?
          and date_debut <= now() and date_expiration > now() and date_fermeture is null
        """, Integer.class, teacherId, evaluationId);
    if (temporaryAccess == null || temporaryAccess == 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "L’accès à la saisie est fermé. Demandez une autorisation temporaire au chef de département.");
    }
    return null;
  }

  private UUID userId(Authentication authentication) {
    return jdbc.queryForObject("select id from utilisateur where login = ?", UUID.class, authentication.getName());
  }

  private String normalize(String text) {
    return text == null || text.isBlank() ? null : text.trim();
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }

  private ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }

  public record GradeBatch(List<GradeInput> grades) {}
  public record GradeInput(
      UUID inscriptionEcId, BigDecimal score, String absenceStatus, String reason,
      UUID replacementForEvaluationId) {}
}
