package ml.eniabt.si.department;

import java.security.SecureRandom;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/departements/{departmentId}/scolarite")
public class DepartmentEnrollmentController {
  private static final SecureRandom RANDOM = new SecureRandom();

  private final JdbcTemplate jdbc;
  private final DepartmentAccessGuard accessGuard;

  public DepartmentEnrollmentController(JdbcTemplate jdbc, DepartmentAccessGuard accessGuard) {
    this.jdbc = jdbc;
    this.accessGuard = accessGuard;
  }

  @GetMapping("/references")
  public Map<String, Object> references(
      @PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    return Map.of(
        "programs", jdbc.queryForList("""
            select p.id, p.code, p.version, p.classe_id as class_id,
                   c.code as class_code, c.libelle as class_label
            from programme_pedagogique p
            join filiere f on f.id = p.filiere_id
            join classe c on c.id = p.classe_id
            where f.departement_id = ? and p.statut = 'ACTIF'
              and p.date_effet_debut <= current_date
              and (p.date_effet_fin is null or p.date_effet_fin >= current_date)
            order by p.code, p.version
            """, departmentId),
        "promotions", jdbc.queryForList("""
            select pr.id, pr.code, pr.libelle as label, pr.annee_id as academic_year_id,
                   a.libelle as academic_year, pr.classe_id as class_id,
                   c.code as class_code, c.libelle as class_label
            from promotion pr
            join annee_academique a on a.id = pr.annee_id
            join classe c on c.id = pr.classe_id
            where pr.statut = 'ACTIVE' and a.statut = 'OUVERTE'
              and exists (
                select 1 from programme_pedagogique p
                join filiere f on f.id = p.filiere_id
                where p.classe_id = pr.classe_id and p.statut = 'ACTIF'
                  and f.departement_id = ?
              )
            order by a.date_debut desc, c.code, pr.code
            """, departmentId),
        "groups", jdbc.queryForList("""
            select g.id, g.classe_id as class_id, g.code, g.libelle as label
            from groupe_pedagogique g
            join programme_pedagogique p on p.classe_id = g.classe_id and p.statut = 'ACTIF'
            join filiere f on f.id = p.filiere_id
            where f.departement_id = ? and g.statut = 'ACTIF'
            group by g.id, g.classe_id, g.code, g.libelle
            order by g.classe_id, g.code
            """, departmentId));
  }

  @GetMapping("/inscriptions")
  public List<Map<String, Object>> enrollments(
      @PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    return jdbc.queryForList("""
        select ip.id as enrollment_id, ip.etudiant_id as student_id,
               e.matricule, e.nom, e.prenoms, e.email,
               ip.numero_inscription as reference, ip.date_inscription as enrolled_at,
               ip.statut as status, a.libelle as academic_year,
               p.id as program_id, p.code as program_code, p.version as program_version,
               pr.id as promotion_id, pr.code as promotion_code, pr.libelle as promotion_label,
               placement_program.classe_id as class_id,
               c.code as class_code, c.libelle as class_label,
               g.id as group_id, g.code as group_code, g.libelle as group_label,
               ac.date_debut as placement_from, ac.date_fin as placement_until
        from inscription_pedagogique ip
        join etudiant e on e.id = ip.etudiant_id
        join annee_academique a on a.id = (
          select p0.annee_id from promotion p0 where p0.id = ip.promotion_id
        )
        join programme_pedagogique p on p.id = ip.programme_id
        join filiere f on f.id = p.filiere_id
        join promotion pr on pr.id = ip.promotion_id
        join affectation_classe ac on ac.inscription_id = ip.id and ac.date_fin is null
        join programme_pedagogique placement_program on placement_program.id = ac.programme_id
        join classe c on c.id = placement_program.classe_id
        left join affectation_groupe ag on ag.affectation_classe_id = ac.id and ag.date_fin is null
        left join groupe_pedagogique g on g.id = ag.groupe_id
        where f.departement_id = ?
        order by a.date_debut desc, e.nom, e.prenoms
        """, departmentId);
  }

  @GetMapping("/dossiers")
  public List<Map<String, Object>> students(
      @PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    return jdbc.queryForList("""
        select distinct e.id, e.matricule, e.nom, e.prenoms, e.email
        from etudiant e
        join inscription_pedagogique ip on ip.etudiant_id = e.id
        join programme_pedagogique p on p.id = ip.programme_id
        join filiere f on f.id = p.filiere_id
        where e.statut = 'ACTIF' and f.departement_id = ?
        order by e.nom, e.prenoms, e.matricule
        """, departmentId);
  }

