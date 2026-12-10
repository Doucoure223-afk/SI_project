package ml.eniabt.si.student;

import java.util.List;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/etudiants/me")
public class StudentPortalController {
  private final JdbcTemplate jdbc;

  public StudentPortalController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping("/demandes/references")
  public Map<String, Object> references(Authentication authentication) {
    studentId(authentication);
    return Map.of(
        "requestTypes", jdbc.queryForList("""
            select id, code, libelle as label
            from type_demande where actif = true order by libelle
            """),
        "departments", jdbc.queryForList("""
            select id, code, libelle as label
            from departement where actif = true order by libelle
            """),
        "academicYears", jdbc.queryForList("""
            select id, libelle as label
            from annee_academique where statut = 'OUVERTE' order by date_debut desc
            """));
  }

  @GetMapping("/demandes")
  public List<Map<String, Object>> list(Authentication authentication) {
    UUID studentId = studentId(authentication);
    return jdbc.queryForList("""
        select d.id, d.reference_unique as reference, d.objet as subject, d.description,
               d.date_creation as "createdAt", d.priorite as priority,
               d.statut_courant as status, td.libelle as type,
               dep.libelle as department
        from demande_etudiant d
        join type_demande td on td.id = d.type_demande_id
        left join departement dep on dep.id = d.departement_id
        where d.etudiant_id = ?
        order by d.date_creation desc
        """, studentId);
  }

  @GetMapping("/annonces")
  public List<Map<String, Object>> announcements(Authentication authentication) {
    UUID id = studentId(authentication);
    return jdbc.queryForList("""
        select distinct a.id, a.titre, a.contenu, a.date_publication, a.date_fin,
               d.libelle as departement
        from annonce a
        left join departement d on d.id = a.departement_id
        where a.statut = 'PUBLIEE' and a.date_debut <= now()
          and (a.date_fin is null or a.date_fin > now())
          and (a.departement_id is null or exists (
            select 1 from inscription_pedagogique ip
            join programme_pedagogique p on p.id = ip.programme_id
            join promotion pr on pr.id = ip.promotion_id
            join filiere f on f.id = p.filiere_id
            where ip.etudiant_id = ? and ip.statut = 'VALIDEE'
              and p.statut = 'ACTIF'
              and pr.statut = 'ACTIVE'
              and f.departement_id = a.departement_id
          ))
        order by a.date_publication desc
        """, id);
  }

  @GetMapping("/emploi-du-temps")
  public List<Map<String, Object>> timetable(
      @RequestParam(required = false) LocalDate from,
      @RequestParam(required = false) LocalDate until,
      Authentication authentication) {
    UUID id = studentId(authentication);
    LocalDate starts = from == null ? LocalDate.now() : from;
    LocalDate ends = until == null ? LocalDate.now().plusMonths(3) : until;
    if (ends.isBefore(starts) || ends.isAfter(starts.plusMonths(6))) {
      throw badRequest("La période demandée doit être cohérente et ne pas dépasser six mois.");
    }
    return jdbc.queryForList("""
        select distinct s.id, s.date_seance, s.type_seance, s.statut,
               c.heure_debut, c.heure_fin, ec.code_ec, ec.intitule as cours,
               p.code as promotion_code, p.libelle as promotion,
               sa.code_salle, sa.nom as salle, d.libelle as departement
        from inscription_pedagogique ip
        join promotion p on p.id = ip.promotion_id
        join programme_pedagogique pp on pp.id = ip.programme_id
        join filiere f on f.id = pp.filiere_id
        join departement d on d.id = f.departement_id
        join seance_cours s on s.promotion_id = p.id
        join creneau_horaire c on c.id = s.creneau_id
        join element_constitutif ec on ec.id = s.element_constitutif_id
        join salle sa on sa.id = s.salle_id
        where ip.etudiant_id = ? and ip.statut = 'VALIDEE'
          and p.statut = 'ACTIVE' and pp.statut = 'ACTIF'
          and s.date_seance between ? and ?
          and upper(s.statut) in ('CONFIRMEE', 'PUBLIEE')
        order by s.date_seance, c.heure_debut, ec.code_ec
        """, id, starts, ends);
  }

