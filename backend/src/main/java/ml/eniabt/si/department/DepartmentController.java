package ml.eniabt.si.department;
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

/** Department-scoped catalog and teaching-assignment endpoints. */
@RestController
@RequestMapping("/api/departements/{departmentId}")
public class DepartmentController {
  private final JdbcTemplate jdbc;
  private final DepartmentAccessGuard accessGuard;

  public DepartmentController(JdbcTemplate jdbc, DepartmentAccessGuard accessGuard) {
    this.jdbc = jdbc;
    this.accessGuard = accessGuard;
  }

  @GetMapping("/overview")
  public Map<String, Object> overview(@PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    var department = jdbc.query(
        "select id, code, libelle from departement where id = ? and actif = true",
        rs -> rs.next() ? Map.of("id", rs.getObject("id"), "code", rs.getString("code"), "label", rs.getString("libelle")) : null,
        departmentId);
    if (department == null) throw notFound("Département introuvable.");

    return Map.of(
        "department", department,
        "roleLabel", authentication.getAuthorities().stream()
            .anyMatch(authority -> "ADMIN".equals(authority.getAuthority()))
                ? "Administrateur" : "Chef de département",
        "activePrograms", count("select count(*) from programme_pedagogique p join filiere f on f.id = p.filiere_id where f.departement_id = ? and p.statut = 'ACTIF'", departmentId),
        "validatedEnrollments", count("select count(distinct ip.etudiant_id) from inscription_pedagogique ip join programme_pedagogique p on p.id = ip.programme_id join filiere f on f.id = p.filiere_id where f.departement_id = ? and ip.statut = 'VALIDEE'", departmentId),
        "activeTeachers", count("select count(distinct i.enseignant_id) from intervention_departement i where i.departement_id = ? and i.statut = 'ACTIVE'", departmentId),
        "courseUnits", count("select count(distinct ue.ec_id) from programme_pedagogique p join filiere f on f.id = p.filiere_id join programme_ue pu on pu.programme_id = p.id join ue_element ue on ue.programme_ue_id = pu.id where f.departement_id = ? and p.statut = 'ACTIF'", departmentId));
  }

  @GetMapping("/references")
  public Map<String, Object> references(@PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    var departmentTeachers = jdbc.queryForList("""
        select distinct e.id, e.matricule_enseignant as code, e.nom, e.prenoms
        from enseignant e join intervention_departement i on i.enseignant_id = e.id
        where i.departement_id = ? and i.statut = 'ACTIVE' and e.statut = 'ACTIF'
          and i.date_debut <= current_date and (i.date_fin is null or i.date_fin >= current_date)
        order by e.nom, e.prenoms
        """, departmentId);
    return Map.of(
        "filieres", jdbc.queryForList("select id, code, libelle as label from filiere where departement_id = ? and actif = true order by libelle", departmentId),
        "classes", jdbc.queryForList("""
            select distinct c.id, c.code, c.libelle as label, c.cycle, c.niveau
            from classe c join programme_pedagogique p on p.classe_id = c.id
            join filiere f on f.id = p.filiere_id
            where f.departement_id = ? and c.actif = true order by c.code
            """, departmentId),
        "availableTeachers", List.of(),
        "canManageDepartmentTeachers", false,
        "canActivatePrograms", false,
        "teachers", departmentTeachers,
        "courseUnits", jdbc.queryForList("""
            select distinct ec.id, ec.code_ec as code, ec.intitule as label
            from element_constitutif ec
            join ue_element ue on ue.ec_id = ec.id
            join programme_ue pu on pu.id = ue.programme_ue_id
            join programme_pedagogique p on p.id = pu.programme_id
            join filiere f on f.id = p.filiere_id
            where f.departement_id = ? and p.statut = 'ACTIF' and ec.actif = true
            order by ec.code_ec
            """, departmentId));
  }

  @GetMapping("/programmes")
  public List<Map<String, Object>> programmes(@PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    return jdbc.queryForList(programmeQuery(), departmentId);
  }

  @PostMapping("/programmes")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createProgramme(@PathVariable UUID departmentId, @RequestBody ProgrammeCommand input, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    validateProgramme(input);
    verifyFiliere(departmentId, input.filiereId());
    requireExists("select count(*) from classe c join programme_pedagogique p on p.classe_id = c.id join filiere f on f.id = p.filiere_id where c.id = ? and c.actif = true and f.departement_id = ?", "Classe invalide ou hors du département.", input.classeId(), departmentId);
    UUID id = UUID.randomUUID();
    jdbc.update("""
        insert into programme_pedagogique (id, filiere_id, classe_id, code, version, date_effet_debut, date_effet_fin, statut)
        values (?, ?, ?, ?, ?, ?, ?, ?)
        """, id, input.filiereId(), input.classeId(), input.code().trim(), input.version().trim(), input.effectiveFrom(), input.effectiveUntil(), normalizeStatus(input.status()));
    audit(authentication, "DEPARTMENT_PROGRAM_CREATED", "programme_pedagogique", id, "Création d'un programme départemental");
    return Map.of("id", id, "status", "created");
  }

