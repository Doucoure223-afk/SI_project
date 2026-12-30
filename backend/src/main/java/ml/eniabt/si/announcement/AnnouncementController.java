package ml.eniabt.si.announcement;

import java.sql.Timestamp;
import java.time.Instant;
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
import ml.eniabt.si.department.DepartmentAccessGuard;

@RestController
@RequestMapping("/api")
public class AnnouncementController {
  private final JdbcTemplate jdbc;
  private final DepartmentAccessGuard departmentAccess;

  public AnnouncementController(JdbcTemplate jdbc, DepartmentAccessGuard departmentAccess) {
    this.jdbc = jdbc;
    this.departmentAccess = departmentAccess;
  }

  @GetMapping("/admin/annonces")
  public List<Map<String, Object>> administrationAnnouncements() {
    return jdbc.queryForList("""
        select a.id, a.departement_id, d.libelle as departement, a.titre, a.contenu,
               a.statut, a.date_creation, a.date_publication, a.date_debut, a.date_fin
        from annonce a left join departement d on d.id = a.departement_id
        where a.departement_id is null and a.archive_le is null
        order by a.date_creation desc
        """);
  }

  @PostMapping("/admin/annonces")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createInstitutionAnnouncement(
      @RequestBody AnnouncementCommand input, Authentication authentication) {
    requireAdministrator(authentication);
    return create(null, input, authentication);
  }

  @PutMapping("/admin/annonces/{announcementId}/publication")
  @Transactional
  public Map<String, Object> publishInstitutionAnnouncement(
      @PathVariable UUID announcementId,
      @RequestBody(required = false) PublicationCommand input,
      Authentication authentication) {
    requireAdministrator(authentication);
    return publish(null, announcementId, input, authentication);
  }

  @PutMapping("/admin/annonces/{announcementId}/cloture")
  @Transactional
  public Map<String, Object> closeInstitutionAnnouncement(
      @PathVariable UUID announcementId, Authentication authentication) {
    requireAdministrator(authentication);
    return close(null, announcementId, authentication);
  }

  @PutMapping("/admin/annonces/{announcementId}/archivage")
  @Transactional
  public Map<String, Object> archiveInstitutionAnnouncement(
      @PathVariable UUID announcementId, Authentication authentication) {
    requireAdministrator(authentication);
    return archive(null, announcementId, authentication);
  }

  @PutMapping("/admin/annonces/{announcementId}/restauration")
  @Transactional
  public Map<String, Object> restoreInstitutionAnnouncement(
      @PathVariable UUID announcementId, Authentication authentication) {
    requireAdministrator(authentication);
    return restore(null, announcementId, authentication);
  }

  @GetMapping("/departements/{departmentId}/annonces")
  public List<Map<String, Object>> departmentAnnouncements(
      @PathVariable UUID departmentId, Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    return jdbc.queryForList("""
        select a.id, a.departement_id, d.libelle as departement, a.titre, a.contenu,
               a.statut, a.date_creation, a.date_publication, a.date_debut, a.date_fin
        from annonce a join departement d on d.id = a.departement_id
        where a.departement_id = ? and a.archive_le is null order by a.date_creation desc
        """, departmentId);
  }

  @PostMapping("/departements/{departmentId}/annonces")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createDepartmentAnnouncement(
      @PathVariable UUID departmentId,
      @RequestBody AnnouncementCommand input,
      Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    return create(departmentId, input, authentication);
  }

  @PutMapping("/departements/{departmentId}/annonces/{announcementId}/publication")
  @Transactional
  public Map<String, Object> publishDepartmentAnnouncement(
      @PathVariable UUID departmentId,
      @PathVariable UUID announcementId,
      @RequestBody(required = false) PublicationCommand input,
      Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    return publish(departmentId, announcementId, input, authentication);
  }

  @PutMapping("/departements/{departmentId}/annonces/{announcementId}/cloture")
  @Transactional
  public Map<String, Object> closeDepartmentAnnouncement(
      @PathVariable UUID departmentId,
      @PathVariable UUID announcementId,
      Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    return close(departmentId, announcementId, authentication);
  }