  @GetMapping("/notifications")
  public List<Map<String, Object>> notifications(Authentication authentication) {
    UUID userId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    studentId(authentication);
    return jdbc.queryForList("""
        select n.id, n.annonce_id, n.demande_id, n.contenu, n.date_creation,
               n.date_lecture, n.statut, a.titre as titre_annonce
        from notification n
        left join annonce a on a.id = n.annonce_id
        where n.destinataire_id = ? and n.canal = 'PORTAIL'
        order by n.date_creation desc
        limit 100
        """, userId);
  }

  @PutMapping("/notifications/{notificationId}/lecture")
  public Map<String, Object> markNotificationRead(
      @PathVariable UUID notificationId, Authentication authentication) {
    UUID userId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    studentId(authentication);
    int updated = jdbc.update("""
        update notification set statut = 'LUE', date_lecture = now()
        where id = ? and destinataire_id = ? and canal = 'PORTAIL'
        """, notificationId, userId);
    if (updated != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable.");
    return Map.of("id", notificationId, "status", "LUE");
  }

  @PostMapping("/demandes")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> create(@RequestBody StudentRequest input, Authentication authentication) {
    UUID studentId = studentId(authentication);
    if (input == null || input.typeId() == null || input.departmentId() == null || input.academicYearId() == null) {
      throw badRequest("Le type de demande, le département et l’année académique sont obligatoires.");
    }
    String subject = input.subject() == null ? "" : input.subject().trim();
    if (subject.isBlank() || subject.length() > 200) throw badRequest("L’objet doit comporter entre 1 et 200 caractères.");
    String description = input.description() == null ? "" : input.description().trim();
    if (description.length() > 5000) throw badRequest("La description ne peut pas dépasser 5 000 caractères.");
    if (jdbc.queryForObject("select count(*) from type_demande where id = ? and actif = true", Integer.class, input.typeId()) == 0) {
      throw badRequest("Le type de demande sélectionné est indisponible.");
    }
    if (jdbc.queryForObject("select count(*) from departement where id = ? and actif = true", Integer.class, input.departmentId()) == 0) {
      throw badRequest("Le département sélectionné est indisponible.");
    }
    if (jdbc.queryForObject("select count(*) from annee_academique where id = ? and statut = 'OUVERTE'", Integer.class, input.academicYearId()) == 0) {
      throw badRequest("L’année académique sélectionnée n’est pas ouverte.");
    }

    UUID requestId = UUID.randomUUID();
    String reference = "DEM-" + requestId.toString().toUpperCase();
    UUID actorId = jdbc.queryForObject("select id from utilisateur where login = ?", UUID.class, authentication.getName());
    jdbc.update("""
        insert into demande_etudiant
          (id, reference_unique, etudiant_id, type_demande_id, objet, description, canal, priorite,
           statut_courant, departement_id, annee_academique_id)
        values (?, ?, ?, ?, ?, ?, 'PORTAIL', 'NORMALE', 'SOUMISE', ?, ?)
        """, requestId, reference, studentId, input.typeId(), subject, description,
        input.departmentId(), input.academicYearId());
    jdbc.update("""
        insert into historique_statut_demande
          (demande_id, nouveau_statut, auteur_id, motif)
        values (?, 'SOUMISE', ?, 'Création depuis le portail étudiant')
        """, requestId, actorId);
    return Map.of("id", requestId, "reference", reference, "status", "SOUMISE");
  }

  private UUID studentId(Authentication authentication) {
    UUID id = jdbc.query("""
        select u.etudiant_id from utilisateur u
        join etudiant e on e.id = u.etudiant_id
        where u.login = ? and u.statut = 'ACTIF' and e.statut = 'ACTIF'
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, authentication.getName());
    if (id == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Aucun dossier étudiant actif n’est lié à ce compte.");
    return id;
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  public record StudentRequest(UUID typeId, String subject, String description,
                               UUID departmentId, UUID academicYearId) {}
}
