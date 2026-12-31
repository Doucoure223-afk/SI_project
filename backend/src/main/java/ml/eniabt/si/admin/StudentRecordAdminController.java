package ml.eniabt.si.admin;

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/students")
public class StudentRecordAdminController {
  private static final SecureRandom RANDOM = new SecureRandom();
  private final JdbcTemplate jdbc;

  public StudentRecordAdminController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping
  public List<Map<String, Object>> list(@RequestParam(required = false) String q) {
    String pattern = q == null || q.isBlank() ? "%" : "%" + q.trim().toLowerCase() + "%";
    return jdbc.queryForList("""
        select e.id, e.matricule, e.nom, e.prenoms, e.date_naissance, e.email, e.telephone, e.statut,
               u.id as account_id, u.login as account_login, u.statut as account_statut,
               u.derniere_connexion as account_last_login,
               enrollment.numero_inscription, enrollment.date_inscription, enrollment.enrollment_status,
               enrollment.academic_year, enrollment.department_code, enrollment.department,
               enrollment.filiere, enrollment.programme_code, enrollment.programme_version,
               enrollment.class_label, enrollment.class_level
        from etudiant e
        left join utilisateur u on u.etudiant_id = e.id
        left join lateral (
          select ip.numero_inscription, ip.date_inscription, ip.statut as enrollment_status,
                 ay.libelle as academic_year, d.code as department_code, d.libelle as department,
                 f.libelle as filiere, pp.code as programme_code, pp.version as programme_version,
                 c.libelle as class_label, c.niveau as class_level
          from inscription_pedagogique ip
          join promotion pr on pr.id = ip.promotion_id
          join annee_academique ay on ay.id = pr.annee_id
          join classe c on c.id = pr.classe_id
          join programme_pedagogique pp on pp.id = ip.programme_id
          join filiere f on f.id = pp.filiere_id
          join departement d on d.id = f.departement_id
          where ip.etudiant_id = e.id
          order by case when ip.statut = 'VALIDEE' then 0 else 1 end,
                   ay.date_debut desc, ip.date_inscription desc
          limit 1
        ) enrollment on true
        where lower(e.matricule) like ?
           or lower(e.nom) like ?
           or lower(e.prenoms) like ?
           or lower(coalesce(e.email, '')) like ?
           or lower(coalesce(e.telephone, '')) like ?
        order by e.nom, e.prenoms, e.matricule
        limit 100
        """, pattern, pattern, pattern, pattern, pattern);
  }

  @GetMapping("/duplicates")
  public List<Map<String, Object>> duplicates(
      @RequestParam(required = false) String matricule,
      @RequestParam(required = false) String nom,
      @RequestParam(required = false) String prenoms,
      @RequestParam(required = false) String email) {
    String mat = matricule == null ? "" : matricule.trim().toLowerCase();
    String last = nom == null ? "" : nom.trim().toLowerCase();
    String first = prenoms == null ? "" : prenoms.trim().toLowerCase();
    String mail = email == null ? "" : email.trim().toLowerCase();
    if (mat.isEmpty() && last.isEmpty() && mail.isEmpty()) {
      return List.of();
    }
    return jdbc.queryForList("""
        select e.id, e.matricule, e.nom, e.prenoms, e.date_naissance, e.email, e.statut,
               u.login as account_login
        from etudiant e
        left join utilisateur u on u.etudiant_id = e.id
        where (? <> '' and lower(e.matricule) = ?)
           or (? <> '' and lower(coalesce(e.email, '')) = ?)
           or (? <> '' and lower(e.nom) = ? and (? = '' or lower(e.prenoms) = ?))
        order by e.nom, e.prenoms
        limit 10
        """, mat, mat, mail, mail, last, last, first, first);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> create(@RequestBody StudentRecordInput input, Authentication authentication) {
    if (input == null) throw badRequest("Les informations du dossier étudiant sont requises.");
    String nom = input.nom() == null ? "" : input.nom().trim();
    String prenoms = input.prenoms() == null ? "" : input.prenoms().trim();
    if (nom.length() < 2 || nom.length() > 100) {
      throw badRequest("Le nom doit comporter entre 2 et 100 caractères.");
    }
    if (prenoms.length() < 2 || prenoms.length() > 150) {
      throw badRequest("Les prénoms doivent comporter entre 2 et 150 caractères.");
    }
    if (input.dateNaissance() != null
        && (!input.dateNaissance().isBefore(LocalDate.now()) || input.dateNaissance().getYear() < 1900)) {
      throw badRequest("La date de naissance doit être antérieure à aujourd’hui et postérieure à 1900.");
    }
    String email = input.email() == null || input.email().isBlank()
        ? null : AccountProvisioningPolicy.email(input.email());
    String telephone = input.telephone() == null || input.telephone().isBlank()
        ? null : input.telephone().trim();
    if (telephone != null) {
      String digits = telephone.replaceAll("\\D", "");
      if (digits.length() < 8 || digits.length() > 15 || telephone.length() > 40) {
        throw badRequest("Le numéro de téléphone doit comporter entre 8 et 15 chiffres.");
      }
    }

    String matricule = input.matricule() == null || input.matricule().isBlank()
        ? generateMatricule()
        : input.matricule().trim().toUpperCase();
    if (matricule.length() > 50) {
      throw badRequest("Le matricule ne peut pas dépasser 50 caractères.");
    }

    if (jdbc.queryForObject("select count(*) from etudiant where lower(matricule) = lower(?)", Integer.class, matricule) > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Un dossier étudiant utilise déjà le matricule " + matricule + ".");
    }
    if (email != null && jdbc.queryForObject("select count(*) from etudiant where lower(email) = lower(?)", Integer.class, email) > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Un dossier étudiant utilise déjà cette adresse électronique.");
    }

    UUID id = UUID.randomUUID();
    UUID actorId = jdbc.queryForObject("select id from utilisateur where login = ?", UUID.class, authentication.getName());
    jdbc.update("""
        insert into etudiant (id, matricule, nom, prenoms, date_naissance, email, telephone, statut)
        values (?, ?, ?, ?, ?, ?, ?, 'ACTIF')
        """, id, matricule, nom, prenoms, input.dateNaissance(), email, telephone);
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'ADMIN_STUDENT_RECORD_CREATED', 'etudiant', ?, ?)
        """, actorId, id, "Dossier étudiant créé : " + matricule + " (" + nom + " " + prenoms + ")");

    return Map.of(
        "id", id,
        "matricule", matricule,
        "nom", nom,
        "prenoms", prenoms,
        "statut", "ACTIF");
  }

  private String generateMatricule() {
    String year = String.valueOf(LocalDate.now().getYear());
    for (int i = 0; i < 10; i++) {
      String candidate = "ENI-" + year + "-" + String.format("%06d", RANDOM.nextInt(1_000_000));
      Integer count = jdbc.queryForObject("select count(*) from etudiant where matricule = ?", Integer.class, candidate);
      if (count == null || count == 0) return candidate;
    }
    return "ENI-" + year + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record StudentRecordInput(
      String matricule,
      String nom,
      String prenoms,
      LocalDate dateNaissance,
      String email,
      String telephone) {}
}
