package ml.eniabt.si.admin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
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

/**
 * API d'administration des comptes, rôles, mandats départementaux,
 * réinitialisations sécurisées et consultation du journal d'audit.
 */
@RestController
@RequestMapping("/api/admin/iam")
public class IamAdminController {
  private static final Set<String> ALLOWED_STATUSES =
      Set.of("EN_ATTENTE", "ACTIF", "SUSPENDU", "VERROUILLE", "DESACTIVE");
  private static final SecureRandom SECURE_RANDOM = new SecureRandom();

  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;

  public IamAdminController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
  }

  @GetMapping("/users")
  public Map<String, Object> listUsers(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String role,
      @RequestParam(required = false) UUID departmentId,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    int safeSize = Math.min(Math.max(size, 1), 100);
    int safePage = Math.max(page, 0);
    StringBuilder where = new StringBuilder(" where 1=1 ");
    List<Object> params = new ArrayList<>();

    if (q != null && !q.isBlank()) {
      String like = "%" + q.trim().toLowerCase() + "%";
      where.append("""
           and (lower(u.login) like ?
             or lower(u.email) like ?
             or lower(coalesce(et.nom, ens.nom, '')) like ?
             or lower(coalesce(et.prenoms, ens.prenoms, '')) like ?)
          """);
      params.add(like);
      params.add(like);
      params.add(like);
      params.add(like);
    }
    if (status != null && !status.isBlank()) {
      where.append(" and u.statut = ? ");
      params.add(status.trim().toUpperCase());
    }
    if (role != null && !role.isBlank()) {
      where.append("""
           and exists (
             select 1 from utilisateur_role ur2
             join role r2 on r2.id = ur2.role_id
             where ur2.utilisateur_id = u.id
               and r2.code = ?
               and ur2.date_debut <= current_date
               and (ur2.date_fin is null or ur2.date_fin >= current_date)
           )
          """);
      params.add(role.trim().toUpperCase());
    }
    if (departmentId != null) {
      where.append("""
           and exists (
             select 1 from responsabilite_departement rd2
             where rd2.utilisateur_id = u.id
               and rd2.departement_id = ?
               and rd2.statut = 'ACTIVE'
           )
          """);
      params.add(departmentId);
    }

    String baseFrom = """
        from utilisateur u
        left join etudiant et on et.id = u.etudiant_id
        left join enseignant ens on ens.id = u.enseignant_id
        """;

    Integer total = jdbc.queryForObject(
        "select count(distinct u.id) " + baseFrom + where, Integer.class, params.toArray());

    List<Object> queryParams = new ArrayList<>(params);
    queryParams.add(safeSize);
    queryParams.add(safePage * safeSize);

    List<Map<String, Object>> items = jdbc.queryForList("""
        select u.id, u.login, u.email, u.statut, u.derniere_connexion,
               u.etudiant_id, u.enseignant_id,
               coalesce(et.nom, ens.nom) as nom,
               coalesce(et.prenoms, ens.prenoms) as prenoms,
               coalesce(et.matricule, ens.matricule_enseignant) as matricule,
               (select string_agg(distinct r.code, ', ' order by r.code)
                from utilisateur_role ur
                join role r on r.id = ur.role_id
                where ur.utilisateur_id = u.id
                  and ur.date_debut <= current_date
                  and (ur.date_fin is null or ur.date_fin >= current_date)) as roles,
               (select string_agg(distinct d.code || ' (' || d.libelle || ')', ', ' order by d.code || ' (' || d.libelle || ')')
                from responsabilite_departement rd
                join departement d on d.id = rd.departement_id
                where rd.utilisateur_id = u.id and rd.statut = 'ACTIVE') as departments
        """ + baseFrom + where + " order by u.login limit ? offset ?", queryParams.toArray());

    return Map.of(
        "items", items,
        "total", total == null ? 0 : total,
        "page", safePage,
        "size", safeSize);
  }

  @GetMapping("/users/{userId}")
  public Map<String, Object> userDetail(@PathVariable UUID userId) {
    var users = jdbc.queryForList("""
        select u.id, u.login, u.email, u.statut, u.derniere_connexion,
               u.etudiant_id, u.enseignant_id,
               coalesce(et.nom, ens.nom) as nom,
               coalesce(et.prenoms, ens.prenoms) as prenoms,
               coalesce(et.matricule, ens.matricule_enseignant) as matricule,
               case
                 when u.etudiant_id is not null then 'ETUDIANT'
                 when u.enseignant_id is not null then 'ENSEIGNANT'
                 else 'COMPTE_SYSTEME'
               end as profil_type
        from utilisateur u
        left join etudiant et on et.id = u.etudiant_id
        left join enseignant ens on ens.id = u.enseignant_id
        where u.id = ?
        """, userId);
    if (users.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte utilisateur introuvable.");
    }

    var roles = jdbc.queryForList("""
        select ur.id, r.id as role_id, r.code, r.libelle, ur.date_debut, ur.date_fin,
               (ur.date_debut <= current_date and (ur.date_fin is null or ur.date_fin >= current_date)) as active
        from utilisateur_role ur
        join role r on r.id = ur.role_id
        where ur.utilisateur_id = ?
        order by ur.date_debut desc, r.code
        """, userId);

    var permissions = jdbc.queryForList("""
        select distinct p.code, p.libelle, p.categorie
        from permission p
        join role_permission rp on rp.permission_id = p.id
        join utilisateur_role ur on ur.role_id = rp.role_id
        where ur.utilisateur_id = ?
          and ur.date_debut <= current_date
          and (ur.date_fin is null or ur.date_fin >= current_date)
        order by p.categorie, p.code
        """, userId);

    var responsibilities = jdbc.queryForList("""
        select rd.id, rd.departement_id, d.code as department_code, d.libelle as department_label,
               rd.date_debut, rd.date_fin, rd.reference_nomination, rd.statut
        from responsabilite_departement rd
        join departement d on d.id = rd.departement_id
        where rd.utilisateur_id = ?
        order by rd.date_debut desc
        """, userId);

    var auditHistory = jdbc.queryForList("""
        select j.id, j.action, j.objet_type, j.objet_id, j.date_action, j.motif, actor.login as actor_login
        from journal_audit j
        left join utilisateur actor on actor.id = j.utilisateur_id
        where j.objet_id = ? or j.utilisateur_id = ?
        order by j.date_action desc
        limit 25
        """, userId, userId);

    return Map.of(
        "user", users.getFirst(),
        "roles", roles,
        "permissions", permissions,
        "responsibilities", responsibilities,
        "auditHistory", auditHistory);
  }

  @GetMapping("/roles")
  public List<Map<String, Object>> rolesCatalog() {
    var roles = jdbc.queryForList("select id, code, libelle, description from role order by code");
    return roles.stream().map(role -> {
      UUID roleId = (UUID) role.get("id");
      var perms = jdbc.queryForList("""
          select p.code, p.libelle, p.categorie
          from permission p
          join role_permission rp on rp.permission_id = p.id
          where rp.role_id = ?
          order by p.categorie, p.code
          """, roleId);
      return Map.<String, Object>of(
          "id", roleId,
          "code", role.get("code"),
          "libelle", role.get("libelle"),
          "description", role.get("description") == null ? "" : role.get("description"),
          "permissions", perms);
    }).toList();
  }

  @PostMapping("/users")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createUser(@RequestBody CreateUserInput input, Authentication authentication) {
    if (input == null || input.roleCode() == null || input.roleCode().isBlank()) {
      throw badRequest("Le rôle initial est obligatoire.");
    }
    String login = AccountProvisioningPolicy.login(input.login());
    String email = AccountProvisioningPolicy.email(input.email());
    validateStrongPassword(input.initialPassword());

    String roleCode = input.roleCode().trim().toUpperCase();
    UUID roleId = jdbc.query(
        "select id from role where code = ?",
        rs -> rs.next() ? (UUID) rs.getObject(1) : null,
        roleCode);
    if (roleId == null) {
      throw badRequest("Rôle inconnu : " + roleCode);
    }
    if (jdbc.queryForObject(
        "select count(*) from utilisateur where login = ? or email = ?",
        Integer.class, login, email) > 0) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "L’identifiant ou l’adresse électronique est déjà utilisé.");
    }

    UUID userId = UUID.randomUUID();
    jdbc.update("""
        insert into utilisateur (id, login, email, mot_de_passe_hash, statut)
        values (?, ?, ?, ?, 'ACTIF')
        """, userId, login, email, passwordEncoder.encode(input.initialPassword()));
    jdbc.update("""
        insert into utilisateur_role (utilisateur_id, role_id, date_debut)
        values (?, ?, current_date)
        """, userId, roleId);

    UUID actorId = actorId(authentication);
    audit(actorId, "USER_ACCOUNT_CREATED", "utilisateur", userId,
        "Compte créé avec rôle " + roleCode + " pour " + login);
    return Map.of("id", userId, "login", login, "role", roleCode, "statut", "ACTIF");
  }

  @PutMapping("/users/{userId}")
  @Transactional
  public Map<String, Object> updateUser(
      @PathVariable UUID userId,
      @RequestBody UpdateUserInput input,
      Authentication authentication) {
    if (input == null) {
      throw badRequest("Données de mise à jour manquantes.");
    }
    var existing = jdbc.queryForList(
        "select id, login, email, statut from utilisateur where id = ?", userId);
    if (existing.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable.");
    }
    var current = existing.getFirst();
    String currentLogin = (String) current.get("login");
    String nextEmail = input.email() != null && !input.email().isBlank()
        ? AccountProvisioningPolicy.email(input.email())
        : (String) current.get("email");
    String nextStatus = input.statut() != null && !input.statut().isBlank()
        ? input.statut().trim().toUpperCase()
        : (String) current.get("statut");
    if (!ALLOWED_STATUSES.contains(nextStatus)) {
      throw badRequest("Statut de compte non autorisé : " + nextStatus);
    }
    if (currentLogin.equals(authentication.getName()) && !"ACTIF".equals(nextStatus)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Vous ne pouvez pas suspendre ou désactiver votre propre compte administrateur.");
    }
    if (!"ACTIF".equals(nextStatus) && isLastActiveAdmin(userId)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Impossible de désactiver le dernier compte administrateur actif.");
    }
    Integer duplicateEmail = jdbc.queryForObject(
        "select count(*) from utilisateur where email = ? and id <> ?",
        Integer.class, nextEmail, userId);
    if (duplicateEmail != null && duplicateEmail > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette adresse électronique est déjà utilisée.");
    }

    jdbc.update("update utilisateur set email = ?, statut = ? where id = ?", nextEmail, nextStatus, userId);
    audit(actorId(authentication), "USER_ACCOUNT_UPDATED", "utilisateur", userId,
        "Mise à jour administrative : statut=" + nextStatus);
    return Map.of("id", userId, "login", currentLogin, "email", nextEmail, "statut", nextStatus);
  }

  @PostMapping("/users/{userId}/roles")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> grantRole(
      @PathVariable UUID userId,
      @RequestBody GrantRoleInput input,
      Authentication authentication) {
    if (input == null || input.roleCode() == null || input.roleCode().isBlank()) {
      throw badRequest("Le code du rôle est obligatoire.");
    }
    if (jdbc.queryForObject("select count(*) from utilisateur where id = ?", Integer.class, userId) == 0) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte utilisateur introuvable.");
    }
    String roleCode = input.roleCode().trim().toUpperCase();
    UUID roleId = jdbc.query(
        "select id from role where code = ?",
        rs -> rs.next() ? (UUID) rs.getObject(1) : null,
        roleCode);
    if (roleId == null) {
      throw badRequest("Rôle inconnu : " + roleCode);
    }
    LocalDate validFrom = input.validFrom() != null ? input.validFrom() : LocalDate.now();
    if (input.validUntil() != null && input.validUntil().isBefore(validFrom)) {
      throw badRequest("La date de fin précède la date de prise d’effet.");
    }
    Integer existing = jdbc.queryForObject("""
        select count(*) from utilisateur_role
        where utilisateur_id = ? and role_id = ?
          and (date_fin is null or date_fin >= ?)
        """, Integer.class, userId, roleId, validFrom);
    if (existing != null && existing > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce rôle est déjà attribué sur cette période.");
    }

    UUID id = UUID.randomUUID();
    jdbc.update("""
        insert into utilisateur_role (id, utilisateur_id, role_id, date_debut, date_fin)
        values (?, ?, ?, ?, ?)
        """, id, userId, roleId, validFrom, input.validUntil());
    audit(actorId(authentication), "USER_ROLE_GRANTED", "utilisateur", userId,
        "Attribution du rôle " + roleCode);
    return Map.of("id", id, "roleCode", roleCode);
  }

  @DeleteMapping("/users/{userId}/roles/{userRoleId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Transactional
  public void revokeRole(
      @PathVariable UUID userId,
      @PathVariable UUID userRoleId,
      Authentication authentication) {
    var rows = jdbc.queryForList("""
        select ur.id, r.code
        from utilisateur_role ur
        join role r on r.id = ur.role_id
        where ur.id = ? and ur.utilisateur_id = ?
        """, userRoleId, userId);
    if (rows.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attribution de rôle introuvable.");
    }
    String roleCode = (String) rows.getFirst().get("code");
    if ("ADMIN".equals(roleCode) && isLastActiveAdmin(userId)) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Impossible de retirer le dernier rôle ADMIN actif du système.");
    }
    jdbc.update("delete from utilisateur_role where id = ? and utilisateur_id = ?", userRoleId, userId);
    audit(actorId(authentication), "USER_ROLE_REVOKED", "utilisateur", userId,
        "Retrait du rôle " + roleCode);
  }

  @PostMapping("/users/{userId}/responsibilities")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> grantResponsibility(
      @PathVariable UUID userId,
      @RequestBody ResponsibilityInput input,
      Authentication authentication) {
    if (input == null || input.departmentId() == null) {
      throw badRequest("Le département est obligatoire.");
    }
    if (jdbc.queryForObject("select count(*) from utilisateur where id = ?", Integer.class, userId) == 0) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable.");
    }
    LocalDate validFrom = input.validFrom() != null ? input.validFrom() : LocalDate.now();
    if (input.validUntil() != null && input.validUntil().isBefore(validFrom)) {
      throw badRequest("La date de fin précède la date de prise d’effet.");
    }
    String reference = input.appointmentReference() == null ? "" : input.appointmentReference().trim();
    if (reference.isBlank() || reference.length() > 100) {
      throw badRequest("La référence de nomination est obligatoire (100 caractères max).");
    }
    Integer overlap = jdbc.queryForObject("""
        select count(*) from responsabilite_departement
        where departement_id = ? and statut = 'ACTIVE'
          and date_debut <= coalesce(?, DATE 'infinity')
          and coalesce(date_fin, DATE 'infinity') >= ?
        """, Integer.class, input.departmentId(), input.validUntil(), validFrom);
    if (overlap != null && overlap > 0) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Un mandat actif recouvre déjà ce département sur cette période.");
    }

    UUID id = UUID.randomUUID();
    jdbc.update("""
        insert into responsabilite_departement
          (id, utilisateur_id, departement_id, date_debut, date_fin, reference_nomination, statut)
        values (?, ?, ?, ?, ?, ?, 'ACTIVE')
        """, id, userId, input.departmentId(), validFrom, input.validUntil(), reference);
    audit(actorId(authentication), "DEPARTMENT_RESPONSIBILITY_GRANTED", "utilisateur", userId,
        "Nomination départementale " + reference);
    return Map.of("id", id, "statut", "ACTIVE");
  }

  @PutMapping("/users/{userId}/responsibilities/{respId}/close")
  @Transactional
  public Map<String, Object> closeResponsibility(
      @PathVariable UUID userId,
      @PathVariable UUID respId,
      Authentication authentication) {
    int updated = jdbc.update("""
        update responsabilite_departement
        set statut = 'CLOTUREE', date_fin = coalesce(date_fin, current_date)
        where id = ? and utilisateur_id = ? and statut = 'ACTIVE'
        """, respId, userId);
    if (updated == 0) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Mandat actif introuvable.");
    }
    audit(actorId(authentication), "DEPARTMENT_RESPONSIBILITY_CLOSED", "utilisateur", userId,
        "Clôture du mandat départemental " + respId);
    return Map.of("id", respId, "statut", "CLOTUREE");
  }

  @PostMapping("/users/{userId}/password-reset")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> initiatePasswordReset(
      @PathVariable UUID userId, Authentication authentication) {
    var users = jdbc.queryForList(
        "select id, login, statut from utilisateur where id = ?", userId);
    if (users.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Compte introuvable.");
    }
    String login = (String) users.getFirst().get("login");
    UUID actorId = actorId(authentication);

    jdbc.update("""
        update jeton_reinitialisation_mdp
        set revoque = true
        where utilisateur_id = ? and date_utilisation is null and revoque = false
        """, userId);

    byte[] randomBytes = new byte[18];
    SECURE_RANDOM.nextBytes(randomBytes);
    String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    Instant expiresAt = Instant.now().plus(15, ChronoUnit.MINUTES);

    jdbc.update("""
        insert into jeton_reinitialisation_mdp
          (utilisateur_id, jeton_hash, initie_par_id, date_expiration, canal_notification)
        values (?, ?, ?, ?, 'REMISE_LOCALE')
        """, userId, sha256(rawToken), actorId, Timestamp.from(expiresAt));

    jdbc.update("""
        insert into notification (destinataire_id, contenu, canal, statut)
        values (?,
                'Réinitialisation de mot de passe initiée : une procédure de réinitialisation de votre mot de passe a été déclenchée par l''administration. Utilisez le jeton temporaire reçu par votre canal sécurisé. Si vous n''êtes pas à l''origine de cette demande, contactez immédiatement l''administration.',
                'INTERNE', 'NON_LUE')
        """, userId);

    audit(actorId, "PASSWORD_RESET_INITIATED", "utilisateur", userId,
        "Réinitialisation initiée pour " + login + " (canal REMISE_LOCALE)");

    return Map.of(
        "userId", userId,
        "login", login,
        "resetToken", rawToken,
        "expiresAt", expiresAt.toString(),
        "deliveryChannel", "REMISE_LOCALE",
        "externalNotificationSent", false,
        "notice", "Aucun service email ou SMS externe n’est configuré en local : remettez ce jeton temporaire à usage unique (15 min) par un canal sûr.");
  }

  @GetMapping("/audit-logs")
  public Map<String, Object> auditLogs(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) String objetType,
      @RequestParam(required = false) UUID userId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size) {
    int safeSize = Math.min(Math.max(size, 1), 100);
    int safePage = Math.max(page, 0);
    StringBuilder where = new StringBuilder(" where 1=1 ");
    List<Object> params = new ArrayList<>();

    if (q != null && !q.isBlank()) {
      String like = "%" + q.trim().toLowerCase() + "%";
      where.append("""
           and (lower(j.action) like ?
             or lower(coalesce(j.motif, '')) like ?
             or lower(coalesce(u.login, '')) like ?)
          """);
      params.add(like);
      params.add(like);
      params.add(like);
    }
    if (action != null && !action.isBlank()) {
      where.append(" and j.action = ? ");
      params.add(action.trim().toUpperCase());
    }
    if (objetType != null && !objetType.isBlank()) {
      where.append(" and j.objet_type = ? ");
      params.add(objetType.trim().toLowerCase());
    }
    if (userId != null) {
      where.append(" and (j.utilisateur_id = ? or j.objet_id = ?) ");
      params.add(userId);
      params.add(userId);
    }

    String fromClause = " from journal_audit j left join utilisateur u on u.id = j.utilisateur_id ";
    Integer total = jdbc.queryForObject(
        "select count(*) " + fromClause + where, Integer.class, params.toArray());

    List<Object> queryParams = new ArrayList<>(params);
    queryParams.add(safeSize);
    queryParams.add(safePage * safeSize);

    List<Map<String, Object>> items = jdbc.queryForList("""
        select j.id, j.utilisateur_id, u.login as actor_login, j.action,
               j.objet_type, j.objet_id, j.date_action, j.motif
        """ + fromClause + where + " order by j.date_action desc limit ? offset ?", queryParams.toArray());

    return Map.of(
        "items", items,
        "total", total == null ? 0 : total,
        "page", safePage,
        "size", safeSize);
  }

  private boolean isLastActiveAdmin(UUID targetUserId) {
    Integer otherAdmins = jdbc.queryForObject("""
        select count(distinct u.id)
        from utilisateur u
        join utilisateur_role ur on ur.utilisateur_id = u.id
        join role r on r.id = ur.role_id
        where r.code = 'ADMIN'
          and u.statut = 'ACTIF'
          and u.id <> ?
          and ur.date_debut <= current_date
          and (ur.date_fin is null or ur.date_fin >= current_date)
        """, Integer.class, targetUserId);
    return otherAdmins == null || otherAdmins == 0;
  }

  private void validateStrongPassword(String password) {
    AccountProvisioningPolicy.initialPassword(password);
    if (!password.chars().anyMatch(Character::isUpperCase)
        || !password.chars().anyMatch(Character::isLowerCase)
        || !password.chars().anyMatch(ch -> Character.isDigit(ch) || !Character.isLetterOrDigit(ch))) {
      throw badRequest(
          "Le mot de passe doit inclure majuscule, minuscule et chiffre ou symbole.");
    }
  }

  private UUID actorId(Authentication authentication) {
    return jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
  }

  private void audit(UUID actorId, String action, String objectType, UUID objectId, String motif) {
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, ?, ?, ?, ?)
        """, actorId, action, objectType, objectId, motif);
  }

  private String sha256(String raw) {
    try {
      return HexFormat.of().formatHex(
          MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record CreateUserInput(String login, String email, String initialPassword, String roleCode) {}
  public record UpdateUserInput(String email, String statut) {}
  public record GrantRoleInput(String roleCode, LocalDate validFrom, LocalDate validUntil) {}
  public record ResponsibilityInput(
      UUID departmentId, LocalDate validFrom, LocalDate validUntil, String appointmentReference) {}
}