  @PutMapping("/departements/{departmentId}/annonces/{announcementId}/archivage")
  @Transactional
  public Map<String, Object> archiveDepartmentAnnouncement(
      @PathVariable UUID departmentId,
      @PathVariable UUID announcementId,
      Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    return archive(departmentId, announcementId, authentication);
  }

  @PutMapping("/departements/{departmentId}/annonces/{announcementId}/restauration")
  @Transactional
  public Map<String, Object> restoreDepartmentAnnouncement(
      @PathVariable UUID departmentId,
      @PathVariable UUID announcementId,
      Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    return restore(departmentId, announcementId, authentication);
  }

  private Map<String, Object> create(
      UUID departmentId, AnnouncementCommand input, Authentication authentication) {
    if (input == null || input.title() == null || input.title().isBlank()
        || input.title().trim().length() > 180 || input.content() == null
        || input.content().isBlank() || input.content().trim().length() > 10000) {
      throw badRequest("Le titre (180 caractères maximum) et le contenu (10 000 caractères maximum) sont requis.");
    }
    Instant startsAt = input.startsAt() == null ? Instant.now() : input.startsAt();
    if (input.endsAt() != null && !input.endsAt().isAfter(startsAt)) {
      throw badRequest("La fin de publication doit être postérieure au début.");
    }
    UUID id = UUID.randomUUID();
    jdbc.update("""
        insert into annonce (id, departement_id, titre, contenu, statut, date_debut, date_fin)
        values (?, ?, ?, ?, 'BROUILLON', ?, ?)
        """, id, departmentId, input.title().trim(), input.content().trim(),
        Timestamp.from(startsAt), input.endsAt() == null ? null : Timestamp.from(input.endsAt()));
    audit(authentication, "ANNOUNCEMENT_CREATED", id, "Brouillon créé");
    return Map.of("id", id, "status", "BROUILLON");
  }

  private Map<String, Object> publish(
      UUID departmentId, UUID announcementId, PublicationCommand input,
      Authentication authentication) {
    Map<String, Object> announcement = jdbc.query("""
        select id, departement_id, titre, contenu, statut, date_debut, date_fin
        from annonce where id = ? and departement_id is not distinct from ?
        for update
        """, rs -> rs.next() ? Map.of(
            "id", (UUID) rs.getObject("id"),
            "departmentId", rs.getObject("departement_id") == null
                ? "" : rs.getObject("departement_id").toString(),
            "title", rs.getString("titre"),
            "content", rs.getString("contenu"),
            "status", rs.getString("statut"),
            "startsAt", rs.getTimestamp("date_debut").toInstant(),
            "endsAt", rs.getTimestamp("date_fin") == null
                ? Instant.MAX : rs.getTimestamp("date_fin").toInstant()) : null,
        announcementId, departmentId);
    if (announcement == null) throw notFound("Annonce introuvable dans ce périmètre.");
    if (!"BROUILLON".equals(announcement.get("status"))) {
      throw conflict("Seul un brouillon peut être publié.");
    }
    UUID actorId = userId(authentication);
    jdbc.update("""
        update annonce set statut = 'PUBLIEE', publie_par_id = ?, date_publication = now()
        where id = ?
        """, actorId, announcementId);
    Instant endsAt = (Instant) announcement.get("endsAt");
    if (!endsAt.isAfter(Instant.now())) {
      throw conflict("La période de visibilité de cette annonce est déjà terminée.");
    }
    jdbc.update("""
        insert into notification
          (destinataire_id, annonce_id, canal, contenu, statut)
        select u.id, ?, 'PORTAIL', ?, 'NON_LUE'
        from utilisateur u
        join utilisateur_role ur on ur.utilisateur_id = u.id
        join role r on r.id = ur.role_id and r.code = 'ETUDIANT'
        join etudiant e on e.id = u.etudiant_id and e.statut = 'ACTIF'
        join inscription_pedagogique ip on ip.etudiant_id = e.id and ip.statut = 'VALIDEE'
        join programme_pedagogique p on p.id = ip.programme_id and p.statut = 'ACTIF'
        join promotion pr on pr.id = ip.promotion_id and pr.statut = 'ACTIVE'
        join filiere f on f.id = p.filiere_id
        where u.statut = 'ACTIF' and ur.date_debut <= current_date
          and (ur.date_fin is null or ur.date_fin >= current_date)
          and (cast(? as uuid) is null or f.departement_id = cast(? as uuid))
        on conflict (annonce_id, destinataire_id) where annonce_id is not null do nothing
        """, announcementId, announcement.get("title"), departmentId, departmentId);
    audit(authentication, "ANNOUNCEMENT_PUBLISHED", announcementId, "Annonce publiée");
    return Map.of("id", announcementId, "status", "PUBLIEE");
  }

