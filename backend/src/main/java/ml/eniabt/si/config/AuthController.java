package ml.eniabt.si.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;

  public AuthController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
  }

  @GetMapping("/me")
  public Map<String, Object> me(Authentication authentication) {
    if (authentication == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentification requise.");
    }
    var users = jdbc.queryForList("""
        select u.id, u.login, u.email, u.statut, u.derniere_connexion,
               u.etudiant_id, u.enseignant_id,
               coalesce(et.nom, ens.nom) as nom,
               coalesce(et.prenoms, ens.prenoms) as prenoms
        from utilisateur u
        left join etudiant et on et.id = u.etudiant_id
        left join enseignant ens on ens.id = u.enseignant_id
        where u.login = ?
        """, authentication.getName());
    if (users.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Compte introuvable.");
    }
    var user = users.getFirst();
    UUID userId = (UUID) user.get("id");
    List<String> roles = jdbc.queryForList("""
        select r.code
        from role r
        join utilisateur_role ur on ur.role_id = r.id
        where ur.utilisateur_id = ?
          and ur.date_debut <= current_date
          and (ur.date_fin is null or ur.date_fin >= current_date)
        order by r.code
        """, String.class, userId);
    List<String> permissions = jdbc.queryForList("""
        select distinct p.code
        from permission p
        join role_permission rp on rp.permission_id = p.id
        join utilisateur_role ur on ur.role_id = rp.role_id
        where ur.utilisateur_id = ?
          and ur.date_debut <= current_date
          and (ur.date_fin is null or ur.date_fin >= current_date)
        order by p.code
        """, String.class, userId);
    List<Map<String, Object>> departments = jdbc.queryForList("""
        select rd.id, rd.departement_id, d.code, d.libelle, rd.date_debut, rd.date_fin, rd.reference_nomination
        from responsabilite_departement rd
        join departement d on d.id = rd.departement_id
        where rd.utilisateur_id = ?
          and rd.statut = 'ACTIVE'
          and rd.date_debut <= current_date
          and (rd.date_fin is null or rd.date_fin >= current_date)
        order by d.libelle
        """, userId);

    return Map.of(
        "id", userId,
        "login", user.get("login"),
        "email", user.get("email"),
        "statut", user.get("statut"),
        "nom", user.get("nom") == null ? "" : user.get("nom"),
        "prenoms", user.get("prenoms") == null ? "" : user.get("prenoms"),
        "roles", roles,
        "permissions", permissions,
        "departments", departments);
  }

  @PostMapping("/password-reset/confirm")
  @Transactional
  public Map<String, Object> confirmPasswordReset(@RequestBody ResetConfirmInput input) {
    if (input == null || input.token() == null || input.token().isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le jeton de réinitialisation est obligatoire.");
    }
    String newPassword = input.newPassword() == null ? "" : input.newPassword();
    if (newPassword.length() < 12 || newPassword.getBytes(StandardCharsets.UTF_8).length > 72
        || !newPassword.chars().anyMatch(Character::isUpperCase)
        || !newPassword.chars().anyMatch(Character::isLowerCase)
        || !newPassword.chars().anyMatch(ch -> Character.isDigit(ch) || !Character.isLetterOrDigit(ch))) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Le nouveau mot de passe doit comporter 12 à 72 caractères avec majuscule, minuscule et chiffre ou symbole.");
    }

    String tokenHash = sha256(input.token().trim());
    var rows = jdbc.queryForList("""
        select j.id, j.utilisateur_id, j.date_expiration, j.date_utilisation, j.revoque,
               u.login, u.statut
        from jeton_reinitialisation_mdp j
        join utilisateur u on u.id = j.utilisateur_id
        where j.jeton_hash = ?
        for update
        """, tokenHash);
    if (rows.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Jeton de réinitialisation invalide.");
    }
    var row = rows.getFirst();
    if (Boolean.TRUE.equals(row.get("revoque")) || row.get("date_utilisation") != null) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce jeton a déjà été utilisé ou révoqué.");
    }
    Instant expiresAt = ((Timestamp) row.get("date_expiration")).toInstant();
    if (Instant.now().isAfter(expiresAt)) {
      throw new ResponseStatusException(HttpStatus.GONE, "Ce jeton de réinitialisation a expiré.");
    }

    UUID tokenId = (UUID) row.get("id");
    UUID userId = (UUID) row.get("utilisateur_id");
    jdbc.update(
        "update utilisateur set mot_de_passe_hash = ? where id = ?",
        passwordEncoder.encode(newPassword), userId);
    jdbc.update(
        "update jeton_reinitialisation_mdp set date_utilisation = now() where id = ?",
        tokenId);
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'PASSWORD_RESET_COMPLETED', 'utilisateur', ?,
                'Mot de passe renouvelé via jeton temporaire à usage unique')
        """, userId, userId);

    return Map.of(
        "status", "PASSWORD_UPDATED",
        "login", row.get("login"));
  }

  private String sha256(String raw) {
    try {
      return HexFormat.of().formatHex(
          MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public record ResetConfirmInput(String token, String newPassword) {}
}
