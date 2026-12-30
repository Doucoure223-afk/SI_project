package ml.eniabt.si.department;

import java.sql.Timestamp;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/departements/{departmentId}/enseignant")
public class TeacherGradeReviewController {
  private final JdbcTemplate jdbc;
  private final DepartmentAccessGuard accessGuard;

  public TeacherGradeReviewController(JdbcTemplate jdbc, DepartmentAccessGuard accessGuard) {
    this.jdbc = jdbc;
    this.accessGuard = accessGuard;
  }

  @GetMapping("/soumissions")
  public List<Map<String, Object>> submissions(
      @PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    return jdbc.queryForList("""
        select sn.id, sn.statut, sn.date_soumission, sn.date_decision,
               sn.commentaire_decision, ev.id as evaluation_id, ev.libelle as evaluation,
               ec.code_ec as course_code, ec.intitule as course_label,
               e.matricule_enseignant as teacher_code, e.nom as teacher_last_name,
               e.prenoms as teacher_first_names, count(snl.note_id) as lines
        from soumission_note sn
        join evaluation ev on ev.id = sn.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join enseignant e on e.id = sn.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        left join soumission_note_ligne snl on snl.soumission_id = sn.id
        where f.departement_id = ?
        group by sn.id, ev.id, ec.code_ec, ec.intitule,
                 e.matricule_enseignant, e.nom, e.prenoms
        order by sn.date_soumission desc
        """, departmentId);
  }

