package ml.eniabt.si.admin;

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
@RequestMapping("/api/admin/teacher-accounts")
public class TeacherAccountAdminController {
  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;

  public TeacherAccountAdminController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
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
        "linked", jdbc.queryForList("""
            select e.id, e.matricule_enseignant as code, e.nom, e.prenoms,
                   u.login, u.statut as account_status
            from enseignant e
            join utilisateur u on u.enseignant_id = e.id
            where e.statut = 'ACTIF'
            order by e.nom, e.prenoms
            """));
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> create(@RequestBody TeacherAccountInput input, Authentication authentication) {
    if (input == null || input.teacherId() == null) throw badRequest("La fiche enseignant est obligatoire.");
    String login = AccountProvisioningPolicy.login(input.login());
    String email = AccountProvisioningPolicy.email(input.email());
    AccountProvisioningPolicy.initialPassword(input.initialPassword());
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
    if (jdbc.queryForObject(
        "select count(*) from utilisateur where login = ? or lower(email) = lower(?)",
        Integer.class, login, email) > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "L’identifiant ou l’adresse électronique est déjà utilisé.");
    }
    UUID userId = UUID.randomUUID();
    jdbc.update("""
        insert into utilisateur (id, enseignant_id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, ?, ?, 'ACTIF')
        """, userId, input.teacherId(), login, email, passwordEncoder.encode(input.initialPassword()));
    jdbc.update("""
        insert into utilisateur_role (utilisateur_id, role_id, date_debut)
        select ?, id, current_date from role where code = 'ENSEIGNANT'
        """, userId);
    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'TEACHER_ACCOUNT_CREATED', 'utilisateur', ?, ?)
        """, actorId, userId, "Compte enseignant créé pour " + teacher.get("code"));
    return Map.of("id", userId, "login", login, "teacher", teacher, "role", "ENSEIGNANT");
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record TeacherAccountInput(UUID teacherId, String login, String email, String initialPassword) {}
}
