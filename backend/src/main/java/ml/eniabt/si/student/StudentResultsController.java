package ml.eniabt.si.student;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/etudiants/me/resultats")
public class StudentResultsController {
  private static final long MAX_ATTACHMENT_BYTES = 10L * 1024 * 1024;
  private final JdbcTemplate jdbc;

  public StudentResultsController(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @GetMapping
  public List<Map<String, Object>> results(Authentication authentication) {
    UUID studentId = studentId(authentication);
    return jdbc.queryForList("""
        select re.id as result_id, s.id as semester_id, s.code as semester_code,
               s.libelle as semester, ay.libelle as academic_year,
               u.code_ue, u.intitule as ue_intitule, ec.code_ec,
               ec.intitule as module, re.mcc, re.nef, re.moyenne,
               re.coefficient_applique as coefficient,
               coalesce(ue.credits_ec_dans_ue, ec.credits_prevus) as credits_prevus,
               re.credits_obtenus,
               re.statut_validation as module_status, rs.moyenne_semestre,
               rs.credits_prevus as semester_credits_expected,
               rs.credits_obtenus as semester_credits_earned,
               d.id as deliberation_id, d.date_limite_reclamation as appeal_deadline,
               (select count(*) from reclamation_note rn where rn.resultat_ec_id = re.id) as appeal_count
        from resultat_ec re
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join inscription_pedagogique ip on ip.id = ie.inscription_id
        join ue_element ue on ue.id = ie.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join unite_enseignement u on u.id = pu.ue_id
        join semestre s on s.id = u.semestre_id
        join annee_academique ay on ay.id = s.annee_id
        join element_constitutif ec on ec.id = ue.ec_id
        join deliberation d on d.id = re.deliberation_id and d.statut = 'PUBLIEE'
        join resultat_semestre rs on rs.deliberation_id = d.id and rs.inscription_id = ip.id
        where ip.etudiant_id = ?
        order by s.date_debut desc, ec.code_ec
        """, studentId);
  }

  @GetMapping("/reclamations")
  public List<Map<String, Object>> appeals(Authentication authentication) {
    UUID studentId = studentId(authentication);
    return jdbc.queryForList("""
        select r.id, r.reference_unique, r.resultat_ec_id, r.motif, r.statut,
               r.date_creation, r.commentaire_decision, ec.code_ec, ec.intitule as module
        from reclamation_note r
        join resultat_ec re on re.id = r.resultat_ec_id
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join ue_element ue on ue.id = ie.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        where r.etudiant_id = ?
        order by r.date_creation desc
        """, studentId);
  }

  @PostMapping(value = "/{resultId}/reclamations", consumes = "multipart/form-data")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> submitAppeal(
      @PathVariable UUID resultId,
      @RequestParam String reason,
      @RequestPart(value = "file", required = false) MultipartFile file,
      Authentication authentication) throws IOException, NoSuchAlgorithmException {
    UUID studentId = studentId(authentication);
    String trimmedReason = reason == null ? "" : reason.trim();
    if (trimmedReason.isBlank() || trimmedReason.length() > 2000) {
      throw badRequest("Le motif doit comporter entre 1 et 2 000 caractères.");
    }
    var result = jdbc.query("""
        select re.deliberation_id, d.date_limite_reclamation
        from resultat_ec re
        join deliberation d on d.id = re.deliberation_id and d.statut = 'PUBLIEE'
        join inscription_ec ie on ie.id = re.inscription_ec_id
        join inscription_pedagogique ip on ip.id = ie.inscription_id
        where re.id = ? and ip.etudiant_id = ?
        """, rs -> rs.next() ? Map.of(
            "deliberationId", (UUID) rs.getObject("deliberation_id"),
            "appealDeadline", rs.getTimestamp("date_limite_reclamation").toInstant()) : null,
        resultId, studentId);
    if (result == null) throw notFound("Résultat publié introuvable pour ce compte étudiant.");
    Instant deadline = (Instant) result.get("appealDeadline");
    if (deadline == null || Instant.now().isAfter(deadline)) {
      throw new ResponseStatusException(HttpStatus.GONE, "Le délai de réclamation est expiré.");
    }
    Integer existing = jdbc.queryForObject("""
        select count(*) from reclamation_note
        where resultat_ec_id = ? and etudiant_id = ?
        """, Integer.class, resultId, studentId);
    if (existing != null && existing > 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Une réclamation a déjà été déposée pour ce résultat.");
    }

    UUID userId = jdbc.queryForObject(
        "select id from utilisateur where login = ?", UUID.class, authentication.getName());
    UUID appealId = UUID.randomUUID();
    String reference = "REC-" + appealId.toString().toUpperCase();
    jdbc.update("""
        insert into reclamation_note
          (id, reference_unique, resultat_ec_id, deliberation_id, etudiant_id, motif, statut)
        values (?, ?, ?, ?, ?, ?, 'SOUMISE')
        """, appealId, reference, resultId, result.get("deliberationId"),
        studentId, trimmedReason);
    if (file != null && !file.isEmpty()) {
      saveAttachment(appealId, userId, file);
    }
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, 'GRADE_APPEAL_SUBMITTED', 'reclamation_note', ?, ?)
        """, userId, appealId, "Réclamation sur un résultat publié");
    return Map.of("id", appealId, "reference", reference, "status", "SOUMISE");
  }

  private void saveAttachment(UUID appealId, UUID userId, MultipartFile file)
      throws IOException, NoSuchAlgorithmException {
    if (file.isEmpty() || file.getSize() > MAX_ATTACHMENT_BYTES) {
      throw badRequest("La pièce jointe doit être non vide et ne pas dépasser 10 Mio.");
    }
    byte[] bytes = file.getBytes();
    String mimeType = detectedMimeType(bytes);
    if (mimeType == null) {
      throw badRequest("La pièce jointe doit être un PDF, un JPEG ou un PNG valide.");
    }
    String originalName = file.getOriginalFilename();
    if (originalName == null || originalName.isBlank() || originalName.length() > 255) {
      throw badRequest("Le nom de la pièce jointe est invalide.");
    }
    String safeName = originalName.replace('\\', '/');
    safeName = safeName.substring(safeName.lastIndexOf('/') + 1);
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
        digest, "postgresql://fichier_document/" + fileId, userId, bytes);
    jdbc.update("""
        insert into reclamation_piece (reclamation_id, fichier_document_id)
        values (?, ?)
        """, appealId, fileId);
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

  private UUID studentId(Authentication authentication) {
    UUID id = jdbc.query("""
        select u.etudiant_id from utilisateur u
        join etudiant e on e.id = u.etudiant_id
        where u.login = ? and u.statut = 'ACTIF' and e.statut = 'ACTIF'
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, authentication.getName());
    if (id == null) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Aucun dossier étudiant actif n’est lié à ce compte.");
    }
    return id;
  }

  private ResponseStatusException badRequest(String message) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
  }

  private ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }
}
