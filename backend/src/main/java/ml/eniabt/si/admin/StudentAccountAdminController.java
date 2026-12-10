package ml.eniabt.si.admin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/student-accounts")
public class StudentAccountAdminController {
  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;

  public StudentAccountAdminController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
  }

  @GetMapping("/options")
  public List<Map<String, Object>> options() {
    return jdbc.queryForList("""
        select e.id, e.matricule, e.nom, e.prenoms, e.email
        from etudiant e
        left join utilisateur u on u.etudiant_id = e.id
        where e.statut = 'ACTIF' and u.id is null
        order by e.nom, e.prenoms, e.matricule
        """);
  }

  @GetMapping("/linked")
  public List<Map<String, Object>> linkedAccounts() {
    return jdbc.queryForList("""
        select e.id, e.matricule, e.nom, e.prenoms, u.login
        from etudiant e
        join utilisateur u on u.etudiant_id = e.id
        where e.statut = 'ACTIF' and u.statut = 'ACTIF'
        order by e.nom, e.prenoms, e.matricule
        """);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> create(@RequestBody StudentAccountInput input, Authentication authentication) {
    if (input == null || input.studentId() == null) throw badRequest("Le dossier étudiant est obligatoire.");
    String login = AccountProvisioningPolicy.login(input.login());
    String email = AccountProvisioningPolicy.email(input.email());
    AccountProvisioningPolicy.initialPassword(input.initialPassword());

    Map<String, Object> student = jdbc.query("""
        select id, matricule, nom, prenoms from etudiant
        where id = ? and statut = 'ACTIF'
        """, rs -> rs.next() ? Map.of(
            "id", (UUID) rs.getObject("id"),
            "matricule", rs.getString("matricule"),
            "nom", rs.getString("nom"),
            "prenoms", rs.getString("prenoms")) : null, input.studentId());
    if (student == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Dossier étudiant actif introuvable.");
    if (jdbc.queryForObject("select count(*) from utilisateur where etudiant_id = ?", Integer.class, input.studentId()) > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce dossier étudiant possède déjà un compte.");
    }
    if (jdbc.queryForObject("select count(*) from utilisateur where login = ? or email = ?", Integer.class, login, email) > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "L’identifiant ou l’adresse électronique est déjà utilisé.");
    }

    UUID userId = UUID.randomUUID();
    UUID actorId = jdbc.queryForObject("select id from utilisateur where login = ?", UUID.class, authentication.getName());
    UUID studentRoleId = jdbc.queryForObject("select id from role where code = 'ETUDIANT'", UUID.class);
    jdbc.update("""
        insert into utilisateur (id, etudiant_id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, ?, ?, 'ACTIF')
        """, userId, input.studentId(), login, email, passwordEncoder.encode(input.initialPassword()));
    jdbc.update("""
        insert into utilisateur_role (utilisateur_id, role_id, date_debut)
        values (?, ?, current_date)
        """, userId, studentRoleId);
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'STUDENT_ACCOUNT_CREATED', 'utilisateur', ?, ?)
        """, actorId, userId, "Compte étudiant créé pour " + student.get("matricule"));
    return Map.of("id", userId, "login", login, "student", student, "role", "ETUDIANT");
  }

  @PutMapping("/{studentId}/password")
  @Transactional
  public Map<String, String> resetPassword(
      @PathVariable UUID studentId,
      @RequestBody StudentPasswordResetInput input,
      Authentication authentication) {
    if (input == null) throw badRequest("Un nouveau mot de passe est requis.");
    AccountProvisioningPolicy.initialPassword(input.initialPassword());
    UUID actorId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    UUID accountId = jdbc.query("""
        select u.id from utilisateur u
        join etudiant e on e.id = u.etudiant_id
        where e.id = ? and e.statut = 'ACTIF' and u.statut = 'ACTIF'
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, studentId);
    if (accountId == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte étudiant actif introuvable.");
    }

    jdbc.update("update utilisateur set mot_de_passe_hash = ? where id = ?",
        passwordEncoder.encode(input.initialPassword()), accountId);
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'STUDENT_PASSWORD_RESET', 'utilisateur', ?, 'Mot de passe étudiant réinitialisé par un administrateur')
        """, actorId, accountId);
    return Map.of("status", "updated");
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record StudentAccountInput(UUID studentId, String login, String email, String initialPassword) {}
  public record StudentPasswordResetInput(String initialPassword) {}
}
