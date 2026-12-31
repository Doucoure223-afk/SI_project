package ml.eniabt.si.config;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Centre universel de notifications portail (tous profils authentifiés).
 * Le masquage personnel retire la notification de la vue active tout en la
 * conservant dans les archives et dans le journal d'audit.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
  private final JdbcTemplate jdbc;

  public NotificationController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping
  public Map<String, Object> list(
      @RequestParam(required = false, defaultValue = "ACTIVES") String vue,
      @RequestParam(required = false, defaultValue = "TOUS") String statut,
      @RequestParam(required = false, defaultValue = "TOUS") String type,
      @RequestParam(required = false, defaultValue = "TOUTES") String periode,
      @RequestParam(required = false) LocalDate dateDebut,
      @RequestParam(required = false) LocalDate dateFin,
      @RequestParam(required = false, defaultValue = "") String q,
      Authentication authentication) {
    UUID userId = requireUserId(authentication);
    String normalizedView = normalize(vue);
    String normalizedStatus = normalize(statut);
    String normalizedType = normalize(type);
    String normalizedPeriod = normalize(periode);
    String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

    ZoneId zone = ZoneId.systemDefault();
    LocalDate today = LocalDate.now(zone);
    Instant fromTs = null;
    Instant toTs = null;
    switch (normalizedPeriod) {
      case "JOUR" -> {
        fromTs = today.atStartOfDay(zone).toInstant();
        toTs = today.plusDays(1).atStartOfDay(zone).toInstant();
      }
      case "SEMAINE" -> {
        fromTs = today.minusDays(6).atStartOfDay(zone).toInstant();
        toTs = today.plusDays(1).atStartOfDay(zone).toInstant();
      }
      case "MOIS" -> {
        fromTs = today.withDayOfMonth(1).atStartOfDay(zone).toInstant();
        toTs = today.plusDays(1).atStartOfDay(zone).toInstant();
      }
      case "ANNEE" -> {
        fromTs = today.withDayOfYear(1).atStartOfDay(zone).toInstant();
        toTs = today.plusDays(1).atStartOfDay(zone).toInstant();
      }
      case "PERSONNALISEE" -> {
        if (dateDebut != null) fromTs = dateDebut.atStartOfDay(zone).toInstant();
        if (dateFin != null) toTs = dateFin.plusDays(1).atStartOfDay(zone).toInstant();
      }
      default -> {
        // TOUTES : aucun filtre de date
      }
    }

    List<Map<String, Object>> allRows = jdbc.queryForList("""
        select id, canal, titre, message, objet_type, objet_id, statut,
               date_creation, date_lecture, archive_le, masquee_le
        from notification_portail
        where utilisateur_id = ?
        order by date_creation desc
        limit 500
        """, userId);

    int activeCount = 0;
    int archivedCount = 0;
    int unreadCount = 0;
    var typesMap = new LinkedHashMap<String, String>();
    List<Map<String, Object>> filtered = new ArrayList<>();

    for (var row : allRows) {
      boolean isArchivedOrHidden = row.get("archive_le") != null || row.get("masquee_le") != null;
      if (isArchivedOrHidden) {
        archivedCount++;
      } else {
        activeCount++;
        if ("NON_LUE".equals(row.get("statut"))) {
          unreadCount++;
        }
      }

      String rowType = row.get("objet_type") == null ? "GENERAL" : String.valueOf(row.get("objet_type")).toUpperCase(Locale.ROOT);
      typesMap.putIfAbsent(rowType, typeLabel(rowType));

      if ("ACTIVES".equals(normalizedView) && isArchivedOrHidden) continue;
      if ("ARCHIVES".equals(normalizedView) && !isArchivedOrHidden) continue;
      if (!"TOUS".equals(normalizedStatus) && !normalizedStatus.equals(String.valueOf(row.get("statut")))) continue;
      if (!"TOUS".equals(normalizedType) && !normalizedType.equals(rowType)) continue;

      Instant createdAt = ((Timestamp) row.get("date_creation")).toInstant();
      if (fromTs != null && createdAt.isBefore(fromTs)) continue;
      if (toTs != null && !createdAt.isBefore(toTs)) continue;

      if (!search.isBlank()) {
        String hay = (String.valueOf(row.get("titre")) + " "
            + String.valueOf(row.get("message")) + " "
            + typeLabel(rowType)).toLowerCase(Locale.ROOT);
        if (!hay.contains(search)) continue;
      }

      var enriched = new LinkedHashMap<String, Object>(row);
      enriched.put("type_code", rowType);
      enriched.put("type_label", typeLabel(rowType));
      enriched.put("archived", row.get("archive_le") != null);
      enriched.put("hidden", row.get("masquee_le") != null);
      filtered.add(enriched);
    }

    List<Map<String, String>> types = typesMap.entrySet().stream()
        .map(entry -> Map.of("code", entry.getKey(), "label", entry.getValue()))
        .toList();

    return Map.of(
        "items", filtered,
        "unreadCount", unreadCount,
        "activeCount", activeCount,
        "archivedCount", archivedCount,
        "types", types);
  }

  @PutMapping("/{notificationId}/lecture")
  @Transactional
  public Map<String, Object> markRead(
      @PathVariable UUID notificationId, Authentication authentication) {
    UUID userId = requireUserId(authentication);
    int updated = jdbc.update("""
        update notification_portail
        set statut = 'LUE', date_lecture = coalesce(date_lecture, now())
        where id = ? and utilisateur_id = ?
        """, notificationId, userId);
    if (updated != 1) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable.");
    }
    return Map.of("id", notificationId, "status", "LUE");
  }

  @PutMapping("/lecture-totale")
  @Transactional
  public Map<String, Object> markAllRead(Authentication authentication) {
    UUID userId = requireUserId(authentication);
    int updated = jdbc.update("""
        update notification_portail
        set statut = 'LUE', date_lecture = coalesce(date_lecture, now())
        where utilisateur_id = ? and statut = 'NON_LUE' and masquee_le is null and archive_le is null
        """, userId);
    return Map.of("updated", updated);
  }

  @PutMapping("/{notificationId}/archivage")
  @Transactional
  public Map<String, Object> archive(
      @PathVariable UUID notificationId, Authentication authentication) {
    UUID userId = requireUserId(authentication);
    int updated = jdbc.update("""
        update notification_portail
        set archive_le = coalesce(archive_le, now()),
            archive_par_id = ?,
            statut = 'LUE',
            date_lecture = coalesce(date_lecture, now())
        where id = ? and utilisateur_id = ?
        """, userId, notificationId, userId);
    if (updated != 1) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable.");
    }
    audit(userId, "NOTIFICATION_ARCHIVED", notificationId, "Notification archivée par l’utilisateur");
    return Map.of("id", notificationId, "archived", true);
  }

  @PutMapping("/{notificationId}/masquage")
  @Transactional
  public Map<String, Object> hideFromView(
      @PathVariable UUID notificationId, Authentication authentication) {
    UUID userId = requireUserId(authentication);
    int updated = jdbc.update("""
        update notification_portail
        set masquee_le = coalesce(masquee_le, now()),
            archive_le = coalesce(archive_le, now()),
            archive_par_id = ?,
            statut = 'LUE',
            date_lecture = coalesce(date_lecture, now())
        where id = ? and utilisateur_id = ?
        """, userId, notificationId, userId);
    if (updated != 1) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification introuvable.");
    }
    audit(userId, "NOTIFICATION_HIDDEN", notificationId, "Notification effacée de la vue active (conservée aux archives)");
    return Map.of("id", notificationId, "hidden", true, "archived", true);
  }

  @PutMapping("/{notificationId}/restauration")
  @Transactional
  public Map<String, Object> restore(
      @PathVariable UUID notificationId, Authentication authentication) {
    UUID userId = requireUserId(authentication);
    int updated = jdbc.update("""
        update notification_portail
        set masquee_le = null, archive_le = null, archive_par_id = null
        where id = ? and utilisateur_id = ? and (masquee_le is not null or archive_le is not null)
        """, notificationId, userId);
    if (updated != 1) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification archivée introuvable.");
    }
    audit(userId, "NOTIFICATION_RESTORED", notificationId, "Notification restaurée dans la boîte active");
    return Map.of("id", notificationId, "hidden", false, "archived", false);
  }

  private UUID requireUserId(Authentication authentication) {
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentification requise.");
    }
    UUID id = jdbc.query(
        "select id from utilisateur where login = ?",
        rs -> rs.next() ? (UUID) rs.getObject(1) : null,
        authentication.getName());
    if (id == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Compte introuvable.");
    }
    return id;
  }

  private void audit(UUID userId, String action, UUID targetId, String reason) {
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, ?, 'notification_portail', ?, ?)
        """, userId, action, targetId, reason);
  }

  private String normalize(String value) {
    return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
  }

  private String typeLabel(String code) {
    return switch (code) {
      case "AUTORISATION_CORRECTION_ENSEIGNANT" -> "Autorisation de correction";
      case "DELIBERATION" -> "Délibération";
      case "RECLAMATION_NOTE" -> "Réclamation de note";
      case "DEMANDE_ETUDIANT" -> "Demande étudiante";
      case "IMPORTATION" -> "Import de notes";
      case "ANNONCE" -> "Annonce";
      default -> "Information système";
    };
  }
}
