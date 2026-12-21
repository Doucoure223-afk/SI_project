package ml.eniabt.si.student;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import ml.eniabt.si.department.DepartmentAccessGuard;

@RestController
@RequestMapping("/api")
public class RequestCommunicationController {
  private static final long MAX_ATTACHMENT_BYTES = 10L * 1024 * 1024;
  private final JdbcTemplate jdbc;
  private final DepartmentAccessGuard departmentAccess;

  public RequestCommunicationController(JdbcTemplate jdbc, DepartmentAccessGuard departmentAccess) {
    this.jdbc = jdbc;
    this.departmentAccess = departmentAccess;
  }

  @GetMapping("/etudiants/me/demandes/{requestId}/messages")
  public List<Map<String, Object>> studentMessages(
      @PathVariable UUID requestId, Authentication authentication) {
    UUID studentId = studentId(authentication);
    requireStudentRequest(requestId, studentId);
    return messages(requestId, true);
  }

  @GetMapping("/etudiants/me/demandes/{requestId}/historique")
  public List<Map<String, Object>> studentRequestHistory(
      @PathVariable UUID requestId, Authentication authentication) {
    requireStudentRequest(requestId, studentId(authentication));
    return history(requestId);
  }

  @PostMapping("/etudiants/me/demandes/{requestId}/messages")
  @Transactional
  public Map<String, Object> sendStudentMessage(
      @PathVariable UUID requestId,
      @RequestBody MessageCommand input,
      Authentication authentication) {
    UUID studentId = studentId(authentication);
    String status = requireStudentRequest(requestId, studentId);
    ensureRequestOpen(status);
    String content = validatedMessage(input);
    UUID authorId = userId(authentication);
    UUID messageId = UUID.randomUUID();
    jdbc.update("""
        insert into echange_demande
          (id, demande_id, auteur_id, contenu, date_envoi, type_echange, visibilite_etudiant)
        values (?, ?, ?, ?, clock_timestamp(), 'MESSAGE', true)
        """, messageId, requestId, authorId, content);
    UUID departmentId = requestDepartment(requestId);
    jdbc.update("""
        insert into notification (destinataire_id, demande_id, canal, contenu, statut)
        select distinct rd.utilisateur_id, ?, 'PORTAIL', ?, 'NON_LUE'
        from responsabilite_departement rd join utilisateur u on u.id = rd.utilisateur_id
        where rd.departement_id = ? and rd.statut = 'ACTIVE'
          and rd.date_debut <= current_date and (rd.date_fin is null or rd.date_fin >= current_date)
          and u.statut = 'ACTIF'
        """, requestId, "Nouveau message étudiant dans la demande " + requestReference(requestId), departmentId);
    audit(authorId, "STUDENT_REQUEST_MESSAGE_SENT", requestId, "Message ajouté par l’étudiant");
    return Map.of("id", messageId, "status", "ENVOYE");
  }

  @GetMapping("/departements/{departmentId}/demandes/{requestId}/messages")
  public List<Map<String, Object>> departmentMessages(
      @PathVariable UUID departmentId, @PathVariable UUID requestId, Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    requireDepartmentRequest(requestId, departmentId);
    return messages(requestId, false);
  }

  @GetMapping("/departements/{departmentId}/demandes/{requestId}/historique")
  public List<Map<String, Object>> departmentRequestHistory(
      @PathVariable UUID departmentId,
      @PathVariable UUID requestId,
      Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    requireDepartmentRequest(requestId, departmentId);
    return history(requestId);
  }