  private Map<String, Object> close(
      UUID departmentId, UUID announcementId, Authentication authentication) {
    String currentStatus = jdbc.query("""
        select statut from annonce
        where id = ? and departement_id is not distinct from ?
        for update
        """, rs -> rs.next() ? rs.getString("statut") : null, announcementId, departmentId);
    if (currentStatus == null) throw notFound("Annonce introuvable dans ce périmètre.");
    if (!"PUBLIEE".equals(currentStatus)) {
      throw conflict("Seule une annonce publiée peut être clôturée.");
    }
    jdbc.update("update annonce set statut = 'CLOTUREE' where id = ?", announcementId);
    audit(authentication, "ANNOUNCEMENT_CLOSED", announcementId, "Annonce clôturée");
    return Map.of("id", announcementId, "status", "CLOTUREE");
  }

  private Map<String, Object> archive(
      UUID departmentId, UUID announcementId, Authentication authentication) {
    String currentStatus = jdbc.query("""
        select statut from annonce
        where id = ? and departement_id is not distinct from ? and archive_le is null
        for update
        """, rs -> rs.next() ? rs.getString("statut") : null, announcementId, departmentId);
    if (currentStatus == null) throw notFound("Annonce introuvable ou déjà archivée.");
    if ("PUBLIEE".equals(currentStatus)) {
      throw conflict("Clôturez d’abord l’annonce publiée avant de l’archiver.");
    }
    jdbc.update(
        "update annonce set archive_le = now(), archive_par_id = ? where id = ?",
        userId(authentication), announcementId);
    audit(authentication, "ANNOUNCEMENT_ARCHIVED", announcementId, "Annonce archivée");
    return Map.of("id", announcementId, "archived", true);
  }

  private Map<String, Object> restore(
      UUID departmentId, UUID announcementId, Authentication authentication) {
    int updated = jdbc.update("""
        update annonce set archive_le = null, archive_par_id = null
        where id = ? and departement_id is not distinct from ? and archive_le is not null
        """, announcementId, departmentId);
    if (updated != 1) throw notFound("Annonce archivée introuvable dans ce périmètre.");
    audit(authentication, "ANNOUNCEMENT_RESTORED", announcementId, "Annonce restaurée depuis les archives");
    return Map.of("id", announcementId, "archived", false);
  }

  private void requireAdministrator(Authentication authentication) {
    if (authentication == null || authentication.getAuthorities().stream()
        .noneMatch(authority -> "ADMIN".equals(authority.getAuthority()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le rôle administrateur est requis.");
    }
  }

  private UUID userId(Authentication authentication) {
    return jdbc.queryForObject("select id from utilisateur where login = ?", UUID.class, authentication.getName());
  }

  private void audit(Authentication authentication, String action, UUID id, String reason) {
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, ?, 'annonce', ?, ?)
        """, userId(authentication), action, id, reason);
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

  public record AnnouncementCommand(String title, String content, Instant startsAt, Instant endsAt) {}
  public record PublicationCommand(String reason) {}
}