  @PutMapping("/programmes/{programmeId}")
  @Transactional
  public Map<String, Object> updateProgramme(@PathVariable UUID departmentId, @PathVariable UUID programmeId, @RequestBody ProgrammeCommand input, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    validateProgramme(input);
    verifyFiliere(departmentId, input.filiereId());
    requireExists("select count(*) from programme_pedagogique where id = ? and filiere_id in (select id from filiere where departement_id = ?)", "Programme introuvable dans ce département.", programmeId, departmentId);
    requireExists("select count(*) from classe c join programme_pedagogique p on p.classe_id = c.id join filiere f on f.id = p.filiere_id where c.id = ? and c.actif = true and f.departement_id = ?", "Classe invalide ou hors du département.", input.classeId(), departmentId);
    String currentStatus = jdbc.queryForObject("select statut from programme_pedagogique where id = ?", String.class, programmeId);
    if ("ACTIF".equals(currentStatus)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Un programme actif est versionné et ne peut pas être modifié en place. Créez une nouvelle version.");
    int changed = jdbc.update("""
        update programme_pedagogique set filiere_id = ?, classe_id = ?, code = ?, version = ?,
        date_effet_debut = ?, date_effet_fin = ?, statut = ? where id = ?
        """, input.filiereId(), input.classeId(), input.code().trim(), input.version().trim(), input.effectiveFrom(), input.effectiveUntil(), normalizeStatus(input.status()), programmeId);
    if (changed == 0) throw notFound("Programme introuvable.");
    audit(authentication, "DEPARTMENT_PROGRAM_UPDATED", "programme_pedagogique", programmeId, "Mise à jour d'un programme départemental");
    return Map.of("id", programmeId, "status", "updated");
  }

  @PostMapping("/interventions")
  public void addTeacherToDepartment(@PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le rattachement d'un enseignant requiert une délégation institutionnelle validée et n'est pas activé.");
  }

  @GetMapping("/affectations")
  public List<Map<String, Object>> assignments(@PathVariable UUID departmentId, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    return jdbc.queryForList("""
        select ae.id, ae.enseignant_id as teacher_id, e.matricule_enseignant as teacher_code,
               e.nom, e.prenoms, ae.ue_element_id as course_unit_id, ec.code_ec as course_code,
               ec.intitule as course_label, ae.role_enseignement as duty, ae.date_debut as valid_from,
               ae.date_fin as valid_until, ae.statut as status
        from affectation_enseignement ae
        join enseignant e on e.id = ae.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where f.departement_id = ? order by ae.date_debut desc, e.nom, ec.code_ec
        """, departmentId);
  }

  @PostMapping("/affectations")
  @Transactional
  public Map<String, Object> createAssignment(@PathVariable UUID departmentId, @RequestBody AssignmentCommand input, Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    if (input.teacherId() == null || input.courseUnitId() == null || input.validFrom() == null) throw badRequest("Enseignant, élément de cours et date de début sont requis.");
    if (input.validUntil() != null && input.validUntil().isBefore(input.validFrom())) throw badRequest("La date de fin précède la date de début.");
    String duty = input.duty() == null || input.duty().isBlank() ? "LECTURER" : input.duty().trim().toUpperCase();
    if (!List.of("COORDINATOR", "LECTURER", "ASSISTANT", "OTHER").contains(duty)) throw badRequest("Rôle d'enseignement invalide.");
    requireExists("""
        select count(*) from enseignant e join intervention_departement i on i.enseignant_id = e.id
        where e.id = ? and e.statut = 'ACTIF' and i.departement_id = ? and i.statut = 'ACTIVE'
          and i.date_debut <= ? and (i.date_fin is null or i.date_fin >= ?)
        """, "Cet enseignant n'a pas d'intervention active dans le département à cette date.", input.teacherId(), departmentId, input.validFrom(), input.validFrom());
    requireExists("""
        select count(*) from ue_element ue join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id join filiere f on f.id = p.filiere_id
        where ue.id = ? and f.departement_id = ? and p.statut = 'ACTIF'
        """, "L'élément de cours n'appartient pas à un programme actif de ce département.", input.courseUnitId(), departmentId);
    Integer duplicate;
    if (input.validUntil() == null) {
      duplicate = jdbc.queryForObject("""
          select count(*) from affectation_enseignement
          where enseignant_id = ? and ue_element_id = ? and role_enseignement = ? and statut = 'ACTIVE'
            and (date_fin is null or date_fin >= ?)
          """, Integer.class, input.teacherId(), input.courseUnitId(), duty, input.validFrom());
    } else {
      duplicate = jdbc.queryForObject("""
          select count(*) from affectation_enseignement
          where enseignant_id = ? and ue_element_id = ? and role_enseignement = ? and statut = 'ACTIVE'
            and date_debut <= ? and (date_fin is null or date_fin >= ?)
          """, Integer.class, input.teacherId(), input.courseUnitId(), duty, input.validUntil(), input.validFrom());
    }
    if (duplicate != null && duplicate > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Une affectation active recouvre déjà cette période.");

    UUID id = UUID.randomUUID();
    jdbc.update("""
        insert into affectation_enseignement (id, enseignant_id, ue_element_id, date_debut, date_fin, role_enseignement, statut)
        values (?, ?, ?, ?, ?, ?, 'ACTIVE')
        """, id, input.teacherId(), input.courseUnitId(), input.validFrom(), input.validUntil(), duty);
    audit(authentication, "DEPARTMENT_TEACHING_ASSIGNMENT_CREATED", "affectation_enseignement", id, "Affectation pédagogique créée");
    return Map.of("id", id, "status", "created");
  }

  private long count(String sql, UUID departmentId) {
    Long value = jdbc.queryForObject(sql, Long.class, departmentId);
    return value == null ? 0L : value;
  }

  private String programmeQuery() {
    return """
        select p.id, p.code, p.version, p.statut as status, p.filiere_id, p.classe_id,
               p.date_effet_debut as effective_from, p.date_effet_fin as effective_until,
               f.libelle as filiere, c.libelle as classe, count(distinct ue.ec_id) as course_units
        from programme_pedagogique p join filiere f on f.id = p.filiere_id
        join classe c on c.id = p.classe_id left join programme_ue pu on pu.programme_id = p.id
        left join ue_element ue on ue.programme_ue_id = pu.id
        where f.departement_id = ?
        group by p.id, p.code, p.version, p.statut, p.filiere_id, p.classe_id,
                 p.date_effet_debut, p.date_effet_fin, f.libelle, c.libelle
        order by p.statut, p.code
        """;
  }

  private void validateProgramme(ProgrammeCommand input) {
    if (input.filiereId() == null || input.classeId() == null || input.effectiveFrom() == null || input.code() == null || input.code().isBlank() || input.version() == null || input.version().isBlank()) throw badRequest("Code, version, filière, classe et date d'effet sont requis.");
    if (input.effectiveUntil() != null && input.effectiveUntil().isBefore(input.effectiveFrom())) throw badRequest("La date de fin précède la date de début.");
    if (input.code().length() > 40 || input.version().length() > 20) throw badRequest("Code ou version trop long.");
    if (input.status() != null && !List.of("BROUILLON", "INACTIF").contains(input.status().trim().toUpperCase())) throw badRequest("L'activation d'un programme reste indisponible jusqu'à validation institutionnelle de la délégation.");
  }

  private String normalizeStatus(String status) {
    return status == null || status.isBlank() ? "BROUILLON" : status.trim().toUpperCase();
  }

  private void verifyFiliere(UUID departmentId, UUID filiereId) {
    requireExists("select count(*) from filiere where id = ? and departement_id = ? and actif = true", "Filière inactive ou hors du département.", filiereId, departmentId);
  }

  private void requireExists(String sql, String message, Object... arguments) {
    Integer count = jdbc.queryForObject(sql, Integer.class, arguments);
    if (count == null || count == 0) throw badRequest(message);
  }

  private void audit(Authentication authentication, String action, String objectType, UUID objectId, String reason) {
    UUID userId = jdbc.query("select id from utilisateur where login = ?", rs -> rs.next() ? (UUID) rs.getObject(1) : null, authentication.getName());
    jdbc.update("insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif) values (?, ?, ?, ?, ?)", userId, action, objectType, objectId, reason);
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }

  public record ProgrammeCommand(String code, String version, UUID filiereId, UUID classeId, LocalDate effectiveFrom, LocalDate effectiveUntil, String status) {}
  public record AssignmentCommand(UUID teacherId, UUID courseUnitId, String duty, LocalDate validFrom, LocalDate validUntil) {}
}