  @PostMapping("/departements/{departmentId}/demandes/{requestId}/messages")
  @Transactional
  public Map<String, Object> sendDepartmentMessage(
      @PathVariable UUID departmentId,
      @PathVariable UUID requestId,
      @RequestBody MessageCommand input,
      Authentication authentication) {
    departmentAccess.verify(departmentId, authentication);
    String status = requireDepartmentRequest(requestId, departmentId);
    ensureRequestOpen(status);
    String content = validatedMessage(input);
    String type = input.type() == null ? "MESSAGE" : input.type().trim().toUpperCase();
    if (!List.of("MESSAGE", "DEMANDE_COMPLEMENT").contains(type)) {
      throw badRequest("Le type doit être MESSAGE ou DEMANDE_COMPLEMENT.");
    }
    UUID authorId = userId(authentication);
    UUID messageId = UUID.randomUUID();
    jdbc.update("""
        insert into echange_demande
          (id, demande_id, auteur_id, contenu, date_envoi, type_echange, visibilite_etudiant)
        values (?, ?, ?, ?, clock_timestamp(), ?, true)
        """, messageId, requestId, authorId, content, type);
    UUID studentUserId = jdbc.queryForObject("""
        select u.id from demande_etudiant d
        join utilisateur u on u.etudiant_id = d.etudiant_id and u.statut = 'ACTIF'
        where d.id = ?
        """, UUID.class, requestId);
    String notification = type.equals("DEMANDE_COMPLEMENT")
        ? "Le département demande un complément pour la demande " + requestReference(requestId)
        : "Nouveau message du département dans la demande " + requestReference(requestId);
    jdbc.update("""
        insert into notification (destinataire_id, demande_id, canal, contenu, statut)
        values (?, ?, 'PORTAIL', ?, 'NON_LUE')
        """, studentUserId, requestId, notification);
    audit(authorId, "DEPARTMENT_REQUEST_MESSAGE_SENT", requestId, type);
    return Map.of("id", messageId, "status", "ENVOYE");
  }

  @GetMapping({
      "/etudiants/me/demandes/{requestId}/pieces",
      "/departements/{departmentId}/demandes/{requestId}/pieces"
  })
  public List<Map<String, Object>> attachments(
      @PathVariable UUID requestId,
      @PathVariable(required = false) UUID departmentId,
      Authentication authentication) {
    if (departmentId == null) {
      requireStudentRequest(requestId, studentId(authentication));
    } else {
      departmentAccess.verify(departmentId, authentication);
      requireDepartmentRequest(requestId, departmentId);
    }
    return jdbc.queryForList("""
        select p.id, p.categorie_piece, p.commentaire, p.date_ajout, p.statut_verification,
               fd.nom_original, fd.mime_type, fd.taille_octets, u.login as ajoute_par
        from piece_jointe_demande p
        join fichier_document fd on fd.id = p.fichier_document_id
        left join utilisateur u on u.id = p.ajoute_par_id
        where p.demande_id = ? order by p.date_ajout
        """, requestId);
  }