  @GetMapping("/dossiers/{studentId}")
  public Map<String, Object> studentDetail(
      @PathVariable UUID departmentId,
      @PathVariable UUID studentId,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    var students = jdbc.queryForList("""
        select distinct e.id, e.matricule, e.nom, e.prenoms, e.email, e.statut
        from etudiant e
        join inscription_pedagogique ip on ip.etudiant_id = e.id
        join programme_pedagogique p on p.id = ip.programme_id
        join filiere f on f.id = p.filiere_id
        where e.id = ? and f.departement_id = ?
        """, studentId, departmentId);
    if (students.isEmpty()) {
      throw notFound("Dossier étudiant introuvable dans le périmètre de ce département.");
    }
    var enrollments = jdbc.queryForList("""
        select ip.id as enrollment_id, ip.numero_inscription as reference,
               ip.date_inscription as enrolled_at, ip.statut as status,
               a.libelle as academic_year,
               p.code as program_code, p.version as program_version,
               pr.code as promotion_code, pr.libelle as promotion_label,
               c.code as class_code, c.libelle as class_label,
               g.code as group_code, g.libelle as group_label
        from inscription_pedagogique ip
        join promotion pr on pr.id = ip.promotion_id
        join annee_academique a on a.id = pr.annee_id
        join programme_pedagogique p on p.id = ip.programme_id
        join filiere f on f.id = p.filiere_id
        join classe c on c.id = p.classe_id
        left join affectation_classe ac on ac.inscription_id = ip.id and ac.date_fin is null
        left join affectation_groupe ag on ag.affectation_classe_id = ac.id and ag.date_fin is null
        left join groupe_pedagogique g on g.id = ag.groupe_id
        where ip.etudiant_id = ? and f.departement_id = ?
        order by a.date_debut desc, ip.date_inscription desc
        """, studentId, departmentId);
    var courseEnrollments = jdbc.queryForList("""
        select ie.id, ie.origine as origin, ie.statut as status,
               a.libelle as academic_year,
               ue.code_ue as ue_code, ue.intitule as ue_label,
               ec.code_ec as ec_code, ec.intitule as ec_label
        from inscription_ec ie
        join inscription_pedagogique ip on ip.id = ie.inscription_id
        join promotion pr on pr.id = ip.promotion_id
        join annee_academique a on a.id = pr.annee_id
        join programme_pedagogique p on p.id = ip.programme_id
        join filiere f on f.id = p.filiere_id
        join ue_element uel on uel.id = ie.ue_element_id
        join element_constitutif ec on ec.id = uel.ec_id
        join programme_ue pu on pu.id = uel.programme_ue_id
        join unite_enseignement ue on ue.id = pu.ue_id
        where ip.etudiant_id = ? and f.departement_id = ?
        order by a.date_debut desc, ue.code_ue, ec.code_ec
        """, studentId, departmentId);
    return Map.of(
        "student", students.getFirst(),
        "enrollments", enrollments,
        "courseEnrollments", courseEnrollments);
  }

  @PostMapping("/inscriptions")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createEnrollment(
      @PathVariable UUID departmentId,
      @RequestBody EnrollmentCommand input,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    requireAdmin(authentication);
    if (input == null || input.promotionId() == null || input.programId() == null
        || input.enrolledAt() == null) {
      throw badRequest("Promotion, programme et date d’inscription sont obligatoires.");
    }

    var target = findTarget(departmentId, input.promotionId(), input.programId(), input.enrolledAt());
    UUID studentId;
    String matricule;
    if (input.studentId() != null) {
      studentId = input.studentId();
      Map<String, Object> student = jdbc.query("""
          select id, matricule from etudiant where id = ? and statut = 'ACTIF' for update
          """, rs -> rs.next()
              ? Map.of("id", (UUID) rs.getObject("id"), "matricule", rs.getString("matricule"))
              : null, studentId);
      if (student == null) throw notFound("Dossier étudiant actif introuvable.");
      matricule = (String) student.get("matricule");
    } else {
      validateStudentInput(input);
      if (input.email() != null && !input.email().isBlank()
          && jdbc.queryForObject(
              "select count(*) from etudiant where lower(email) = lower(?)",
              Integer.class, input.email().trim()) > 0) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette adresse électronique est déjà utilisée.");
      }
      studentId = UUID.randomUUID();
      matricule = createStudent(input, target.yearCode(), studentId);
    }

