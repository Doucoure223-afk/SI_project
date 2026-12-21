package ml.eniabt.si.admin;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/department-head-accounts")
public class DepartmentHeadAccountAdminController {
  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;

  public DepartmentHeadAccountAdminController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
  }

  @GetMapping("/options")
  public Map<String, Object> options() {
    return Map.of(
        "teachers", jdbc.queryForList("""
            select e.id, e.matricule_enseignant as code, e.nom, e.prenoms, e.email
            from enseignant e
            left join utilisateur u on u.enseignant_id = e.id
            where e.statut = 'ACTIF' and u.id is null
            order by e.nom, e.prenoms
            """),
        "departments", jdbc.queryForList("""
            select id, code, libelle as label
            from departement where actif = true order by libelle
            """));
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> create(@RequestBody DepartmentHeadAccountInput input, Authentication authentication) {
    if (input == null || input.teacherId() == null || input.departmentId() == null || input.validFrom() == null) {
      throw badRequest("L’enseignant, le département et la date de prise d’effet sont obligatoires.");
    }
    if (input.validUntil() != null && input.validUntil().isBefore(input.validFrom())) {
      throw badRequest("La date de fin précède la date de prise d’effet.");
    }
    String login = AccountProvisioningPolicy.login(input.login());
    String email = AccountProvisioningPolicy.email(input.email());
    AccountProvisioningPolicy.initialPassword(input.initialPassword());
    String appointmentReference = input.appointmentReference() == null ? "" : input.appointmentReference().trim();
    if (appointmentReference.isBlank() || appointmentReference.length() > 100) {
      throw badRequest("La référence de nomination est obligatoire (100 caractères maximum).");
    }

    Map<String, Object> teacher = jdbc.query("""
        select id, matricule_enseignant as code, nom, prenoms
        from enseignant where id = ? and statut = 'ACTIF'
        """, rs -> rs.next() ? Map.of(
            "id", (UUID) rs.getObject("id"),
            "code", rs.getString("code"),
            "nom", rs.getString("nom"),
            "prenoms", rs.getString("prenoms")) : null, input.teacherId());
    if (teacher == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Enseignant actif introuvable.");
    if (jdbc.queryForObject("select count(*) from utilisateur where enseignant_id = ?", Integer.class, input.teacherId()) > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Cet enseignant possède déjà un compte.");
    }
    if (jdbc.queryForObject("select count(*) from utilisateur where login = ? or email = ?", Integer.class, login, email) > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "L’identifiant ou l’adresse électronique est déjà utilisé.");
    }

    Map<String, Object> department = jdbc.query("""
        select id, code, libelle as label
        from departement where id = ? and actif = true
        for update
        """, rs -> rs.next() ? Map.of(
            "id", (UUID) rs.getObject("id"),
            "code", rs.getString("code"),
            "label", rs.getString("label")) : null, input.departmentId());
    if (department == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Département actif introuvable.");
    Integer overlap = jdbc.queryForObject("""
        select count(*) from responsabilite_departement
        where departement_id = ? and statut = 'ACTIVE'
          and date_debut <= coalesce(?, DATE 'infinity')
          and coalesce(date_fin, DATE 'infinity') >= ?
        """, Integer.class, input.departmentId(), input.validUntil(), input.validFrom());
    if (overlap != null && overlap > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Une nomination active ou planifiée recouvre déjà cette période.");
    }

    UUID userId = UUID.randomUUID();
    UUID actorId = jdbc.queryForObject("select id from utilisateur where login = ?", UUID.class, authentication.getName());
    UUID roleId = jdbc.queryForObject(
        "select id from role where code = 'RESPONSABLE_DEPARTEMENT'", UUID.class);
    jdbc.update("""
        insert into utilisateur (id, enseignant_id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, ?, ?, 'ACTIF')
        """, userId, input.teacherId(), login, email, passwordEncoder.encode(input.initialPassword()));
    jdbc.update("""
        insert into utilisateur_role (utilisateur_id, role_id, date_debut, date_fin)
        values (?, ?, ?, ?)
        """, userId, roleId, input.validFrom(), input.validUntil());
    jdbc.update("""
        insert into utilisateur_role (utilisateur_id, role_id, date_debut)
        select ?, id, ? from role where code = 'ENSEIGNANT'
        """, userId, input.validFrom());
    UUID responsibilityId = UUID.randomUUID();
    jdbc.update("""
        insert into responsabilite_departement
          (id, utilisateur_id, departement_id, date_debut, date_fin, reference_nomination, statut)
        values (?, ?, ?, ?, ?, ?, 'ACTIVE')
        """, responsibilityId, userId, input.departmentId(), input.validFrom(),
        input.validUntil(), appointmentReference);
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'DEPARTMENT_HEAD_ACCOUNT_CREATED', 'utilisateur', ?, ?)
        """, actorId, userId, appointmentReference);
    return Map.of(
        "id", userId,
        "login", login,
        "teacher", teacher,
        "department", department,
        "responsibilityId", responsibilityId,
        "status", input.validFrom().isAfter(LocalDate.now()) ? "PLANIFIE" : "ACTIF");
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record DepartmentHeadAccountInput(
      UUID teacherId,
      UUID departmentId,
      String login,
      String email,
      String initialPassword,
      LocalDate validFrom,
      LocalDate validUntil,
      String appointmentReference) {}

  @GetMapping("/mandates")
  public Map<String, Object> mandates() {
    return Map.of(
        "mandates", jdbc.queryForList("""
            select rd.id, rd.departement_id, d.code as department_code, d.libelle as department_label,
                   rd.utilisateur_id, u.login,
                   e.id as teacher_id, e.matricule_enseignant as teacher_code, e.nom, e.prenoms,
                   rd.date_debut, rd.date_fin, rd.reference_nomination, rd.statut
            from responsabilite_departement rd
            join departement d on d.id = rd.departement_id
            join utilisateur u on u.id = rd.utilisateur_id
            left join enseignant e on e.id = u.enseignant_id
            order by case when rd.statut = 'ACTIVE' then 0 else 1 end, d.libelle, rd.date_debut desc
            """),
        "eligibleTeachers", jdbc.queryForList("""
            select e.id, e.matricule_enseignant as code, e.nom, e.prenoms, e.email,
                   u.id as account_id, u.login as account_login, u.statut as account_statut
            from enseignant e
            left join utilisateur u on u.enseignant_id = e.id
            where e.statut = 'ACTIF'
            order by e.nom, e.prenoms
            """));
  }

  @PostMapping("/passation")
  @Transactional
  public Map<String, Object> handover(@RequestBody DepartmentHeadAccountInput input, Authentication authentication) {
    if (input == null || input.teacherId() == null || input.departmentId() == null || input.validFrom() == null) {
      throw badRequest("L’enseignant, le département et la date de prise d’effet sont obligatoires.");
    }
    if (input.validUntil() != null && input.validUntil().isBefore(input.validFrom())) {
      throw badRequest("La date de fin précède la date de prise d’effet.");
    }
    String appointmentReference = input.appointmentReference() == null ? "" : input.appointmentReference().trim();
    if (appointmentReference.isBlank() || appointmentReference.length() > 100) {
      throw badRequest("La référence de nomination est obligatoire (100 caractères maximum).");
    }

    var teacherRows = jdbc.queryForList("""
        select e.id, e.matricule_enseignant as code, e.nom, e.prenoms,
               u.id as account_id, u.login as account_login, u.statut as account_statut
        from enseignant e
        left join utilisateur u on u.enseignant_id = e.id
        where e.id = ? and e.statut = 'ACTIF'
        """, input.teacherId());
    if (teacherRows.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Enseignant actif introuvable.");
    }
    var teacher = teacherRows.getFirst();

    var deptRows = jdbc.queryForList("""
        select id, code, libelle as label
        from departement where id = ? and actif = true
        for update
        """, input.departmentId());
    if (deptRows.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Département actif introuvable.");
    }
    var department = deptRows.getFirst();

    UUID actorId = jdbc.queryForObject("select id from utilisateur where login = ?", UUID.class, authentication.getName());
    UUID roleId = jdbc.queryForObject("select id from role where code = 'RESPONSABLE_DEPARTEMENT'", UUID.class);

    UUID userId = (UUID) teacher.get("account_id");
    String login = (String) teacher.get("account_login");
    if (userId == null) {
      login = AccountProvisioningPolicy.login(input.login());
      String email = AccountProvisioningPolicy.email(input.email());
      AccountProvisioningPolicy.initialPassword(input.initialPassword());
      if (jdbc.queryForObject("select count(*) from utilisateur where login = ? or email = ?", Integer.class, login, email) > 0) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "L’identifiant ou l’adresse électronique est déjà utilisé.");
      }
      userId = UUID.randomUUID();
      jdbc.update("""
          insert into utilisateur (id, enseignant_id, login, email, mot_de_passe_hash, statut)
          values (?, ?, ?, ?, ?, 'ACTIF')
          """, userId, input.teacherId(), login, email, passwordEncoder.encode(input.initialPassword()));
      jdbc.update("""
          insert into utilisateur_role (utilisateur_id, role_id, date_debut)
          select ?, id, ? from role where code = 'ENSEIGNANT'
          """, userId, input.validFrom());
    } else if (!"ACTIF".equals(teacher.get("account_statut"))) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Le compte enseignant existant est désactivé.");
    }

    Integer hasRole = jdbc.queryForObject("""
        select count(*) from utilisateur_role
        where utilisateur_id = ? and role_id = ?
          and date_debut <= ? and (date_fin is null or date_fin >= ?)
        """, Integer.class, userId, roleId, input.validFrom(), input.validFrom());
    if (hasRole == null || hasRole == 0) {
      jdbc.update("""
          insert into utilisateur_role (utilisateur_id, role_id, date_debut, date_fin)
          values (?, ?, ?, ?)
          """, userId, roleId, input.validFrom(), input.validUntil());
    }

    LocalDate previousCloseDate = input.validFrom().minusDays(1);
    int closedCount = jdbc.update("""
        update responsabilite_departement
        set statut = 'CLOTUREE',
            date_fin = case when date_debut <= ? then ? else date_debut end
        where departement_id = ? and statut = 'ACTIVE'
        """, previousCloseDate, previousCloseDate, input.departmentId());

    UUID responsibilityId = UUID.randomUUID();
    jdbc.update("""
        insert into responsabilite_departement
          (id, utilisateur_id, departement_id, date_debut, date_fin, reference_nomination, statut)
        values (?, ?, ?, ?, ?, ?, 'ACTIVE')
        """, responsibilityId, userId, input.departmentId(), input.validFrom(),
        input.validUntil(), appointmentReference);

    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'DEPARTMENT_HEAD_HANDOVER', 'responsabilite_departement', ?, ?)
        """, actorId, responsibilityId,
        "Passation " + department.get("code") + " -> " + login + " (" + appointmentReference + ", clôtures: " + closedCount + ")");

    return Map.of(
        "responsibilityId", responsibilityId,
        "userId", userId,
        "login", login,
        "department", department,
        "closedPreviousMandates", closedCount,
        "status", "ACTIVE");
  }
}