  @PutMapping("/soumissions/{submissionId}/decision")
  @Transactional
  public Map<String, Object> decide(
      @PathVariable UUID departmentId,
      @PathVariable UUID submissionId,
      @RequestBody DecisionCommand input,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    String decision = input == null || input.decision() == null
        ? "" : input.decision().trim().toUpperCase();
    String comment = input == null || input.comment() == null ? "" : input.comment().trim();
    if (!List.of("VALIDER", "RETOURNER").contains(decision)) {
      throw badRequest("La décision doit être VALIDER ou RETOURNER.");
    }
    if ("RETOURNER".equals(decision) && comment.isBlank()) {
      throw badRequest("Le motif du retour est obligatoire.");
    }
    String status = jdbc.query("""
        select sn.statut
        from soumission_note sn
        join evaluation ev on ev.id = sn.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where sn.id = ? and f.departement_id = ?
        """, rs -> rs.next() ? rs.getString(1) : null, submissionId, departmentId);
    if (!"SOUMISE".equals(status)) throw conflict("Cette soumission n’est plus en attente de vérification.");
    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    String nextStatus = "VALIDER".equals(decision) ? "VALIDEE" : "RETOURNEE";
    jdbc.update("""
        update soumission_note
        set statut = ?, decideur_id = ?, date_decision = ?, commentaire_decision = ?
        where id = ?
        """, nextStatus, actorId, Timestamp.from(Instant.now()), comment, submissionId);
    if ("VALIDER".equals(decision)) {
      jdbc.update("""
          update note n set statut_note = 'VALIDEE'
          from soumission_note_ligne snl
          where snl.soumission_id = ? and n.id = snl.note_id
            and n.statut_note = 'A_VALIDER' and n.valeur = snl.valeur_soumise
          """, submissionId);
    } else {
      jdbc.update("""
          update note n set statut_note = 'BROUILLON'
          from soumission_note_ligne snl
          where snl.soumission_id = ? and n.id = snl.note_id
            and n.statut_note = 'A_VALIDER' and n.valeur = snl.valeur_soumise
          """, submissionId);
    }
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'TEACHER_GRADE_SUBMISSION_DECIDED', 'soumission_note', ?, ?)
        """, actorId, submissionId, comment.isBlank() ? nextStatus : comment);
    return Map.of("id", submissionId, "status", nextStatus);
  }

  @GetMapping("/autorisations")
  public List<Map<String, Object>> authorizations(
      @PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    return jdbc.queryForList("""
        select ac.id, ac.evaluation_id, ac.enseignant_id, ac.motif,
               ac.date_debut, ac.date_expiration, ac.date_fermeture,
               ev.libelle as evaluation, ec.code_ec as course_code,
               e.matricule_enseignant as teacher_code, e.nom as teacher_last_name,
               e.prenoms as teacher_first_names,
               u_auth.login as author_login,
               case when ac.date_fermeture is not null then 'FERMEE'
                    when now() >= ac.date_expiration then 'EXPIREE'
                    when now() < ac.date_debut then 'PLANIFIEE'
                    else 'ACTIVE' end as status
        from autorisation_correction_enseignant ac
        join evaluation ev on ev.id = ac.evaluation_id
        join enseignant e on e.id = ac.enseignant_id
        left join utilisateur u_auth on u_auth.id = ac.autorisateur_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where f.departement_id = ? and ac.archive_le is null
        order by ac.date_debut desc
        """, departmentId);
  }

  @PostMapping("/autorisations")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> authorizeCorrection(
      @PathVariable UUID departmentId,
      @RequestBody CorrectionAuthorizationCommand input,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    if (input == null || input.teacherId() == null || input.evaluationId() == null
        || input.startsAt() == null || input.expiresAt() == null
        || input.reason() == null || input.reason().isBlank()) {
      throw badRequest("Enseignant, évaluation, dates et motif sont obligatoires.");
    }
    if (!input.expiresAt().isAfter(input.startsAt())) {
      throw badRequest("L’expiration doit être postérieure au début de l’autorisation.");
    }
    var assignmentRows = jdbc.queryForList("""
        select ev.libelle as evaluation, ec.code_ec as course_code,
               e.nom || ' ' || e.prenoms as teacher_name,
               u.id as teacher_user_id
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join enseignant e on e.id = ae.enseignant_id
        left join utilisateur u on u.enseignant_id = e.id and u.statut = 'ACTIF'
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ev.id = ? and e.id = ? and f.departement_id = ?
          and e.statut = 'ACTIF' and ae.statut = 'ACTIVE'
        """, input.evaluationId(), input.teacherId(), departmentId);
    if (assignmentRows.isEmpty()) {
      throw notFound("Évaluation et enseignant ne correspondent pas à une affectation de ce département.");
    }
    Integer overlaps = jdbc.queryForObject("""
        select count(*) from autorisation_correction_enseignant
        where evaluation_id = ? and enseignant_id = ?
          and date_fermeture is null
          and date_expiration > ? and date_debut < ?
        """, Integer.class, input.evaluationId(), input.teacherId(),
        Timestamp.from(input.startsAt()), Timestamp.from(input.expiresAt()));
    if (overlaps != null && overlaps > 0) {
      throw conflict("Une autorisation exceptionnelle est déjà active ou planifiée sur cette période pour cet enseignant.");
    }
    var target = assignmentRows.getFirst();
    String teacherName = String.valueOf(target.get("teacher_name"));
    String evaluationLabel = String.valueOf(target.get("evaluation"));
    String courseCode = String.valueOf(target.get("course_code"));
    UUID teacherUserId = (UUID) target.get("teacher_user_id");
    UUID id = UUID.randomUUID();
    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    jdbc.update("""
        insert into autorisation_correction_enseignant
          (id, evaluation_id, enseignant_id, autorisateur_id, motif, date_debut, date_expiration)
        values (?, ?, ?, ?, ?, ?, ?)
        """, id, input.evaluationId(), input.teacherId(), actorId, input.reason().trim(),
        Timestamp.from(input.startsAt()), Timestamp.from(input.expiresAt()));
    if (teacherUserId != null) {
      jdbc.update("""
          insert into notification_portail (utilisateur_id, canal, titre, message, objet_type, objet_id)
          values (?, 'PORTAIL', ?, ?, 'autorisation_correction_enseignant', ?)
          """,
          teacherUserId,
          "Accès exceptionnel : " + courseCode + " · " + evaluationLabel,
          "Autorisation exceptionnelle accordée pour « " + evaluationLabel + " » (" + courseCode
              + "). Motif : " + input.reason().trim(),
          id);
    }
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'TEACHER_CORRECTION_ACCESS_GRANTED', 'autorisation_correction_enseignant', ?, ?)
        """, actorId, id, teacherName + " — " + courseCode + " · " + evaluationLabel + " : " + input.reason().trim());
    String initialStatus = Instant.now().isBefore(input.startsAt()) ? "PLANIFIEE" : "ACTIVE";
    return Map.of(
        "id", id,
        "status", initialStatus,
        "teacherName", teacherName,
        "evaluation", evaluationLabel,
        "courseCode", courseCode);
  }

  @PutMapping("/autorisations/{authorizationId}/fermeture")
  @Transactional
  public Map<String, Object> closeAuthorization(
      @PathVariable UUID departmentId,
      @PathVariable UUID authorizationId,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    int updated = jdbc.update("""
        update autorisation_correction_enseignant ac
        set date_fermeture = greatest(now(), ac.date_debut)
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ac.id = ? and ev.id = ac.evaluation_id
          and f.departement_id = ? and ac.date_fermeture is null
        """, authorizationId, departmentId);
    if (updated != 1) throw notFound("Autorisation active introuvable dans ce département.");
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'TEACHER_CORRECTION_ACCESS_CLOSED', 'autorisation_correction_enseignant', ?, 'Fermeture immédiate par le chef de département')
        """, actorId, authorizationId);
    return Map.of("id", authorizationId, "status", "FERMEE");
  }

  @PutMapping("/autorisations/{authorizationId}/archivage")
  @Transactional
  public Map<String, Object> archiveAuthorization(
      @PathVariable UUID departmentId,
      @PathVariable UUID authorizationId,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    var rows = jdbc.queryForList("""
        select ac.id, ac.date_fermeture, ac.date_expiration, ac.archive_le
        from autorisation_correction_enseignant ac
        join evaluation ev on ev.id = ac.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ac.id = ? and f.departement_id = ?
        """, authorizationId, departmentId);
    if (rows.isEmpty() || rows.getFirst().get("archive_le") != null) {
      throw notFound("Autorisation introuvable ou déjà archivée.");
    }
    var row = rows.getFirst();
    boolean closedOrExpired = row.get("date_fermeture") != null
        || !Instant.now().isBefore(((Timestamp) row.get("date_expiration")).toInstant());
    if (!closedOrExpired) {
      throw conflict("Fermez d’abord une autorisation active ou planifiée avant de l’archiver.");
    }
    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    jdbc.update(
        "update autorisation_correction_enseignant set archive_le = now(), archive_par_id = ? where id = ?",
        actorId, authorizationId);
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'TEACHER_CORRECTION_ACCESS_ARCHIVED', 'autorisation_correction_enseignant', ?, 'Autorisation archivée')
        """, actorId, authorizationId);
    return Map.of("id", authorizationId, "archived", true);
  }

  @PutMapping("/autorisations/{authorizationId}/restauration")
  @Transactional
  public Map<String, Object> restoreAuthorization(
      @PathVariable UUID departmentId,
      @PathVariable UUID authorizationId,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    int updated = jdbc.update("""
        update autorisation_correction_enseignant ac
        set archive_le = null, archive_par_id = null
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ac.id = ? and ev.id = ac.evaluation_id
          and f.departement_id = ? and ac.archive_le is not null
        """, authorizationId, departmentId);
    if (updated != 1) throw notFound("Autorisation archivée introuvable dans ce périmètre.");
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'TEACHER_CORRECTION_ACCESS_RESTORED', 'autorisation_correction_enseignant', ?, 'Autorisation restaurée depuis les archives')
        """, actorId, authorizationId);
    return Map.of("id", authorizationId, "archived", false);
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }
  private ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }
  private ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }

  public record DecisionCommand(String decision, String comment) {}
  public record CorrectionAuthorizationCommand(
      UUID teacherId, UUID evaluationId, java.time.Instant startsAt,
      java.time.Instant expiresAt, String reason) {}
}
