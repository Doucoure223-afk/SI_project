package ml.eniabt.si.department;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/departements/{departmentId}")
public class GradeLifecycleController {
  private static final BigDecimal TEN = BigDecimal.TEN;
  private static final BigDecimal TWENTY = BigDecimal.valueOf(20);
  private final JdbcTemplate jdbc;

  public GradeLifecycleController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping("/semestres")
  public List<Map<String, Object>> semesters(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select distinct s.id, s.code, s.libelle, s.annee_id, a.libelle as annee,
               s.date_debut, s.date_fin
        from semestre s
        join annee_academique a on a.id = s.annee_id
        join unite_enseignement u on u.semestre_id = s.id
        join programme_ue pu on pu.ue_id = u.id
        join programme_pedagogique p on p.id = pu.programme_id and p.statut = 'ACTIF'
        join filiere f on f.id = p.filiere_id
        where f.departement_id = ?
        order by s.date_debut desc
        """, departmentId);
  }

  @GetMapping("/rattrapages")
  public List<Map<String, Object>> retakeSchedules(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select c.id, c.annee_id, a.libelle as annee, c.date_session, c.date_definition
        from calendrier_rattrapage c
        join annee_academique a on a.id = c.annee_id
        where c.departement_id = ?
        order by a.date_debut desc
        """, departmentId);
  }

  @PutMapping("/annees/{academicYearId}/rattrapage")
  @Transactional
  public Map<String, Object> scheduleRetake(
      @PathVariable UUID departmentId,
      @PathVariable UUID academicYearId,
      @RequestBody RetakeScheduleCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input == null || input.dateSession() == null || !input.dateSession().isAfter(Instant.now())) {
      throw badRequest("La date de rattrapage doit être définie dans le futur.");
    }
    Integer departmentYear = jdbc.queryForObject("""
        select count(distinct s.id)
        from semestre s
        join unite_enseignement u on u.semestre_id = s.id
        join programme_ue pu on pu.ue_id = u.id
        join programme_pedagogique p on p.id = pu.programme_id and p.statut = 'ACTIF'
        join filiere f on f.id = p.filiere_id
        where s.annee_id = ? and f.departement_id = ?
        """, Integer.class, academicYearId, departmentId);
    if (departmentYear == null || departmentYear == 0) {
      throw notFound("Aucune maquette active de cette année n’est rattachée au département.");
    }
    var semesterWindow = jdbc.query("""
        select count(*) as semester_count, max(date_fin) as last_semester_end
        from semestre where annee_id = ?
        """, rs -> {
      if (!rs.next()) return null;
      java.sql.Date lastEnd = rs.getDate("last_semester_end");
      return new SemesterWindow(rs.getInt("semester_count"),
          lastEnd == null ? null : lastEnd.toLocalDate());
    }, academicYearId);
    if (semesterWindow == null || semesterWindow.count() < 2 || semesterWindow.lastEnd() == null) {
      throw conflict("La maquette doit définir les deux semestres de l’année avant de fixer le rattrapage.");
    }
    Instant earliestDate = semesterWindow.lastEnd().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    if (input.dateSession().isBefore(earliestDate)) {
      throw badRequest("La session de rattrapage doit être programmée après la fin des deux semestres.");
    }
    Integer retakeEvaluationsBeforeDate = jdbc.queryForObject("""
        select count(*)
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        join unite_enseignement u on u.id = pu.ue_id
        join semestre s on s.id = u.semestre_id
        where f.departement_id = ? and s.annee_id = ?
          and upper(coalesce(ev.session, 'NORMALE')) = 'RATTRAPAGE'
          and ev.date_evaluation < ?
        """, Integer.class, departmentId, academicYearId, Timestamp.from(input.dateSession()));
    if (retakeEvaluationsBeforeDate != null && retakeEvaluationsBeforeDate > 0) {
      throw conflict("La nouvelle date doit être postérieure aux évaluations de rattrapage déjà programmées.");
    }
    UUID actorId = userId(authentication);
    UUID scheduleId = UUID.randomUUID();
    jdbc.update("""
        insert into calendrier_rattrapage
          (id, departement_id, annee_id, date_session, defini_par_id)
        values (?, ?, ?, ?, ?)
        on conflict (departement_id, annee_id)
        do update set date_session = excluded.date_session,
                      defini_par_id = excluded.defini_par_id,
                      date_definition = now()
        """, scheduleId, departmentId, academicYearId, Timestamp.from(input.dateSession()), actorId);
    UUID savedId = jdbc.queryForObject("""
        select id from calendrier_rattrapage where departement_id = ? and annee_id = ?
        """, UUID.class, departmentId, academicYearId);
    audit(actorId, "RETAKE_SESSION_SCHEDULED", "calendrier_rattrapage", savedId,
        "Session fixée après la fin des deux semestres de l’année académique");
    return Map.of("id", savedId, "status", "PROGRAMMEE", "dateSession", input.dateSession());
  }

  @GetMapping("/deliberations")
  public List<Map<String, Object>> deliberations(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select d.id, d.semestre_id, s.code as semestre, s.libelle as semestre_libelle,
               ay.libelle as annee, d.date_deliberation, d.date_limite_reclamation, d.statut,
               (select count(*) from resultat_semestre rs where rs.deliberation_id = d.id) as effectif
        from deliberation d
        join semestre s on s.id = d.semestre_id
        join annee_academique ay on ay.id = d.annee_id
        where d.departement_id = ?
        order by d.date_deliberation desc
        """, departmentId);
  }

  @GetMapping("/deliberations/{deliberationId}/proclamation")
  public Map<String, Object> proclamation(
      @PathVariable UUID departmentId,
      @PathVariable UUID deliberationId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var headers = jdbc.queryForList("""
        select d.id, d.statut, d.date_deliberation, d.date_limite_reclamation,
               s.code as semestre, s.libelle as semestre_libelle,
               ay.libelle as annee,
               dep.code as departement_code, dep.libelle as departement
        from deliberation d
        join semestre s on s.id = d.semestre_id
        join annee_academique ay on ay.id = d.annee_id
        join departement dep on dep.id = d.departement_id
        where d.id = ? and d.departement_id = ?
        """, deliberationId, departmentId);
    if (headers.isEmpty()) {
      throw notFound("Délibération introuvable pour ce département.");
    }
    var modules = jdbc.queryForList("""
        select distinct ue.id as ue_element_id, u.code_ue, u.intitule as ue_intitule,
               ec.code_ec, ec.intitule as ec_intitule,
               max(re.coefficient_applique) as coefficient,
               coalesce(ue.credits_ec_dans_ue, ec.credits_prevus, 0) as credits_prevus,
               uel.ordre
        from resultat_ec re
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join ue_element ue on ue.id = ie.ue_element_id
        join ue_element uel on uel.id = ue.id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join unite_enseignement u on u.id = pu.ue_id
        join element_constitutif ec on ec.id = ue.ec_id
        where re.deliberation_id = ?
        group by ue.id, u.code_ue, u.intitule, ec.code_ec, ec.intitule, ue.credits_ec_dans_ue, ec.credits_prevus, uel.ordre
        order by u.code_ue, uel.ordre, ec.code_ec
        """, deliberationId);
    var semesterRows = jdbc.queryForList("""
        select rs.inscription_id, et.matricule, et.nom, et.prenoms,
               rs.moyenne_semestre, rs.credits_prevus, rs.credits_obtenus,
               greatest(coalesce(rs.credits_prevus, 0) - coalesce(rs.credits_obtenus, 0), 0) as reste_credits,
               rs.statut
        from resultat_semestre rs
        join inscription_pedagogique ip on ip.id = rs.inscription_id
        join etudiant et on et.id = ip.etudiant_id
        where rs.deliberation_id = ?
        order by et.nom, et.prenoms, et.matricule
        """, deliberationId);
    var ecRows = jdbc.queryForList("""
        select ie.inscription_id, ie.ue_element_id, ec.code_ec,
               re.mcc, re.nef, re.moyenne, re.coefficient_applique as coefficient,
               re.credits_obtenus, re.statut_validation
        from resultat_ec re
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join ue_element ue on ue.id = ie.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        where re.deliberation_id = ?
        """, deliberationId);
    var resultsByEnrollment = new java.util.HashMap<UUID, List<Map<String, Object>>>();
    for (var row : ecRows) {
      UUID enrollmentId = (UUID) row.get("inscription_id");
      resultsByEnrollment.computeIfAbsent(enrollmentId, ignored -> new java.util.ArrayList<>()).add(row);
    }
    var students = new java.util.ArrayList<Map<String, Object>>();
    for (var row : semesterRows) {
      var entry = new java.util.LinkedHashMap<>(row);
      UUID enrollmentId = (UUID) row.get("inscription_id");
      entry.put("results", resultsByEnrollment.getOrDefault(enrollmentId, List.of()));
      students.add(entry);
    }
    return Map.of(
        "deliberation", headers.getFirst(),
        "modules", modules,
        "students", students);
  }

  @GetMapping("/semestres/{semesterId}/maquette")
  public List<Map<String, Object>> curriculum(
      @PathVariable UUID departmentId,
      @PathVariable UUID semesterId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    requireSemesterDepartment(departmentId, semesterId);
    return jdbc.queryForList("""
        select ue.id as ue_element_id, ec.code_ec, ec.intitule,
               coalesce(ue.credits_ec_dans_ue, ec.credits_prevus) as credits,
               ue.coefficient, u.code_ue, u.intitule as ue_intitule,
               p.code as programme, p.version
        from semestre s
        join unite_enseignement u on u.semestre_id = s.id
        join programme_ue pu on pu.ue_id = u.id
        join programme_pedagogique p on p.id = pu.programme_id and p.statut = 'ACTIF'
        join filiere f on f.id = p.filiere_id
        join ue_element ue on ue.programme_ue_id = pu.id
        join element_constitutif ec on ec.id = ue.ec_id
        where s.id = ? and f.departement_id = ?
        order by p.code, u.code_ue, ue.ordre
        """, semesterId, departmentId);
  }

  @PutMapping("/ue-elements/{ueElementId}/coefficient")
  @Transactional
  public Map<String, Object> setCoefficient(
      @PathVariable UUID departmentId,
      @PathVariable UUID ueElementId,
      @RequestBody CoefficientCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input == null || input.coefficient() == null || input.coefficient().signum() <= 0
        || input.coefficient().scale() > 3) {
      throw badRequest("Le coefficient doit être strictement positif, avec au plus trois décimales.");
    }
    UUID semesterId = jdbc.query("""
        select u.semestre_id
        from ue_element ue
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        join unite_enseignement u on u.id = pu.ue_id
        where ue.id = ? and f.departement_id = ?
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, ueElementId, departmentId);
    if (semesterId == null) throw notFound("Élément de cours introuvable dans ce département.");
    Integer published = jdbc.queryForObject("""
        select count(*) from deliberation d
        join resultat_ec r on r.deliberation_id = d.id
        join inscription_ec ie on ie.id = r.inscription_ec_id
        join ue_element ue on ue.id = ie.ue_element_id
        where ue.id = ? and d.statut = 'PUBLIEE'
        """, Integer.class, ueElementId);
    if (published != null && published > 0) {
      throw conflict("Le coefficient est verrouillé après publication des résultats.");
    }
    jdbc.update("update ue_element set coefficient = ? where id = ?", input.coefficient(), ueElementId);
    audit(userId(authentication), "GRADE_COEFFICIENT_CONFIGURED", "ue_element", ueElementId,
        "Coefficient défini à " + input.coefficient().toPlainString());
    return Map.of("ueElementId", ueElementId, "coefficient", input.coefficient());
  }

  @PostMapping("/evaluations/{evaluationId}/absences")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> recordAbsence(
      @PathVariable UUID departmentId,
      @PathVariable UUID evaluationId,
      @RequestBody AbsenceCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input == null || input.studentId() == null || input.justified() == null
        || input.reason() == null || input.reason().isBlank() || input.reason().length() > 2000) {
      throw badRequest("Étudiant, statut de justification et motif sont obligatoires.");
    }
    Map<String, Object> evaluation = jdbc.query("""
        select ev.bareme, ie.id as inscription_ec_id
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        join inscription_ec ie on ie.ue_element_id = ue.id
        join inscription_pedagogique ip on ip.id = ie.inscription_id
        where ev.id = ? and ip.etudiant_id = ? and ip.statut = 'VALIDEE'
          and ie.statut in ('INSCRITE', 'VALIDEE') and f.departement_id = ?
        """, rs -> rs.next() ? Map.of(
            "scale", rs.getBigDecimal("bareme"),
            "enrollmentCourseId", (UUID) rs.getObject("inscription_ec_id")) : null,
        evaluationId, input.studentId(), departmentId);
    if (evaluation == null) throw notFound("Inscription à cette évaluation introuvable dans le département.");
    UUID enrollmentCourseId = (UUID) evaluation.get("enrollmentCourseId");
    Integer existingGrade = jdbc.queryForObject(
        "select count(*) from note where inscription_ec_id = ? and evaluation_id = ?",
        Integer.class, enrollmentCourseId, evaluationId);
    Integer existingAbsence = jdbc.queryForObject(
        "select count(*) from absence_evaluation where inscription_ec_id = ? and evaluation_id = ?",
        Integer.class, enrollmentCourseId, evaluationId);
    if ((existingGrade != null && existingGrade > 0) || (existingAbsence != null && existingAbsence > 0)) {
      throw conflict("Une note ou une absence est déjà enregistrée pour cette évaluation.");
    }
    UUID actorId = userId(authentication);
    UUID absenceId = UUID.randomUUID();
    jdbc.update("""
        insert into absence_evaluation (id, inscription_ec_id, evaluation_id, statut, motif, enregistre_par_id)
        values (?, ?, ?, ?, ?, ?)
        """, absenceId, enrollmentCourseId, evaluationId,
        input.justified() ? "JUSTIFIEE" : "NON_JUSTIFIEE", input.reason().trim(), actorId);
    if (!input.justified()) {
      jdbc.update("""
          insert into note
            (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie, utilisateur_saisie_id)
          values (?, ?, 0, 'VALIDEE', 'ABSENCE_NON_JUSTIFIEE', ?)
          """, enrollmentCourseId, evaluationId, actorId);
    }
    audit(actorId, "GRADE_ABSENCE_RECORDED", "absence_evaluation", absenceId,
        input.justified() ? "Absence justifiée; évaluation individuelle à organiser"
            : "Absence non justifiée; note zéro enregistrée");
    return Map.of("id", absenceId, "status", input.justified() ? "JUSTIFIEE" : "NON_JUSTIFIEE");
  }

  @PostMapping("/absences/{absenceId}/remplacement")
  @Transactional
  public Map<String, Object> recordReplacementGrade(
      @PathVariable UUID departmentId,
      @PathVariable UUID absenceId,
      @RequestBody ReplacementGradeCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input == null || input.grade() == null || input.grade().signum() < 0
        || input.grade().compareTo(TWENTY) > 0 || input.performedAt() == null) {
      throw badRequest("La note de remplacement doit être comprise entre 0 et 20 et sa date est obligatoire.");
    }
    var absence = jdbc.query("""
        select a.inscription_ec_id, a.evaluation_id, ev.bareme
        from absence_evaluation a
        join evaluation ev on ev.id = a.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where a.id = ? and a.statut = 'JUSTIFIEE'
          and a.remplacement_par_id is null and f.departement_id = ?
        for update of a
        """, rs -> rs.next() ? Map.of(
            "enrollmentCourseId", (UUID) rs.getObject("inscription_ec_id"),
            "evaluationId", (UUID) rs.getObject("evaluation_id"),
            "scale", rs.getBigDecimal("bareme")) : null, absenceId, departmentId);
    if (absence == null) throw notFound("Absence justifiée en attente de remplacement introuvable.");
    BigDecimal scale = (BigDecimal) absence.get("scale");
    BigDecimal raw = input.grade().multiply(scale).divide(TWENTY, 2, RoundingMode.HALF_UP);
    UUID actorId = userId(authentication);
    jdbc.update("""
        insert into note
          (inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie, utilisateur_saisie_id)
        values (?, ?, ?, 'VALIDEE', 'EVALUATION_REMPLACEMENT', ?)
        """, absence.get("enrollmentCourseId"), absence.get("evaluationId"), raw, actorId);
    jdbc.update("""
        update absence_evaluation set remplacement_par_id = ?, date_remplacement = ?
        where id = ?
        """, actorId, Timestamp.from(input.performedAt()), absenceId);
    audit(actorId, "JUSTIFIED_ABSENCE_GRADE_REPLACED", "absence_evaluation", absenceId,
        "Note d’évaluation individuelle de remplacement enregistrée");
    return Map.of("absenceId", absenceId, "status", "REMPLACEE");
  }

  @PostMapping("/semestres/{semesterId}/deliberations")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> calculateDeliberation(
      @PathVariable UUID departmentId,
      @PathVariable UUID semesterId,
      @RequestBody DeliberationCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    requireSemesterDepartment(departmentId, semesterId);
    if (input == null || input.appealDeadline() == null
        || !input.appealDeadline().isAfter(Instant.now())) {
      throw badRequest("La date limite des réclamations doit être définie dans le futur.");
    }
    Integer alreadyPublished = jdbc.queryForObject("""
        select count(*) from deliberation
        where semestre_id = ? and departement_id = ? and statut = 'PUBLIEE'
        """, Integer.class, semesterId, departmentId);
    if (alreadyPublished != null && alreadyPublished > 0) {
      throw conflict("Les résultats de ce semestre sont déjà publiés.");
    }
    Integer pending = jdbc.queryForObject("""
        select count(*) from deliberation
        where semestre_id = ? and departement_id = ? and statut = 'PREPAREE'
        """, Integer.class, semesterId, departmentId);
    if (pending != null && pending > 0) {
      throw conflict("Une délibération préparée existe déjà pour ce semestre.");
    }
    List<Map<String, Object>> modules = enrolledModules(departmentId, semesterId);
    if (modules.isEmpty()) throw conflict("Aucun étudiant inscrit aux modules de ce semestre.");
    for (var module : modules) calculateModule(module);

    UUID actorId = userId(authentication);
    UUID deliberationId = UUID.randomUUID();
    UUID academicYearId = (UUID) modules.getFirst().get("academic_year_id");
    jdbc.update("""
        insert into deliberation
          (id, annee_id, semestre_id, departement_id, date_deliberation, type_session,
           statut, date_limite_reclamation)
        values (?, ?, ?, ?, now(), 'NORMALE', 'PREPAREE', ?)
        """, deliberationId, academicYearId, semesterId, departmentId,
        Timestamp.from(input.appealDeadline()));

    Map<UUID, List<ModuleResult>> byEnrollment = new LinkedHashMap<>();
    for (var module : modules) {
      ModuleResult result = calculateModule(module);
      UUID enrollmentId = (UUID) module.get("inscription_id");
      byEnrollment.computeIfAbsent(enrollmentId, ignored -> new ArrayList<>()).add(result);
      jdbc.update("""
          insert into resultat_ec
            (inscription_ec_id, mcc, nef, moyenne, coefficient_applique, statut_validation,
             date_calcul, version_resultat, credits_obtenus, deliberation_id)
          values (?, ?, ?, ?, ?, ?, now(), '1', ?, ?)
          """, module.get("inscription_ec_id"), result.classGrade(), result.examGrade(),
          result.finalGrade(), module.get("coefficient"),
          result.finalGrade().compareTo(TEN) >= 0 ? "VALIDE" : "NON_VALIDE",
          result.finalGrade().compareTo(TEN) >= 0 ? module.get("credits") : BigDecimal.ZERO,
          deliberationId);
    }
    for (var entry : byEnrollment.entrySet()) {
      List<ModuleResult> studentModules = entry.getValue();
      BigDecimal weightedSum = BigDecimal.ZERO;
      BigDecimal coefficientSum = BigDecimal.ZERO;
      BigDecimal creditsExpected = BigDecimal.ZERO;
      BigDecimal creditsEarned = BigDecimal.ZERO;
      for (ModuleResult module : studentModules) {
        BigDecimal coefficient = module.coefficient();
        weightedSum = weightedSum.add(module.finalGrade().multiply(coefficient));
        coefficientSum = coefficientSum.add(coefficient);
        creditsExpected = creditsExpected.add(module.credits());
        if (module.finalGrade().compareTo(TEN) >= 0) creditsEarned = creditsEarned.add(module.credits());
      }
      BigDecimal semesterAverage = weightedSum.divide(coefficientSum, 2, RoundingMode.HALF_UP);
      jdbc.update("""
          insert into resultat_semestre
            (inscription_id, semestre_id, moyenne_semestre, credits_prevus, credits_obtenus,
             statut, deliberation_id)
          values (?, ?, ?, ?, ?, ?, ?)
          """, entry.getKey(), semesterId, semesterAverage, creditsExpected, creditsEarned,
          semesterAverage.compareTo(TEN) >= 0 ? "VALIDE" : "NON_VALIDE", deliberationId);
      Map<UUID, List<ModuleResult>> byProgramUe = new LinkedHashMap<>();
      for (ModuleResult module : studentModules) {
        byProgramUe.computeIfAbsent(module.programUeId(), ignored -> new ArrayList<>()).add(module);
      }
      for (var ueEntry : byProgramUe.entrySet()) {
        BigDecimal ueWeighted = BigDecimal.ZERO;
        BigDecimal ueCoefficient = BigDecimal.ZERO;
        BigDecimal ueCreditsExpected = BigDecimal.ZERO;
        BigDecimal ueCreditsEarned = BigDecimal.ZERO;
        for (ModuleResult module : ueEntry.getValue()) {
          ueWeighted = ueWeighted.add(module.finalGrade().multiply(module.coefficient()));
          ueCoefficient = ueCoefficient.add(module.coefficient());
          ueCreditsExpected = ueCreditsExpected.add(module.credits());
          if (module.finalGrade().compareTo(TEN) >= 0) ueCreditsEarned = ueCreditsEarned.add(module.credits());
        }
        BigDecimal ueAverage = ueWeighted.divide(ueCoefficient, 2, RoundingMode.HALF_UP);
        jdbc.update("""
            insert into resultat_ue
              (inscription_id, programme_ue_id, moyenne_ue, credits_prevus, credits_obtenus,
               statut_validation, deliberation_id)
            values (?, ?, ?, ?, ?, ?, ?)
            """, entry.getKey(), ueEntry.getKey(), ueAverage, ueCreditsExpected, ueCreditsEarned,
            ueEntry.getValue().stream().allMatch(row -> row.finalGrade().compareTo(TEN) >= 0)
                ? "VALIDE" : "NON_VALIDE",
            deliberationId);
      }
    }
    audit(actorId, "GRADE_DELIBERATION_PREPARED", "deliberation", deliberationId,
        "Calcul pondéré préparé; crédits acquis uniquement par module validé");
    return Map.of("id", deliberationId, "status", "PREPAREE",
        "students", byEnrollment.size(), "modules", modules.size());
  }

  @PutMapping("/deliberations/{deliberationId}/publication")
  @Transactional
  public Map<String, Object> publishDeliberation(
      @PathVariable UUID departmentId,
      @PathVariable UUID deliberationId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    Integer updated = jdbc.update("""
        update deliberation
        set statut = 'PUBLIEE'
        where id = ? and departement_id = ? and statut = 'PREPAREE'
          and date_limite_reclamation > now()
        """, deliberationId, departmentId);
    if (updated != 1) {
      throw conflict("Seule une délibération préparée avec délai de réclamation futur peut être publiée.");
    }
    UUID actorId = userId(authentication);
    audit(actorId, "GRADE_RESULTS_PUBLISHED", "deliberation", deliberationId,
        "Publication des résultats après validation du chef de département");
    return Map.of("id", deliberationId, "status", "PUBLIEE");
  }

  @GetMapping("/reclamations")
  public List<Map<String, Object>> appeals(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select r.id, r.reference_unique, r.motif, r.statut, r.date_creation,
               r.commentaire_decision, e.matricule, e.nom, e.prenoms,
               ec.code_ec, ec.intitule as module, d.semestre_id,
               rp.id as piece_id, fd.nom_original as piece_name,
               (select count(*) from reclamation_piece piece where piece.reclamation_id = r.id) as pieces
        from reclamation_note r
        join etudiant e on e.id = r.etudiant_id
        join deliberation d on d.id = r.deliberation_id
        join resultat_ec re on re.id = r.resultat_ec_id
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join ue_element ue on ue.id = ie.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        left join reclamation_piece rp on rp.reclamation_id = r.id
        left join fichier_document fd on fd.id = rp.fichier_document_id
        where d.departement_id = ?
        order by r.date_creation desc
        """, departmentId);
  }

  @GetMapping("/reclamations/{appealId}/evaluations")
  public List<Map<String, Object>> appealEvaluations(
      @PathVariable UUID departmentId,
      @PathVariable UUID appealId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select n.id as note_id, ev.id as evaluation_id, ev.libelle as evaluation,
               upper(te.categorie) as categorie, upper(coalesce(ev.session, 'NORMALE')) as session,
               n.valeur as note_actuelle, ev.bareme
        from reclamation_note r
        join deliberation d on d.id = r.deliberation_id
        join resultat_ec re on re.id = r.resultat_ec_id
        join note n on n.inscription_ec_id = re.inscription_ec_id
          and n.statut_note = 'VALIDEE'
        join evaluation ev on ev.id = n.evaluation_id
        join type_evaluation te on te.id = ev.type_evaluation_id
        where r.id = ? and d.departement_id = ? and r.statut = 'SOUMISE'
          and d.statut = 'PUBLIEE'
        order by ev.date_evaluation, ev.libelle
        """, appealId, departmentId);
  }

  @GetMapping("/reclamations/{appealId}/pieces/{pieceId}")
  public ResponseEntity<ByteArrayResource> appealAttachment(
      @PathVariable UUID departmentId,
      @PathVariable UUID appealId,
      @PathVariable UUID pieceId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var file = jdbc.query("""
        select fd.nom_original, fd.mime_type, fd.contenu_octets
        from reclamation_piece rp
        join fichier_document fd on fd.id = rp.fichier_document_id
        join reclamation_note r on r.id = rp.reclamation_id
        join deliberation d on d.id = r.deliberation_id
        where rp.id = ? and r.id = ? and d.departement_id = ?
        """, rs -> rs.next() ? Map.of(
            "name", rs.getString("nom_original"),
            "mimeType", rs.getString("mime_type"),
            "content", rs.getBytes("contenu_octets")) : null,
        pieceId, appealId, departmentId);
    if (file == null) throw notFound("Pièce jointe introuvable dans ce département.");
    String safeName = String.valueOf(file.get("name")).replaceAll("[\\r\\n\"]", "_");
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(String.valueOf(file.get("mimeType"))))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeName + "\"")
        .body(new ByteArrayResource((byte[]) file.get("content")));
  }

  @PutMapping("/reclamations/{appealId}/decision")
  @Transactional
  public Map<String, Object> decideAppeal(
      @PathVariable UUID departmentId,
      @PathVariable UUID appealId,
      @RequestBody AppealDecisionCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
      if (input == null) throw badRequest("Une décision de réclamation est requise.");
      String decision = input.decision() == null
          ? "" : input.decision().trim().toUpperCase(Locale.ROOT);
      String comment = input.comment() == null ? "" : input.comment().trim();
    if (!List.of("ACCEPTER", "REJETER").contains(decision) || comment.isBlank() || comment.length() > 2000) {
      throw badRequest("Choisissez ACCEPTER ou REJETER et indiquez un motif de décision (2 000 caractères maximum).");
    }
    if ("ACCEPTER".equals(decision)
        && (input.noteId() == null || input.correctedValue() == null)) {
      throw badRequest("Pour accepter la réclamation, choisissez une note d’évaluation et saisissez sa nouvelle valeur.");
    }
    if ("REJETER".equals(decision)
        && (input.noteId() != null || input.correctedValue() != null)) {
      throw badRequest("Une décision de rejet ne peut pas comporter de correction de note.");
    }
    UUID actorId = userId(authentication);
    String status = "ACCEPTER".equals(decision) ? "ACCEPTEE" : "REJETEE";
    ModuleResult correctedResult = null;
    if ("ACCEPTER".equals(decision)) {
      correctedResult = correctAppealGrade(
          departmentId, appealId, input.noteId(), input.correctedValue(), actorId, comment);
    }
    int updated = jdbc.update("""
        update reclamation_note r
        set statut = ?, decideur_id = ?, date_decision = now(), commentaire_decision = ?
        from deliberation d
        where r.id = ? and r.deliberation_id = d.id and d.departement_id = ?
          and r.statut = 'SOUMISE' and d.statut = 'PUBLIEE'
        """, status, actorId, comment, appealId, departmentId);
    if (updated != 1) throw notFound("Réclamation en attente introuvable dans ce département.");
    audit(actorId, "GRADE_APPEAL_DECIDED", "reclamation_note", appealId,
        status + ": " + comment);
    if (correctedResult == null) return Map.of("id", appealId, "status", status);
    return Map.of("id", appealId, "status", status, "correctedFinalGrade", correctedResult.finalGrade());
  }

  private ModuleResult correctAppealGrade(
      UUID departmentId, UUID appealId, UUID noteId, BigDecimal correctedValue,
      UUID actorId, String comment) {
    var context = jdbc.query("""
        select r.resultat_ec_id, r.deliberation_id, re.inscription_ec_id,
               ip.id as inscription_id, d.semestre_id, ue.programme_ue_id,
               re.mcc, re.nef, re.moyenne, re.version_resultat
        from reclamation_note r
        join deliberation d on d.id = r.deliberation_id
        join resultat_ec re on re.id = r.resultat_ec_id
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join inscription_pedagogique ip on ip.id = ie.inscription_id
        join ue_element ue on ue.id = ie.ue_element_id
        where r.id = ? and d.departement_id = ? and r.statut = 'SOUMISE'
          and d.statut = 'PUBLIEE'
        """, rs -> rs.next() ? new AppealCorrectionContext(
            (UUID) rs.getObject("resultat_ec_id"),
            (UUID) rs.getObject("deliberation_id"),
            (UUID) rs.getObject("inscription_ec_id"),
            (UUID) rs.getObject("inscription_id"),
            (UUID) rs.getObject("semestre_id"),
            (UUID) rs.getObject("programme_ue_id"),
            rs.getBigDecimal("mcc"), rs.getBigDecimal("nef"), rs.getBigDecimal("moyenne"),
            rs.getString("version_resultat")) : null,
        appealId, departmentId);
    if (context == null) throw notFound("Réclamation en attente introuvable dans ce département.");

    var currentGrade = jdbc.query("""
        select n.valeur, ev.bareme, ev.id as evaluation_id
        from note n join evaluation ev on ev.id = n.evaluation_id
        where n.id = ? and n.inscription_ec_id = ? and n.statut_note = 'VALIDEE'
        """, rs -> rs.next() ? new CorrectedAssessment(
            rs.getBigDecimal("valeur"), rs.getBigDecimal("bareme"),
            (UUID) rs.getObject("evaluation_id")) : null,
        noteId, context.inscriptionCourseId());
    if (currentGrade == null) throw notFound("Note d’évaluation validée introuvable pour ce résultat.");
    if (correctedValue.signum() < 0 || correctedValue.compareTo(currentGrade.scale()) > 0) {
      throw badRequest("La note corrigée doit être comprise entre 0 et le barème de l’évaluation.");
    }
    if (correctedValue.compareTo(currentGrade.value()) == 0) {
      throw badRequest("La note corrigée doit être différente de la valeur actuelle.");
    }

    jdbc.update("""
        update note
        set valeur = ?, source_saisie = 'CORRECTION_RECLAMATION',
            date_saisie = now(), utilisateur_saisie_id = ?
        where id = ? and statut_note = 'VALIDEE'
        """, correctedValue, actorId, noteId);
    Map<String, Object> module = enrolledModules(departmentId, context.semesterId()).stream()
        .filter(row -> context.inscriptionCourseId().equals(row.get("inscription_ec_id")))
        .findFirst().orElseThrow(() -> conflict("Le module n’est plus présent dans la maquette de ce département."));
    ModuleResult corrected = calculateModule(module);
    int nextVersion = Integer.parseInt(context.version() == null ? "1" : context.version()) + 1;
    String version = Integer.toString(nextVersion);
    jdbc.update("""
        update resultat_ec
        set mcc = ?, nef = ?, moyenne = ?, statut_validation = ?, date_calcul = now(),
            version_resultat = ?, credits_obtenus = ?
        where id = ? and deliberation_id = ?
        """, corrected.classGrade(), corrected.examGrade(), corrected.finalGrade(),
        corrected.finalGrade().compareTo(TEN) >= 0 ? "VALIDE" : "NON_VALIDE",
        version, corrected.finalGrade().compareTo(TEN) >= 0 ? corrected.credits() : BigDecimal.ZERO,
        context.resultId(), context.deliberationId());

    updatePublishedAggregates(context);
    jdbc.update("""
        insert into correction_reclamation_note
          (reclamation_id, note_id, evaluation_id, ancienne_valeur, nouvelle_valeur,
           ancienne_mcc, nouvelle_mcc, ancienne_nef, nouvelle_nef,
           ancienne_moyenne, nouvelle_moyenne, ancienne_version, nouvelle_version,
           corrige_par_id, motif)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, appealId, noteId, currentGrade.evaluationId(), currentGrade.value(), correctedValue,
        context.mcc(), corrected.classGrade(), context.examGrade(), corrected.examGrade(),
        context.finalGrade(), corrected.finalGrade(), context.version(), version, actorId, comment);
    return corrected;
  }

  private void updatePublishedAggregates(AppealCorrectionContext context) {
    List<Map<String, Object>> semesterRows = jdbc.queryForList("""
        select re.moyenne, re.coefficient_applique, re.credits_obtenus,
               coalesce(ue.credits_ec_dans_ue, ec.credits_prevus) as credits,
               re.statut_validation
        from resultat_ec re
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join ue_element ue on ue.id = ie.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join element_constitutif ec on ec.id = ue.ec_id
        join unite_enseignement u on u.id = pu.ue_id
        join semestre s on s.id = u.semestre_id
        where re.deliberation_id = ? and ie.inscription_id = ?
          and s.id = ?
        """, context.deliberationId(), context.enrollmentId(), context.semesterId());
    if (semesterRows.isEmpty()) throw conflict("Aucun résultat publié ne peut être recalculé.");
    updateAggregateRow(
        semesterRows, "resultat_semestre", "inscription_id", context.enrollmentId(),
        "deliberation_id", context.deliberationId(), false);

    List<Map<String, Object>> ueRows = jdbc.queryForList("""
        select re.moyenne, re.coefficient_applique, re.credits_obtenus,
               coalesce(ue.credits_ec_dans_ue, ec.credits_prevus) as credits,
               re.statut_validation
        from resultat_ec re
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join ue_element ue on ue.id = ie.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        where re.deliberation_id = ? and ie.inscription_id = ?
          and ue.programme_ue_id = ?
        """, context.deliberationId(), context.enrollmentId(), context.programUeId());
    updateAggregateRow(
        ueRows, "resultat_ue", "inscription_id", context.enrollmentId(),
        "deliberation_id", context.deliberationId(), true);
  }

  private void updateAggregateRow(
      List<Map<String, Object>> rows, String table, String enrollmentColumn,
      UUID enrollmentId, String deliberationColumn, UUID deliberationId, boolean ueResult) {
    if (rows.isEmpty()) throw conflict("Aucun résultat publié ne peut être recalculé.");
    BigDecimal weightedTotal = BigDecimal.ZERO;
    BigDecimal coefficientTotal = BigDecimal.ZERO;
    BigDecimal creditsExpected = BigDecimal.ZERO;
    BigDecimal creditsEarned = BigDecimal.ZERO;
    boolean allModulesValid = true;
    for (Map<String, Object> row : rows) {
      BigDecimal coefficient = (BigDecimal) row.get("coefficient_applique");
      BigDecimal grade = (BigDecimal) row.get("moyenne");
      BigDecimal credits = (BigDecimal) row.get("credits");
      if (coefficient == null || coefficient.signum() <= 0 || grade == null || credits == null) {
        throw conflict("Les résultats publiés contiennent un coefficient ou des crédits invalides.");
      }
      weightedTotal = weightedTotal.add(grade.multiply(coefficient));
      coefficientTotal = coefficientTotal.add(coefficient);
      creditsExpected = creditsExpected.add(credits);
      creditsEarned = creditsEarned.add((BigDecimal) row.get("credits_obtenus"));
      allModulesValid &= "VALIDE".equals(row.get("statut_validation"));
    }
    BigDecimal average = weightedTotal.divide(coefficientTotal, 2, RoundingMode.HALF_UP);
    String averageColumn = ueResult ? "moyenne_ue" : "moyenne_semestre";
    String creditsStatusColumn = ueResult ? "statut_validation" : "statut";
    String status = ueResult
        ? (allModulesValid ? "VALIDE" : "NON_VALIDE")
        : (average.compareTo(TEN) >= 0 ? "VALIDE" : "NON_VALIDE");
    int updated = jdbc.update("""
        update %s set %s = ?, credits_prevus = ?, credits_obtenus = ?, %s = ?
        where %s = ? and %s = ?
        """.formatted(table, averageColumn, creditsStatusColumn, enrollmentColumn, deliberationColumn),
        average, creditsExpected, creditsEarned, status, enrollmentId, deliberationId);
    if (updated != 1) throw conflict("Le résultat agrégé publié est introuvable.");
  }

  private List<Map<String, Object>> enrolledModules(UUID departmentId, UUID semesterId) {
    return jdbc.queryForList("""
        select ip.id as inscription_id, ip.etudiant_id, ip.programme_id,
               ie.id as inscription_ec_id, ue.id as ue_element_id,
               pu.id as programme_ue_id, ec.code_ec, ec.intitule, ec.volume_tp,
               ue.coefficient,
               coalesce(ue.credits_ec_dans_ue, ec.credits_prevus) as credits,
               s.annee_id as academic_year_id
        from semestre s
        join unite_enseignement u on u.semestre_id = s.id
        join programme_ue pu on pu.ue_id = u.id
        join programme_pedagogique p on p.id = pu.programme_id and p.statut = 'ACTIF'
        join filiere f on f.id = p.filiere_id
        join ue_element ue on ue.programme_ue_id = pu.id
        join element_constitutif ec on ec.id = ue.ec_id and ec.actif = true
        join inscription_pedagogique ip on ip.programme_id = p.id and ip.statut = 'VALIDEE'
        join inscription_ec ie on ie.inscription_id = ip.id and ie.ue_element_id = ue.id
          and ie.statut in ('INSCRITE', 'VALIDEE')
        where s.id = ? and f.departement_id = ?
        order by ip.id, pu.id, ue.ordre
        """, semesterId, departmentId);
  }

  private ModuleResult calculateModule(Map<String, Object> module) {
    BigDecimal coefficient = (BigDecimal) module.get("coefficient");
    BigDecimal credits = (BigDecimal) module.get("credits");
    if (coefficient == null || coefficient.signum() <= 0) {
      throw conflict("Configurez un coefficient officiel pour " + module.get("code_ec") + " avant le calcul.");
    }
    if (credits == null || credits.signum() < 0) {
      throw conflict("Les crédits de " + module.get("code_ec") + " ne sont pas définis dans la maquette.");
    }
    UUID enrollmentCourseId = (UUID) module.get("inscription_ec_id");
    var grades = jdbc.queryForList("""
        select case when replacement_source.id is not null
                      then case when upper(replacement_source_type.categorie) = 'CONTROLE_CONTINU'
                                then 'DEVOIR' else upper(replacement_source_type.categorie) end
                    when upper(te.categorie) = 'CONTROLE_CONTINU' then 'DEVOIR'
                    else upper(te.categorie) end as category,
               case when replacement_source.id is not null then 'NORMALE'
                    else upper(coalesce(ev.session, 'NORMALE')) end as session,
               n.valeur, ev.bareme
        from note n
        join evaluation ev on ev.id = n.evaluation_id
        join type_evaluation te on te.id = ev.type_evaluation_id
        left join tentative_evaluation replacement
          on replacement.inscription_ec_id = n.inscription_ec_id
          and replacement.evaluation_tentative_id = ev.id
        left join evaluation replacement_source on replacement_source.id = replacement.evaluation_initiale_id
        left join type_evaluation replacement_source_type
          on replacement_source_type.id = replacement_source.type_evaluation_id
        where n.inscription_ec_id = ? and n.statut_note = 'VALIDEE'
          and not exists (
            select 1 from absence_evaluation abs
            where abs.inscription_ec_id = n.inscription_ec_id
              and abs.evaluation_id = n.evaluation_id and abs.statut = 'JUSTIFIEE'
          )
          and not exists (
            select 1 from tentative_evaluation replaced
            where replaced.inscription_ec_id = n.inscription_ec_id
              and replaced.evaluation_initiale_id = n.evaluation_id
          )
        order by ev.date_evaluation
        """, enrollmentCourseId);
    BigDecimal practical = singleGrade(grades, "TRAVAUX_PRATIQUES", "NORMALE", module);
    BigDecimal coursework = singleGrade(grades, "DEVOIR", "NORMALE", module);
    if (coursework == null) throw conflict("La note de devoir validée manque pour " + module.get("code_ec") + ".");
    BigDecimal practicalVolume = (BigDecimal) module.get("volume_tp");
    boolean hasPractical = practicalVolume != null && practicalVolume.signum() > 0;
    if (hasPractical && practical == null) {
      throw conflict("La note de TP validée manque pour " + module.get("code_ec") + ".");
    }
    BigDecimal classGrade = hasPractical
        ? practical.multiply(new BigDecimal("0.40")).add(coursework.multiply(new BigDecimal("0.60")))
            .setScale(2, RoundingMode.HALF_UP)
        : coursework.setScale(2, RoundingMode.HALF_UP);
    BigDecimal exam = singleGrade(grades, "EXAMEN", "NORMALE", module);
    if (exam == null) throw conflict("La note d’examen validée manque pour " + module.get("code_ec") + ".");
    BigDecimal normalFinal = classGrade.add(exam.multiply(BigDecimal.valueOf(2)))
        .divide(BigDecimal.valueOf(3), 2, RoundingMode.HALF_UP);
    BigDecimal retake = singleGrade(grades, "EXAMEN", "RATTRAPAGE", module);
    BigDecimal finalGrade = normalFinal;
    BigDecimal selectedExam = exam;
    if (retake != null) {
      BigDecimal retakeFinal = classGrade.add(retake.multiply(BigDecimal.valueOf(2)))
          .divide(BigDecimal.valueOf(3), 2, RoundingMode.HALF_UP);
      if (retakeFinal.compareTo(normalFinal) > 0) {
        finalGrade = retakeFinal;
        selectedExam = retake;
      }
    }
    return new ModuleResult(classGrade, selectedExam, finalGrade, coefficient, credits,
        (UUID) module.get("programme_ue_id"));
  }

  private BigDecimal singleGrade(
      List<Map<String, Object>> grades,
      String category,
      String session,
      Map<String, Object> module) {
    List<Map<String, Object>> matches = grades.stream()
        .filter(row -> category.equals(row.get("category")) && session.equals(row.get("session")))
        .toList();
    if (matches.isEmpty()) return null;
    BigDecimal total = BigDecimal.ZERO;
    for (Map<String, Object> grade : matches) {
      BigDecimal scale = (BigDecimal) grade.get("bareme");
      if (scale == null || scale.signum() <= 0) {
        throw conflict("Barème invalide pour " + module.get("code_ec") + ".");
      }
      total = total.add(((BigDecimal) grade.get("valeur")).multiply(TWENTY)
          .divide(scale, 2, RoundingMode.HALF_UP));
    }
    return total.divide(BigDecimal.valueOf(matches.size()), 2, RoundingMode.HALF_UP);
  }

  private void requireSemesterDepartment(UUID departmentId, UUID semesterId) {
    Integer count = jdbc.queryForObject("""
        select count(distinct s.id)
        from semestre s
        join unite_enseignement u on u.semestre_id = s.id
        join programme_ue pu on pu.ue_id = u.id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where s.id = ? and f.departement_id = ?
        """, Integer.class, semesterId, departmentId);
    if (count == null || count == 0) throw notFound("Semestre introuvable dans ce département.");
  }

  private void verifyDepartmentAccess(UUID departmentId, Authentication authentication) {
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    if (authentication.getAuthorities().stream()
        .anyMatch(authority -> "ADMIN".equals(authority.getAuthority()))) return;
    Integer permitted = jdbc.queryForObject("""
        select count(*) from responsabilite_departement rd
        join utilisateur u on u.id = rd.utilisateur_id
        where u.login = ? and rd.departement_id = ? and rd.statut = 'ACTIVE'
          and rd.date_debut <= current_date and (rd.date_fin is null or rd.date_fin >= current_date)
        """, Integer.class, authentication.getName(), departmentId);
    if (permitted == null || permitted == 0) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN,
          "Accès non autorisé à ce département.");
    }
  }

  private UUID userId(Authentication authentication) {
    return jdbc.query("select id from utilisateur where login = ?",
        rs -> rs.next() ? (UUID) rs.getObject(1) : null, authentication.getName());
  }

  private void audit(UUID actorId, String action, String objectType, UUID objectId, String reason) {
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, ?, ?, ?, ?)
        """, actorId, action, objectType, objectId, reason);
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

  public record CoefficientCommand(BigDecimal coefficient) {}
  public record AbsenceCommand(UUID studentId, Boolean justified, String reason) {}
  public record ReplacementGradeCommand(BigDecimal grade, Instant performedAt) {}
  public record DeliberationCommand(Instant appealDeadline) {}
  public record AppealDecisionCommand(
      String decision, String comment, UUID noteId, BigDecimal correctedValue) {}
  public record RetakeScheduleCommand(Instant dateSession) {}
  private record SemesterWindow(int count, LocalDate lastEnd) {}
  private record AppealCorrectionContext(
      UUID resultId, UUID deliberationId, UUID inscriptionCourseId, UUID enrollmentId,
      UUID semesterId, UUID programUeId, BigDecimal mcc, BigDecimal examGrade,
      BigDecimal finalGrade, String version) {}
  private record CorrectedAssessment(BigDecimal value, BigDecimal scale, UUID evaluationId) {}
  private record ModuleResult(
      BigDecimal classGrade, BigDecimal examGrade, BigDecimal finalGrade,
      BigDecimal coefficient, BigDecimal credits, UUID programUeId) {}
}