  @PostMapping(value = {
      "/etudiants/me/demandes/{requestId}/pieces",
      "/departements/{departmentId}/demandes/{requestId}/pieces"
  }, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> addAttachment(
      @PathVariable UUID requestId,
      @PathVariable(required = false) UUID departmentId,
      @RequestPart("file") MultipartFile file,
      @RequestParam(required = false) String comment,
      Authentication authentication) throws IOException, NoSuchAlgorithmException {
    boolean student = departmentId == null;
    if (student) {
      String status = requireStudentRequest(requestId, studentId(authentication));
      ensureRequestOpen(status);
    } else {
      departmentAccess.verify(departmentId, authentication);
      String status = requireDepartmentRequest(requestId, departmentId);
      ensureRequestOpen(status);
    }
    UUID actorId = userId(authentication);
    UUID attachmentId = saveAttachment(requestId, actorId, file, comment);
    UUID studentUserId = jdbc.queryForObject("""
        select u.id from demande_etudiant d
        join utilisateur u on u.etudiant_id = d.etudiant_id and u.statut = 'ACTIF'
        where d.id = ?
        """, UUID.class, requestId);
    if (student) {
      UUID departmentIdForRequest = requestDepartment(requestId);
      jdbc.update("""
          insert into notification (destinataire_id, demande_id, canal, contenu, statut)
          select distinct rd.utilisateur_id, ?, 'PORTAIL', ?, 'NON_LUE'
          from responsabilite_departement rd join utilisateur u on u.id = rd.utilisateur_id
          where rd.departement_id = ? and rd.statut = 'ACTIVE'
            and rd.date_debut <= current_date and (rd.date_fin is null or rd.date_fin >= current_date)
            and u.statut = 'ACTIF'
          """, requestId, "Nouvelle pièce jointe dans la demande " + requestReference(requestId),
          departmentIdForRequest);
    } else {
      jdbc.update("""
          insert into notification (destinataire_id, demande_id, canal, contenu, statut)
          values (?, ?, 'PORTAIL', ?, 'NON_LUE')
          """, studentUserId, requestId,
          "Le département a ajouté une pièce à la demande " + requestReference(requestId));
    }
    audit(actorId, "REQUEST_ATTACHMENT_ADDED", requestId,
        student ? "Pièce ajoutée par l’étudiant" : "Pièce ajoutée par le département");
    return Map.of("id", attachmentId, "status", "AJOUTEE");
  }

  @GetMapping({
      "/etudiants/me/demandes/{requestId}/pieces/{attachmentId}",
      "/departements/{departmentId}/demandes/{requestId}/pieces/{attachmentId}"
  })
  public ResponseEntity<ByteArrayResource> downloadAttachment(
      @PathVariable UUID requestId,
      @PathVariable UUID attachmentId,
      @PathVariable(required = false) UUID departmentId,
      Authentication authentication) {
    if (departmentId == null) {
      requireStudentRequest(requestId, studentId(authentication));
    } else {
      departmentAccess.verify(departmentId, authentication);
      requireDepartmentRequest(requestId, departmentId);
    }
    Map<String, Object> file = jdbc.query("""
        select fd.nom_original, fd.mime_type, fd.contenu_octets
        from piece_jointe_demande p
        join fichier_document fd on fd.id = p.fichier_document_id
        where p.id = ? and p.demande_id = ?
        """, rs -> rs.next() ? Map.of(
            "name", rs.getString("nom_original"),
            "mimeType", rs.getString("mime_type"),
            "content", rs.getBytes("contenu_octets")) : null,
        attachmentId, requestId);
    if (file == null) throw notFound("Pièce jointe introuvable pour cette demande.");
    String safeName = String.valueOf(file.get("name")).replaceAll("[\\r\\n\"]", "_");
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(String.valueOf(file.get("mimeType"))))
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + safeName + "\"")
        .body(new ByteArrayResource((byte[]) file.get("content")));
  }

  private List<Map<String, Object>> messages(UUID requestId, boolean studentView) {
    return jdbc.queryForList("""
        select m.id, m.contenu, m.date_envoi, m.type_echange,
               coalesce(nullif(trim(concat_ws(' ', e.prenoms, e.nom)), ''),
                        nullif(trim(concat_ws(' ', ens.prenoms, ens.nom)), ''), u.login) as auteur
        from echange_demande m
        join utilisateur u on u.id = m.auteur_id
        left join etudiant e on e.id = u.etudiant_id
        left join enseignant ens on ens.id = u.enseignant_id
        where m.demande_id = ? and (? = false or m.visibilite_etudiant = true)
        order by m.date_envoi, m.id
        """, requestId, studentView);
  }

  private List<Map<String, Object>> history(UUID requestId) {
    return jdbc.queryForList("""
        select h.id, h.ancien_statut, h.nouveau_statut, h.date_changement, h.motif,
               coalesce(nullif(trim(concat_ws(' ', e.prenoms, e.nom)), ''),
                        nullif(trim(concat_ws(' ', ens.prenoms, ens.nom)), ''), u.login) as auteur
        from historique_statut_demande h
        left join utilisateur u on u.id = h.auteur_id
        left join etudiant e on e.id = u.etudiant_id
        left join enseignant ens on ens.id = u.enseignant_id
        where h.demande_id = ? order by h.date_changement, h.id
        """, requestId);
  }

  private UUID saveAttachment(UUID requestId, UUID actorId, MultipartFile file, String comment)
      throws IOException, NoSuchAlgorithmException {
    if (file == null || file.isEmpty() || file.getSize() > MAX_ATTACHMENT_BYTES) {
      throw badRequest("La pièce jointe doit être non vide et ne pas dépasser 10 Mio.");
    }
    if (comment != null && comment.trim().length() > 500) {
      throw badRequest("Le commentaire ne peut pas dépasser 500 caractères.");
    }
    byte[] bytes = file.getBytes();
    String mimeType = detectedMimeType(bytes);
    if (mimeType == null) {
      throw badRequest("Format de pièce non autorisé : seuls les PDF, JPEG et PNG valides sont acceptés.");
    }
    String originalName = file.getOriginalFilename();
    if (originalName == null || originalName.isBlank() || originalName.length() > 255) {
      throw badRequest("Le nom de la pièce jointe est invalide.");
    }
    String safeName = originalName.replace('\\', '/');
    safeName = safeName.substring(safeName.lastIndexOf('/') + 1);
    if (safeName.isBlank()) throw badRequest("Le nom de la pièce jointe est invalide.");
    String extension = switch (mimeType) {
      case "application/pdf" -> "pdf";
      case "image/jpeg" -> "jpg";
      case "image/png" -> "png";
      default -> throw badRequest("Format de pièce jointe non autorisé.");
    };
    UUID fileId = UUID.randomUUID();
    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    jdbc.update("""
        insert into fichier_document
          (id, nom_original, nom_stockage, extension, mime_type, taille_octets,
           empreinte_sha256, emplacement_stockage, utilisateur_depot_id, contenu_octets)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, fileId, safeName, fileId + "." + extension, extension, mimeType, file.getSize(),
        digest, "postgresql://fichier_document/" + fileId, actorId, bytes);
    UUID attachmentId = UUID.randomUUID();
    jdbc.update("""
        insert into piece_jointe_demande
          (id, demande_id, fichier_document_id, ajoute_par_id, categorie_piece, commentaire)
        values (?, ?, ?, ?, 'JUSTIFICATIF', ?)
        """, attachmentId, requestId, fileId, actorId,
        comment == null ? null : comment.trim());
    return attachmentId;
  }

  private String detectedMimeType(byte[] bytes) {
    if (bytes.length >= 5
        && "%PDF-".equals(new String(bytes, 0, 5, StandardCharsets.US_ASCII))) {
      return "application/pdf";
    }
    if (bytes.length >= 8
        && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e
        && bytes[3] == 0x47 && bytes[4] == 0x0d && bytes[5] == 0x0a
        && bytes[6] == 0x1a && bytes[7] == 0x0a) {
      return "image/png";
    }
    if (bytes.length >= 3 && bytes[0] == (byte) 0xff
        && bytes[1] == (byte) 0xd8 && bytes[2] == (byte) 0xff) {
      return "image/jpeg";
    }
    return null;
  }

  private String requireStudentRequest(UUID requestId, UUID studentId) {
    String status = jdbc.query("""
        select statut_courant from demande_etudiant where id = ? and etudiant_id = ?
        """, rs -> rs.next() ? rs.getString(1) : null, requestId, studentId);
    if (status == null) throw notFound("Demande introuvable pour ce compte étudiant.");
    return status;
  }

  private String requireDepartmentRequest(UUID requestId, UUID departmentId) {
    String status = jdbc.query("""
        select statut_courant from demande_etudiant where id = ? and departement_id = ?
        """, rs -> rs.next() ? rs.getString(1) : null, requestId, departmentId);
    if (status == null) throw notFound("Demande introuvable dans ce département.");
    return status;
  }

  private void ensureRequestOpen(String status) {
    if ("CLOTUREE".equals(status)) throw conflict("Cette demande est clôturée.");
  }

  private String validatedMessage(MessageCommand input) {
    String content = input == null || input.content() == null ? "" : input.content().trim();
    if (content.isBlank() || content.length() > 4000) {
      throw badRequest("Le message doit comporter entre 1 et 4 000 caractères.");
    }
    return content;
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

  private UUID requestDepartment(UUID requestId) {
    return jdbc.queryForObject(
        "select departement_id from demande_etudiant where id = ?", UUID.class, requestId);
  }

  private String requestReference(UUID requestId) {
    var row = jdbc.queryForMap(
        "select reference_unique, objet from demande_etudiant where id = ?", requestId);
    return row.get("reference_unique") + " (« " + row.get("objet") + " »)";
  }

  private UUID userId(Authentication authentication) {
    return jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
  }

  private void audit(UUID actorId, String action, UUID requestId, String reason) {
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, ?, 'demande_etudiant', ?, ?)
        """, actorId, action, requestId, reason);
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

  public record MessageCommand(String content, String type) {}
}