    Integer existingEnrollment = jdbc.queryForObject("""
        select count(*) from inscription_pedagogique ip
        join promotion p on p.id = ip.promotion_id
        where ip.etudiant_id = ? and p.annee_id = ?
        """, Integer.class, studentId, target.academicYearId());
    if (existingEnrollment != null && existingEnrollment > 0) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Cet étudiant possède déjà une inscription pour cette année académique.");
    }

    UUID enrollmentId = UUID.randomUUID();
    String enrollmentReference = "INS-" + target.yearCode() + "-"
        + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    jdbc.update("""
        insert into inscription_pedagogique
          (id, etudiant_id, promotion_id, programme_id, date_inscription, statut, numero_inscription)
        values (?, ?, ?, ?, ?, 'BROUILLON', ?)
        """, enrollmentId, studentId, input.promotionId(), input.programId(),
        input.enrolledAt(), enrollmentReference);

    UUID placementId = UUID.randomUUID();
    jdbc.update("""
        insert into affectation_classe
          (id, inscription_id, promotion_id, programme_id, date_debut, motif, auteur_id)
        values (?, ?, ?, ?, ?, 'Affectation initiale', ?)
        """, placementId, enrollmentId, input.promotionId(), input.programId(),
        input.enrolledAt(), actorId(authentication));
    if (input.groupId() != null) {
      addGroupPlacement(placementId, target.classId(), input.groupId(), input.enrolledAt(), null);
    }
    audit(authentication, "STUDENT_ENROLLMENT_CREATED", "inscription_pedagogique",
        enrollmentId, "Brouillon d’inscription annuelle créé.");
    return Map.of(
        "studentId", studentId,
        "matricule", matricule,
        "enrollmentId", enrollmentId,
        "reference", enrollmentReference,
        "status", "BROUILLON");
  }

  @PutMapping("/inscriptions/{enrollmentId}/validation")
  @Transactional
  public Map<String, Object> validateEnrollment(
      @PathVariable UUID departmentId,
      @PathVariable UUID enrollmentId,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    requireAdmin(authentication);
    Map<String, Object> enrollment = jdbc.query("""
        select ip.programme_id, ip.promotion_id, ip.date_inscription, ip.statut,
               p.classe_id, p.annee_id
        from inscription_pedagogique ip
        join programme_pedagogique pp on pp.id = ip.programme_id
        join filiere f on f.id = pp.filiere_id
        join promotion p on p.id = ip.promotion_id
        where ip.id = ? and f.departement_id = ?
        for update of ip
        """, rs -> rs.next() ? Map.of(
            "programId", (UUID) rs.getObject("programme_id"),
            "promotionId", (UUID) rs.getObject("promotion_id"),
            "enrolledAt", rs.getDate("date_inscription").toLocalDate(),
            "status", rs.getString("statut"),
            "classId", (UUID) rs.getObject("classe_id"),
            "academicYearId", (UUID) rs.getObject("annee_id")) : null,
        enrollmentId, departmentId);
    if (enrollment == null) throw notFound("Inscription introuvable dans ce département.");
    if (!"BROUILLON".equals(enrollment.get("status"))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Seul un brouillon peut être validé.");
    }

    UUID programId = (UUID) enrollment.get("programId");
    Integer courseCount = jdbc.queryForObject("""
        select count(*) from programme_ue pu
        join ue_element ue on ue.programme_ue_id = pu.id
        where pu.programme_id = ?
        """, Integer.class, programId);
    if (courseCount == null || courseCount == 0) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Le programme ne contient aucune unité de cours à inscrire.");
    }
    insertProgramCourses(enrollmentId, programId, "OBLIGATOIRE");
    jdbc.update("update inscription_pedagogique set statut = 'VALIDEE' where id = ?", enrollmentId);
    audit(authentication, "STUDENT_ENROLLMENT_VALIDATED", "inscription_pedagogique",
        enrollmentId, "Inscription validée; inscriptions aux cours du programme générées.");
    return Map.of("enrollmentId", enrollmentId, "status", "VALIDEE", "coursesEnrolled", courseCount);
  }

  @PostMapping("/inscriptions/{enrollmentId}/transferts")
  @Transactional
  public Map<String, Object> transferEnrollment(
      @PathVariable UUID departmentId,
      @PathVariable UUID enrollmentId,
      @RequestBody TransferCommand input,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    requireAdmin(authentication);
    if (input == null || input.programId() == null || input.promotionId() == null
        || input.effectiveOn() == null || input.reason() == null || input.reason().isBlank()) {
      throw badRequest("Programme, promotion, date d’effet et motif du transfert sont obligatoires.");
    }

    Map<String, Object> current = jdbc.query("""
        select ip.programme_id, ip.promotion_id, ip.statut, p.annee_id,
               ac.id as placement_id, ac.date_debut, ac.date_fin
        from inscription_pedagogique ip
        join programme_pedagogique pp on pp.id = ip.programme_id
        join filiere f on f.id = pp.filiere_id
        join promotion p on p.id = ip.promotion_id
        join affectation_classe ac on ac.inscription_id = ip.id and ac.date_fin is null
        where ip.id = ? and f.departement_id = ?
        for update of ip, ac
        """, rs -> rs.next() ? Map.of(
            "programId", (UUID) rs.getObject("programme_id"),
            "promotionId", (UUID) rs.getObject("promotion_id"),
            "status", rs.getString("statut"),
            "academicYearId", (UUID) rs.getObject("annee_id"),
            "placementId", (UUID) rs.getObject("placement_id"),
            "dateFrom", rs.getDate("date_debut").toLocalDate()) : null,
        enrollmentId, departmentId);
    if (current == null) throw notFound("Inscription active introuvable dans ce département.");
    if (!"VALIDEE".equals(current.get("status"))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Seule une inscription validée peut être transférée.");
    }
    LocalDate effectiveOn = input.effectiveOn();
    LocalDate currentStart = (LocalDate) current.get("dateFrom");
    if (!effectiveOn.isAfter(currentStart)) {
      throw badRequest("La date du transfert doit être postérieure au début de l’affectation en cours.");
    }
    var target = findTarget(departmentId, input.promotionId(), input.programId(), effectiveOn);
    if (!target.academicYearId().equals(current.get("academicYearId"))) {
      throw badRequest("Un transfert conserve l’année académique de l’inscription.");
    }
    if (input.programId().equals(current.get("programId"))
        && input.promotionId().equals(current.get("promotionId"))) {
      throw badRequest("Le programme et la promotion cibles sont identiques à l’affectation actuelle.");
    }
    if (input.reason().trim().length() > 1000) throw badRequest("Le motif ne peut dépasser 1 000 caractères.");

    UUID oldPlacementId = (UUID) current.get("placementId");
    LocalDate previousDay = effectiveOn.minusDays(1);
    Integer futureGroupPlacement = jdbc.queryForObject("""
        select count(*) from affectation_groupe
        where affectation_classe_id = ? and date_fin is null and date_debut >= ?
        """, Integer.class, oldPlacementId, effectiveOn);
    if (futureGroupPlacement != null && futureGroupPlacement > 0) {
      throw badRequest("La date du transfert doit être postérieure au début de l’affectation au groupe en cours.");
    }
    jdbc.update("""
        update affectation_groupe set date_fin = ?
        where affectation_classe_id = ? and date_fin is null
        """, previousDay, oldPlacementId);
    jdbc.update("update affectation_classe set date_fin = ? where id = ?", previousDay, oldPlacementId);

    UUID newPlacementId = UUID.randomUUID();
    jdbc.update("""
        insert into affectation_classe
          (id, inscription_id, promotion_id, programme_id, date_debut, motif, auteur_id)
        values (?, ?, ?, ?, ?, ?, ?)
        """, newPlacementId, enrollmentId, input.promotionId(), input.programId(),
        effectiveOn, input.reason().trim(), actorId(authentication));
    if (input.groupId() != null) {
      addGroupPlacement(newPlacementId, target.classId(), input.groupId(), effectiveOn, input.reason().trim());
    }
    jdbc.update("""
        update inscription_pedagogique set promotion_id = ?, programme_id = ?
        where id = ?
        """, input.promotionId(), input.programId(), enrollmentId);
    insertProgramCourses(enrollmentId, input.programId(), "TRANSFERT");
    audit(authentication, "STUDENT_ENROLLMENT_TRANSFERRED", "inscription_pedagogique",
        enrollmentId, input.reason().trim());
    return Map.of(
        "enrollmentId", enrollmentId,
        "placementId", newPlacementId,
        "programId", input.programId(),
        "promotionId", input.promotionId(),
        "effectiveOn", effectiveOn,
        "status", "TRANSFEREE");
  }

  @PostMapping("/classes/{classId}/groupes")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createGroup(
      @PathVariable UUID departmentId,
      @PathVariable UUID classId,
      @RequestBody GroupCommand input,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    String code = input == null || input.code() == null ? "" : input.code().trim();
    String label = input == null || input.label() == null ? "" : input.label().trim();
    if (code.isBlank() || code.length() > 40 || label.isBlank() || label.length() > 120) {
      throw badRequest("Un code (40 caractères max.) et un libellé de groupe (120 max.) sont obligatoires.");
    }
    requireExists("""
        select count(*) from classe c
        join programme_pedagogique p on p.classe_id = c.id and p.statut = 'ACTIF'
        join filiere f on f.id = p.filiere_id
        where c.id = ? and f.departement_id = ?
        """, "La classe est introuvable ou hors de ce département.", classId, departmentId);
    UUID groupId = UUID.randomUUID();
    try {
      jdbc.update("""
          insert into groupe_pedagogique (id, classe_id, code, libelle, statut)
          values (?, ?, ?, ?, 'ACTIF')
          """, groupId, classId, code, label);
    } catch (org.springframework.dao.DuplicateKeyException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce code de groupe existe déjà dans cette classe.", exception);
    }
    audit(authentication, "TEACHING_GROUP_CREATED", "groupe_pedagogique", groupId, "Groupe créé.");
    return Map.of("id", groupId, "classId", classId, "code", code, "label", label);
  }

  private static void requireAdmin(Authentication authentication) {
    boolean isAdmin = authentication != null && authentication.getAuthorities().stream()
        .anyMatch(a -> "ADMIN".equals(a.getAuthority()));
    if (!isAdmin) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN,
          "La création, la validation et la modification administrative des inscriptions sont réservées à l’administration.");
    }
  }

  private Target findTarget(UUID departmentId, UUID promotionId, UUID programId, LocalDate onDate) {
    Map<String, Object> target = jdbc.query("""
        select pr.id as promotion_id, pr.annee_id, pr.classe_id,
               a.libelle as academic_year, a.date_debut as year_start, a.date_fin as year_end
        from promotion pr
        join annee_academique a on a.id = pr.annee_id
        join programme_pedagogique p on p.id = ?
        join filiere f on f.id = p.filiere_id
        where pr.id = ? and pr.statut = 'ACTIVE' and a.statut = 'OUVERTE'
          and p.statut = 'ACTIF' and f.departement_id = ?
          and p.classe_id = pr.classe_id
          and p.date_effet_debut <= ? and (p.date_effet_fin is null or p.date_effet_fin >= ?)
        for share of pr, p
        """, rs -> rs.next() ? Map.of(
            "promotionId", (UUID) rs.getObject("promotion_id"),
            "academicYearId", (UUID) rs.getObject("annee_id"),
            "classId", (UUID) rs.getObject("classe_id"),
            "academicYear", rs.getString("academic_year"),
            "yearStart", rs.getDate("year_start").toLocalDate(),
            "yearEnd", rs.getDate("year_end").toLocalDate()) : null,
        programId, promotionId, departmentId, onDate, onDate);
    if (target == null) {
      throw badRequest("Le programme et la promotion doivent être actifs, compatibles et appartenir au département.");
    }
    LocalDate yearStart = (LocalDate) target.get("yearStart");
    LocalDate yearEnd = (LocalDate) target.get("yearEnd");
    if (onDate.isBefore(yearStart) || onDate.isAfter(yearEnd)) {
      throw badRequest("La date d’effet doit être comprise dans l’année académique sélectionnée.");
    }
    String academicYear = (String) target.get("academicYear");
    if (academicYear.length() < 4 || !academicYear.substring(0, 4).matches("\\d{4}")) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Le libellé de l’année ne permet pas de générer le matricule.");
    }
    return new Target(
        (UUID) target.get("promotionId"),
        (UUID) target.get("academicYearId"),
        (UUID) target.get("classId"),
        academicYear.substring(0, 4));
  }

  private void validateStudentInput(EnrollmentCommand input) {
    if (input.nom() == null || input.nom().trim().length() < 2
        || input.prenoms() == null || input.prenoms().trim().length() < 2) {
      throw badRequest("Le nom et le prénom de l’étudiant sont obligatoires (2 caractères minimum).");
    }
    if (input.nom().trim().length() > 100 || input.prenoms().trim().length() > 150) {
      throw badRequest("Le nom ou le prénom dépasse la longueur autorisée.");
    }
    if (input.dateNaissance() != null) {
      if (!input.dateNaissance().isBefore(LocalDate.now())
          || input.dateNaissance().isBefore(LocalDate.of(1900, 1, 1))) {
        throw badRequest("La date de naissance doit être antérieure à aujourd’hui (et postérieure à 1900).");
      }
    }
    if (input.email() != null && !input.email().isBlank()) {
      String email = input.email().trim();
      if (email.length() > 160 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")) {
        throw badRequest("Format d’adresse électronique invalide (ex. nom@domaine.ml).");
      }
    }
    if (input.telephone() != null && !input.telephone().isBlank()) {
      String tel = input.telephone().trim();
      String digits = tel.replaceAll("[^0-9]", "");
      if (tel.length() > 40
          || !tel.matches("^\\+?[0-9][0-9\\s().-]{6,22}[0-9]$")
          || digits.length() < 8
          || digits.length() > 15) {
        throw badRequest(
            "Format de numéro de téléphone invalide (8 à 15 chiffres, format international accepté).");
      }
    }
  }

  private String createStudent(EnrollmentCommand input, String yearCode, UUID studentId) {
    for (int attempt = 0; attempt < 20; attempt++) {
      String matricule = "ENI-" + yearCode + "-"
          + String.format("%06d", RANDOM.nextInt(1_000_000));
      try {
        int inserted = jdbc.update("""
            insert into etudiant (id, matricule, nom, prenoms, date_naissance, email, telephone, statut)
            values (?, ?, ?, ?, ?, ?, ?, 'ACTIF')
            on conflict (matricule) do nothing
            """, studentId, matricule, input.nom().trim(), input.prenoms().trim(),
            input.dateNaissance(), normalize(input.email()), normalize(input.telephone()));
        if (inserted == 1) return matricule;
      } catch (org.springframework.dao.DuplicateKeyException exception) {
        throw new ResponseStatusException(
            HttpStatus.CONFLICT, "L’adresse électronique de cet étudiant est déjà utilisée.", exception);
      }
    }
    throw new ResponseStatusException(
        HttpStatus.CONFLICT, "Impossible de générer un matricule unique après plusieurs tentatives.");
  }

  private void addGroupPlacement(
      UUID placementId, UUID classId, UUID groupId, LocalDate effectiveOn, String reason) {
    requireExists("""
        select count(*) from groupe_pedagogique
        where id = ? and classe_id = ? and statut = 'ACTIF'
        """, "Le groupe n’appartient pas à la classe cible ou n’est pas actif.", groupId, classId);
    jdbc.update("""
        insert into affectation_groupe
          (id, affectation_classe_id, groupe_id, date_debut, motif)
        values (?, ?, ?, ?, ?)
        """, UUID.randomUUID(), placementId, groupId, effectiveOn, reason);
  }

  private void insertProgramCourses(UUID enrollmentId, UUID programId, String origin) {
    jdbc.update("""
        insert into inscription_ec (inscription_id, ue_element_id, statut, origine)
        select ?, ue.id, 'INSCRITE', ?
        from programme_ue pu
        join ue_element ue on ue.programme_ue_id = pu.id
        where pu.programme_id = ?
        on conflict (inscription_id, ue_element_id) do nothing
        """, enrollmentId, origin, programId);
  }

  private UUID actorId(Authentication authentication) {
    return jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
  }

  private void audit(
      Authentication authentication, String action, String objectType, UUID objectId, String reason) {
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, ?, ?, ?, ?)
        """, actorId(authentication), action, objectType, objectId, reason);
  }

  private String normalize(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private void requireExists(String sql, String message, Object... arguments) {
    Integer count = jdbc.queryForObject(sql, Integer.class, arguments);
    if (count == null || count == 0) throw badRequest(message);
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }

  public record EnrollmentCommand(
      UUID studentId,
      String nom,
      String prenoms,
      LocalDate dateNaissance,
      String email,
      String telephone,
      UUID promotionId,
      UUID programId,
      UUID groupId,
      LocalDate enrolledAt) {}

  public record TransferCommand(
      UUID programId, UUID promotionId, UUID groupId, LocalDate effectiveOn, String reason) {}

  public record GroupCommand(String code, String label) {}

  private record Target(UUID promotionId, UUID academicYearId, UUID classId, String yearCode) {}
}
