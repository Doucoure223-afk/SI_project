package ml.eniabt.si.department;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.sql.PreparedStatement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/** Department-scoped academic workflows backed by the institutional data model. */
@RestController
@RequestMapping("/api/departements/{departmentId}")
public class DepartmentWorkflowController {
  private static final long MAX_IMPORT_BYTES = 5 * 1024 * 1024;
  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;

  public DepartmentWorkflowController(JdbcTemplate jdbc, ObjectMapper objectMapper) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
  }

  @GetMapping("/workflows/references")
  public Map<String, Object> references(@PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return Map.of(
        "academicYears", jdbc.queryForList(
            "select id, libelle as label from annee_academique order by date_debut desc"),
        "evaluationTypes", jdbc.queryForList(
            "select id, code, categorie, libelle as label from type_evaluation where actif = true order by libelle"),
        "teachingAssignments", jdbc.queryForList("""
            select ae.id, ec.code_ec as course_code, ec.intitule as course_label,
                   e.nom || ' ' || e.prenoms as teacher
            from affectation_enseignement ae
            join enseignant e on e.id = ae.enseignant_id
            join ue_element ue on ue.id = ae.ue_element_id
            join element_constitutif ec on ec.id = ue.ec_id
            join programme_ue pu on pu.id = ue.programme_ue_id
            join programme_pedagogique p on p.id = pu.programme_id
            join filiere f on f.id = p.filiere_id
            where f.departement_id = ? and p.statut = 'ACTIF' and e.statut = 'ACTIF'
              and ae.statut = 'ACTIVE' and ae.date_debut <= current_date
              and (ae.date_fin is null or ae.date_fin >= current_date)
            order by ec.code_ec, e.nom, e.prenoms
            """, departmentId));
  }

  @GetMapping("/campagnes")
  public List<Map<String, Object>> campaigns(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select c.id, c.libelle, c.annee_id, a.libelle as annee,
               c.date_ouverture, c.date_fermeture, c.statut,
               u.login as created_by,
               (select count(*) from importation i where i.campagne_id = c.id) as submissions,
               (select count(distinct i.evaluation_id) from importation i where i.campagne_id = c.id) as evaluations
        from campagne_saisie c
        join annee_academique a on a.id = c.annee_id
        left join utilisateur u on u.id = c.responsable_id
        where c.archive_le is null
          and (c.perimetre_json ->> 'departmentId' = ?
           or exists (
             select 1 from importation i
             join evaluation ev on ev.id = i.evaluation_id
             join affectation_enseignement ae on ae.id = ev.affectation_id
             join ue_element ue on ue.id = ae.ue_element_id
             join programme_ue pu on pu.id = ue.programme_ue_id
             join programme_pedagogique p on p.id = pu.programme_id
             join filiere f on f.id = p.filiere_id
             where i.campagne_id = c.id and f.departement_id = ?
           ))
        order by c.date_ouverture desc
        """, departmentId.toString(), departmentId);
  }

  @PostMapping("/campagnes")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createCampaign(
      @PathVariable UUID departmentId,
      @RequestBody CampaignCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input.label() == null || input.label().isBlank() || input.label().length() > 160
        || input.academicYearId() == null || input.opensAt() == null || input.closesAt() == null) {
      throw badRequest("Intitulé, année académique et dates d’ouverture et de clôture sont requis.");
    }
    if (!input.closesAt().isAfter(input.opensAt())) {
      throw badRequest("La clôture doit être postérieure à l’ouverture.");
    }
    requireExists("select count(*) from annee_academique where id = ?", "Année académique introuvable.", input.academicYearId());
    UUID id = UUID.randomUUID();
    UUID actorId = userId(authentication);
    jdbc.update("""
        insert into campagne_saisie
          (id, libelle, annee_id, date_ouverture, date_fermeture, perimetre_json, statut, responsable_id)
        values (?, ?, ?, ?, ?, jsonb_build_object('departmentId', ?::text), 'PLANIFIEE', ?)
        """, id, input.label().trim(), input.academicYearId(), Timestamp.from(input.opensAt()), Timestamp.from(input.closesAt()),
        departmentId.toString(), actorId);
    audit(actorId, "DEPARTMENT_GRADE_CAMPAIGN_CREATED", "campagne_saisie", id,
        "Création de la campagne « " + input.label().trim() + " »");
    return Map.of("id", id, "label", input.label().trim(), "status", "PLANIFIEE");
  }

  @PutMapping("/campagnes/{campaignId}")
  @Transactional
  public Map<String, Object> updateCampaign(
      @PathVariable UUID departmentId,
      @PathVariable UUID campaignId,
      @RequestBody CampaignCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var campaign = findCampaign(departmentId, campaignId);
    String current = String.valueOf(campaign.get("statut"));
    String currentLabel = String.valueOf(campaign.get("libelle"));
    if ("FERMEE".equals(current)) {
      throw conflict("La campagne « " + currentLabel + " » est clôturée et ne peut plus être modifiée. Accordez une autorisation exceptionnelle ciblée si nécessaire.");
    }
    if (input == null || input.label() == null || input.label().isBlank() || input.label().length() > 160
        || input.opensAt() == null || input.closesAt() == null) {
      throw badRequest("Intitulé et dates d’ouverture et de clôture sont requis.");
    }
    if (!input.closesAt().isAfter(input.opensAt())) {
      throw badRequest("La clôture doit être postérieure à l’ouverture.");
    }
    String nextLabel = input.label().trim();
    if ("OUVERTE".equals(current)) {
      if (input.closesAt().isBefore(Instant.now())) {
        throw conflict("La date de clôture d’une campagne ouverte ne peut pas être antérieure à maintenant.");
      }
      jdbc.update("""
          update campagne_saisie
          set libelle = ?, date_fermeture = ?
          where id = ?
          """, nextLabel, Timestamp.from(input.closesAt()), campaignId);
    } else {
      UUID nextYearId = input.academicYearId() != null ? input.academicYearId() : (UUID) campaign.get("annee_id");
      requireExists("select count(*) from annee_academique where id = ?", "Année académique introuvable.", nextYearId);
      jdbc.update("""
          update campagne_saisie
          set libelle = ?, annee_id = ?, date_ouverture = ?, date_fermeture = ?
          where id = ?
          """, nextLabel, nextYearId, Timestamp.from(input.opensAt()), Timestamp.from(input.closesAt()), campaignId);
    }
    audit(userId(authentication), "DEPARTMENT_GRADE_CAMPAIGN_UPDATED", "campagne_saisie",
        campaignId, "Campagne « " + nextLabel + " » mise à jour (" + current + ")");
    return Map.of("id", campaignId, "label", nextLabel, "status", current);
  }

  @PutMapping("/campagnes/{campaignId}/statut")
  @Transactional
  public Map<String, Object> changeCampaignStatus(
      @PathVariable UUID departmentId,
      @PathVariable UUID campaignId,
      @RequestBody StatusCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var campaign = findCampaign(departmentId, campaignId);
    String next = normalize(input.status());
    String current = String.valueOf(campaign.get("statut"));
    if ("OUVERTE".equals(next)) {
      if (!"PLANIFIEE".equals(current) || Instant.now().isBefore((Instant) campaign.get("date_ouverture"))
          || Instant.now().isAfter((Instant) campaign.get("date_fermeture"))) {
        throw conflict("La campagne ne peut être ouverte qu’entre ses dates prévues.");
      }
    } else if ("FERMEE".equals(next)) {
      if (!"OUVERTE".equals(current)) throw conflict("Seule une campagne ouverte peut être fermée.");
    } else {
      throw badRequest("Les statuts autorisés sont OUVERTE et FERMEE.");
    }
    jdbc.update("update campagne_saisie set statut = ? where id = ?", next, campaignId);
    audit(userId(authentication), "DEPARTMENT_GRADE_CAMPAIGN_STATUS_CHANGED", "campagne_saisie",
        campaignId, "Campagne « " + campaign.get("libelle") + " » : " + current + " → " + next);
    return Map.of("id", campaignId, "label", campaign.get("libelle"), "status", next);
  }

  @GetMapping("/evaluations")
  public List<Map<String, Object>> evaluations(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select ev.id, ae.enseignant_id as teacher_id,
               ev.libelle, ev.date_evaluation, ev.bareme, ev.session, ev.statut,
               te.libelle as type_evaluation, ec.code_ec as course_code, ec.intitule as course_label,
               e.nom || ' ' || e.prenoms as teacher,
               (select count(*) from note n where n.evaluation_id = ev.id) as grades
        from evaluation ev
        join type_evaluation te on te.id = ev.type_evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join enseignant e on e.id = ae.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where f.departement_id = ?
        order by ev.date_evaluation desc
        """, departmentId);
  }

  @GetMapping("/notes")
  public List<Map<String, Object>> grades(
      @PathVariable UUID departmentId,
      @RequestParam(required = false) String classCode,
      @RequestParam(required = false) UUID teacherId,
      @RequestParam(required = false) UUID evaluationId,
      @RequestParam(required = false) String status,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    StringBuilder sql = new StringBuilder("""
        select n.id, n.valeur, n.statut_note, n.source_saisie, n.date_saisie,
               et.matricule, et.nom, et.prenoms,
               c.code as class_code, c.libelle as class_label,
               ens.id as teacher_id, ens.nom || ' ' || ens.prenoms as teacher,
               ev.id as evaluation_id, ev.libelle as evaluation_label, ev.bareme, ev.session,
               te.libelle as evaluation_type,
               ec.code_ec as course_code, ec.intitule as course_label
        from note n
        join inscription_ec iec on iec.id = n.inscription_ec_id
        join inscription_pedagogique ip on ip.id = iec.inscription_id
        join etudiant et on et.id = ip.etudiant_id
        join evaluation ev on ev.id = n.evaluation_id
        join type_evaluation te on te.id = ev.type_evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join enseignant ens on ens.id = ae.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join classe c on c.id = p.classe_id
        join filiere f on f.id = p.filiere_id
        where f.departement_id = ?
        """);
    List<Object> params = new ArrayList<>();
    params.add(departmentId);
    if (classCode != null && !classCode.isBlank()) {
      sql.append(" and c.code = ?");
      params.add(classCode.trim());
    }
    if (teacherId != null) {
      sql.append(" and ens.id = ?");
      params.add(teacherId);
    }
    if (evaluationId != null) {
      sql.append(" and ev.id = ?");
      params.add(evaluationId);
    }
    if (status != null && !status.isBlank()) {
      sql.append(" and n.statut_note = ?");
      params.add(status.trim().toUpperCase(Locale.ROOT));
    }
    sql.append(" order by c.code, ev.date_evaluation desc, et.nom, et.prenoms limit 500");
    return jdbc.queryForList(sql.toString(), params.toArray());
  }

  @PostMapping("/evaluations")
  @Transactional
  public Map<String, Object> createEvaluation(
      @PathVariable UUID departmentId,
      @RequestBody EvaluationCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input.assignmentId() == null || input.typeId() == null || input.title() == null
        || input.title().isBlank() || input.title().length() > 180 || input.date() == null
        || input.scale() == null || input.scale().compareTo(BigDecimal.valueOf(20)) != 0) {
      throw badRequest("Affectation, type, intitulé, date et barème sur 20 sont requis.");
    }
    String session = input.session() == null ? "NORMALE" : input.session().trim().toUpperCase(Locale.ROOT);
    if (!List.of("NORMALE", "RATTRAPAGE", "EXCEPTIONNELLE").contains(session)) {
      throw badRequest("La session doit être NORMALE, RATTRAPAGE ou EXCEPTIONNELLE.");
    }
    requireExists("""
        select count(*) from affectation_enseignement ae
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ae.id = ? and f.departement_id = ? and ae.statut = 'ACTIVE' and p.statut = 'ACTIF'
        """, "Affectation inactive ou hors du département.", input.assignmentId(), departmentId);
    requireExists("select count(*) from type_evaluation where id = ? and actif = true",
        "Type d’évaluation indisponible.", input.typeId());
    if ("RATTRAPAGE".equals(session)) {
      Integer examType = jdbc.queryForObject("""
          select count(*) from type_evaluation
          where id = ? and actif = true and upper(categorie) = 'EXAMEN'
          """, Integer.class, input.typeId());
      if (examType == null || examType == 0) {
        throw badRequest("Une évaluation de rattrapage doit être de catégorie EXAMEN.");
      }
      Integer scheduled = jdbc.queryForObject("""
          select count(*)
          from affectation_enseignement ae
          join ue_element ue on ue.id = ae.ue_element_id
          join programme_ue pu on pu.id = ue.programme_ue_id
          join programme_pedagogique p on p.id = pu.programme_id
          join filiere f on f.id = p.filiere_id
          join unite_enseignement u on u.id = pu.ue_id
          join semestre s on s.id = u.semestre_id
          join calendrier_rattrapage cr
            on cr.departement_id = f.departement_id and cr.annee_id = s.annee_id
          where ae.id = ? and f.departement_id = ? and ? >= cr.date_session
          """, Integer.class, input.assignmentId(), departmentId, Timestamp.from(input.date()));
      if (scheduled == null || scheduled == 0) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "La date du rattrapage doit respecter le calendrier fixé par le chef de département après les deux semestres.");
      }
    }
    UUID id = UUID.randomUUID();
    jdbc.update("""
        insert into evaluation (id, affectation_id, type_evaluation_id, libelle, date_evaluation, bareme, session, statut)
        values (?, ?, ?, ?, ?, ?, ?, 'BROUILLON')
        """, id, input.assignmentId(), input.typeId(), input.title().trim(), Timestamp.from(input.date()),
        input.scale(), session);
    audit(userId(authentication), "DEPARTMENT_EVALUATION_CREATED", "evaluation", id,
        "Création d’une évaluation en brouillon");
    return Map.of("id", id, "status", "BROUILLON");
  }

  @PostMapping("/evaluations/lot-cours")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> createCourseEvaluationBundle(
      @PathVariable UUID departmentId,
      @RequestBody CourseBundleCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input == null || input.assignmentId() == null || input.date() == null) {
      throw badRequest("L’affectation et la date sont obligatoires.");
    }
    String session = input.session() == null ? "NORMALE" : input.session().trim().toUpperCase(Locale.ROOT);
    if (!List.of("NORMALE", "RATTRAPAGE").contains(session)) {
      throw badRequest("Le lancement groupé s’applique aux sessions NORMALE ou RATTRAPAGE.");
    }
    var courseRows = jdbc.queryForList("""
        select ec.code_ec, ec.intitule, ec.volume_tp
        from affectation_enseignement ae
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ae.id = ? and f.departement_id = ? and ae.statut = 'ACTIVE' and p.statut = 'ACTIF'
        """, input.assignmentId(), departmentId);
    if (courseRows.isEmpty()) {
      throw badRequest("Affectation inactive ou hors du département.");
    }
    var course = courseRows.getFirst();
    String codeEc = String.valueOf(course.get("code_ec"));
    BigDecimal volumeTp = (BigDecimal) course.get("volume_tp");
    boolean hasTp = volumeTp != null && volumeTp.signum() > 0;

    List<Map.Entry<String, String>> required = "RATTRAPAGE".equals(session)
        ? List.of(Map.entry("EXAMEN", "Rattrapage — " + codeEc))
        : hasTp
            ? List.of(
                Map.entry("DEVOIR", "Devoir — " + codeEc),
                Map.entry("TRAVAUX_PRATIQUES", "TP — " + codeEc),
                Map.entry("EXAMEN", "Examen — " + codeEc))
            : List.of(
                Map.entry("DEVOIR", "Devoir — " + codeEc),
                Map.entry("EXAMEN", "Examen — " + codeEc));

    int created = 0;
    int skipped = 0;
    for (var spec : required) {
      String category = spec.getKey();
      String label = spec.getValue();
      List<String> matchingCategories = switch (category) {
        case "DEVOIR" -> List.of("DEVOIR", "CONTROLE_CONTINU");
        case "TRAVAUX_PRATIQUES" -> List.of("TRAVAUX_PRATIQUES", "TP");
        default -> List.of(category);
      };
      String catPlaceholders = String.join(", ", matchingCategories.stream().map(c -> "?").toList());
      UUID typeId = jdbc.query(
          "select id from type_evaluation where actif = true and upper(categorie) in (" + catPlaceholders + ") order by code limit 1",
          rs -> rs.next() ? (UUID) rs.getObject(1) : null,
          matchingCategories.toArray());
      if (typeId == null) {
        throw conflict("Type d’évaluation manquant dans le référentiel pour la catégorie : " + category);
      }
      var existingParams = new java.util.ArrayList<Object>();
      existingParams.add(input.assignmentId());
      existingParams.add(session);
      existingParams.addAll(matchingCategories);
      Integer existing = jdbc.queryForObject(
          "select count(*) from evaluation ev join type_evaluation te on te.id = ev.type_evaluation_id where ev.affectation_id = ? and upper(ev.session) = ? and upper(te.categorie) in ("
              + catPlaceholders + ")",
          Integer.class,
          existingParams.toArray());
      if (existing != null && existing > 0) {
        skipped++;
        continue;
      }
      UUID evalId = UUID.randomUUID();
      jdbc.update("""
          insert into evaluation (id, affectation_id, type_evaluation_id, libelle, date_evaluation, bareme, session, statut)
          values (?, ?, ?, ?, ?, 20, ?, 'BROUILLON')
          """, evalId, input.assignmentId(), typeId, label, Timestamp.from(input.date()), session);
      created++;
    }
    audit(userId(authentication), "DEPARTMENT_EVALUATION_BUNDLE_CREATED", "affectation_enseignement",
        input.assignmentId(), "Lancement groupé (" + created + " créée(s), TP=" + hasTp + ")");
    return Map.of("created", created, "skipped", skipped, "hasTp", hasTp);
  }

  @GetMapping("/evaluations/{evaluationId}/modele")
  public ResponseEntity<byte[]> downloadEvaluationTemplate(
      @PathVariable UUID departmentId,
      @PathVariable UUID evaluationId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var metaRows = jdbc.queryForList("""
        select ev.id, ev.libelle, ev.bareme, ev.session, te.code as type_code,
               ec.code_ec, ec.intitule as ec_intitule, pp.code as programme_code,
               ae.ue_element_id
        from evaluation ev
        join type_evaluation te on te.id = ev.type_evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique pp on pp.id = pu.programme_id
        join filiere f on f.id = pp.filiere_id
        where ev.id = ? and f.departement_id = ?
        """, evaluationId, departmentId);
    if (metaRows.isEmpty()) {
      throw notFound("Évaluation introuvable dans ce département.");
    }
    var meta = metaRows.getFirst();
    UUID ueElementId = (UUID) meta.get("ue_element_id");
    var students = jdbc.queryForList("""
        select e.matricule, e.nom, e.prenoms, n.valeur as score
        from inscription_ec ie
        join inscription_pedagogique ip on ip.id = ie.inscription_id
        join etudiant e on e.id = ip.etudiant_id
        left join note n on n.inscription_ec_id = ie.id and n.evaluation_id = ? and n.composante_id is null
        where ie.ue_element_id = ? and ip.statut = 'VALIDEE' and ie.statut in ('INSCRIT', 'INSCRITE', 'VALIDEE')
        order by e.nom, e.prenoms, e.matricule
        """, evaluationId, ueElementId);
    var csv = new StringBuilder("\uFEFF");
    csv.append("#ENI_ABT_MODELE_V1;evaluation_id=").append(evaluationId)
        .append(";programme=").append(meta.get("programme_code"))
        .append(";ec=").append(meta.get("code_ec"))
        .append(";composant=").append(meta.get("type_code"))
        .append(";bareme=").append(meta.get("bareme"))
        .append("\n");
    csv.append("matricule;note_sur_20;nom;prenoms\n");
    for (var row : students) {
      csv.append(csvCell(row.get("matricule"))).append(";")
          .append(row.get("score") == null ? "" : row.get("score")).append(";")
          .append(csvCell(row.get("nom"))).append(";")
          .append(csvCell(row.get("prenoms"))).append("\n");
    }
    String filename = ("modele-" + meta.get("code_ec") + "-" + meta.get("type_code") + ".csv")
        .replaceAll("[^A-Za-z0-9._-]", "_");
    return ResponseEntity.ok()
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
        .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
        .body(csv.toString().getBytes(StandardCharsets.UTF_8));
  }

  @PostMapping(value = "/evaluations/{evaluationId}/import/preview", consumes = "multipart/form-data")
  public Map<String, Object> previewImportGrades(
      @PathVariable UUID departmentId,
      @PathVariable UUID evaluationId,
      @RequestPart("file") MultipartFile file,
      Authentication authentication) throws IOException {
    verifyDepartmentAccess(departmentId, authentication);
    if (file.isEmpty() || file.getSize() > MAX_IMPORT_BYTES) {
      throw badRequest("Le fichier CSV doit être non vide et ne pas dépasser 5 Mio.");
    }
    String originalName = file.getOriginalFilename();
    if (originalName == null || !originalName.toLowerCase().endsWith(".csv")) {
      throw badRequest("Seuls les fichiers .csv sont acceptés.");
    }
    var evalRows = jdbc.queryForList("""
        select ev.id, ev.bareme from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ev.id = ? and f.departement_id = ?
        """, evaluationId, departmentId);
    if (evalRows.isEmpty()) throw notFound("Évaluation introuvable dans ce département.");
    BigDecimal bareme = (BigDecimal) evalRows.getFirst().get("bareme");

    List<Map<String, Object>> blockingErrors = new ArrayList<>();
    List<Map<String, Object>> warnings = new ArrayList<>();
    List<Map<String, Object>> previewRows = new ArrayList<>();
    var seenMatricules = new java.util.HashSet<String>();
    int lineNumber = 0;
    for (String line : new String(file.getBytes(), StandardCharsets.UTF_8).replace("\uFEFF", "").split("\\R")) {
      lineNumber++;
      if (line.isBlank() || line.trim().startsWith("#")) continue;
      List<String> cells = parseCsvLine(line);
      String matricule = cells.isEmpty() ? "" : cells.getFirst().trim();
      if ("matricule".equalsIgnoreCase(matricule)) continue;
      if (cells.size() >= 2 && !cells.get(1).trim().matches("-?\\d+(?:[.,]\\d+)?") && previewRows.isEmpty() && blockingErrors.isEmpty() && lineNumber <= 2) {
        continue;
      }
      boolean lineHasError = false;
      String nom = "";
      String prenoms = "";
      if (matricule.isBlank()) {
        blockingErrors.add(Map.of("line", lineNumber, "message", "Matricule manquant."));
        lineHasError = true;
      } else {
        if (!seenMatricules.add(matricule.toUpperCase(Locale.ROOT))) {
          blockingErrors.add(Map.of("line", lineNumber, "message", "Doublon pour le matricule " + matricule + "."));
          lineHasError = true;
        }
        var studentRows = jdbc.queryForList("""
            select e.nom, e.prenoms, ie.id as inscription_ec_id
            from etudiant e
            left join inscription_pedagogique ip on ip.etudiant_id = e.id and ip.statut = 'VALIDEE'
            left join inscription_ec ie on ie.inscription_id = ip.id and ie.ue_element_id = (
              select ae.ue_element_id from evaluation ev join affectation_enseignement ae on ae.id = ev.affectation_id where ev.id = ?
            )
            where e.matricule = ?
            """, evaluationId, matricule);
        if (studentRows.isEmpty()) {
          blockingErrors.add(Map.of("line", lineNumber, "message", "Matricule inconnu : " + matricule + "."));
          lineHasError = true;
        } else {
          var st = studentRows.getFirst();
          nom = String.valueOf(st.get("nom"));
          prenoms = String.valueOf(st.get("prenoms"));
          if (st.get("inscription_ec_id") == null) {
            blockingErrors.add(Map.of("line", lineNumber, "message", matricule + " n’est pas inscrit activement à cet EC."));
            lineHasError = true;
          }
        }
      }

      String labelRef = matricule.isBlank() ? "cette ligne" : matricule;
      BigDecimal value = null;
      if (cells.size() < 2 || cells.get(1).trim().isBlank()) {
        warnings.add(Map.of("line", lineNumber, "message", "Note vide ignorée pour " + labelRef + "."));
      } else {
        try {
          value = new BigDecimal(cells.get(1).trim().replace(',', '.'));
          if (value.signum() < 0 || value.compareTo(bareme) > 0) {
            blockingErrors.add(Map.of("line", lineNumber, "message", "Note hors barème (0 à " + bareme + ") pour " + labelRef + "."));
            lineHasError = true;
          }
        } catch (NumberFormatException ignored) {
          blockingErrors.add(Map.of("line", lineNumber, "message", "Note invalide pour " + labelRef + "."));
          lineHasError = true;
        }
      }

      if (!lineHasError && value != null) {
        previewRows.add(Map.of(
            "line", lineNumber,
            "matricule", matricule,
            "nom", nom,
            "prenoms", prenoms,
            "score", value));
      }
    }
    return Map.of(
        "validCount", previewRows.size(),
        "blockingErrors", blockingErrors,
        "warnings", warnings,
        "previewRows", previewRows);
  }

  private String csvCell(Object value) {
    if (value == null) return "";
    String text = String.valueOf(value);
    if (text.contains(";") || text.contains("\"") || text.contains("\n")) {
      return "\"" + text.replace("\"", "\"\"") + "\"";
    }
    return text;
  }

  @PostMapping(value = "/evaluations/{evaluationId}/import", consumes = "multipart/form-data")
  @Transactional
  public Map<String, Object> importGrades(
      @PathVariable UUID departmentId,
      @PathVariable UUID evaluationId,
      @RequestParam UUID campaignId,
      @RequestPart("file") MultipartFile file,
      Authentication authentication) throws IOException, NoSuchAlgorithmException {
    verifyDepartmentAccess(departmentId, authentication);
    if (file.isEmpty() || file.getSize() > MAX_IMPORT_BYTES) {
      throw badRequest("Le fichier CSV doit être non vide et ne pas dépasser 5 Mio.");
    }
    String originalName = file.getOriginalFilename();
    if (originalName == null || !originalName.toLowerCase().endsWith(".csv")) {
      throw badRequest("Seuls les fichiers .csv sont acceptés.");
    }
    var campaign = findCampaign(departmentId, campaignId);
    if (!"OUVERTE".equals(campaign.get("statut"))
        || Instant.now().isBefore((Instant) campaign.get("date_ouverture"))
        || Instant.now().isAfter((Instant) campaign.get("date_fermeture"))) {
      throw conflict("La campagne de notes n’est pas ouverte à cette date.");
    }
    var evaluation = jdbc.query("""
        select ev.id, ev.bareme from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where ev.id = ? and f.departement_id = ?
        """, rs -> rs.next() ? Map.of("id", (UUID) rs.getObject("id"), "bareme", rs.getBigDecimal("bareme")) : null,
        evaluationId, departmentId);
    if (evaluation == null) throw notFound("Évaluation introuvable dans ce département.");
    byte[] bytes = file.getBytes();
    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    UUID actorId = userId(authentication);
    UUID fileId = UUID.randomUUID();
    UUID importId = UUID.randomUUID();
    jdbc.update("""
        insert into fichier_document
          (id, nom_original, nom_stockage, extension, mime_type, taille_octets, empreinte_sha256,
           emplacement_stockage, utilisateur_depot_id, contenu_octets)
        values (?, ?, ?, 'csv', 'text/csv', ?, ?, ?, ?, ?)
        """, fileId, originalName, fileId + ".csv", file.getSize(), digest,
        "postgresql://fichier_document/" + fileId, actorId, bytes);
    jdbc.update("""
        insert into importation (id, fichier_id, evaluation_id, utilisateur_id, campagne_id,
                                statut, numero_version, empreinte_fichier, format_detecte)
        values (?, ?, ?, ?, ?, 'EN_COURS', 1, ?, 'CSV')
        """, importId, fileId, evaluationId, actorId, campaignId, digest);
    int valid = 0;
    int rejected = 0;
    int lineNumber = 0;
    for (String line : new String(bytes, StandardCharsets.UTF_8).replace("\uFEFF", "").split("\\R")) {
      lineNumber++;
      if (line.isBlank() || line.trim().startsWith("#")) continue;
      List<String> cells = parseCsvLine(line);
      if ("matricule".equalsIgnoreCase(cells.isEmpty() ? "" : cells.getFirst().trim())) continue;
      if (lineNumber == 1 && cells.size() >= 2
          && !cells.get(1).trim().matches("-?\\d+(?:[.,]\\d+)?")) continue;
      String matricule = cells.isEmpty() ? "" : cells.getFirst().trim();
      BigDecimal value = null;
      if (cells.size() >= 2) {
        try {
          value = new BigDecimal(cells.get(1).trim().replace(',', '.'));
        } catch (NumberFormatException ignored) {
          value = null;
        }
      }
      UUID studentId = matricule.isBlank() ? null : jdbc.query(
          "select id from etudiant where matricule = ?", rs -> rs.next() ? (UUID) rs.getObject(1) : null, matricule);
      UUID enrollmentCourseId = studentId == null ? null : jdbc.query("""
          select ie.id from inscription_ec ie
          join inscription_pedagogique ip on ip.id = ie.inscription_id
          join affectation_enseignement ae on ae.ue_element_id = ie.ue_element_id
          join evaluation ev on ev.affectation_id = ae.id
          where ip.etudiant_id = ? and ev.id = ? and ip.statut = 'VALIDEE'
          """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, studentId, evaluationId);
      String error = null;
      if (studentId == null) error = "Matricule étudiant inconnu.";
      else if (cells.size() < 2 || value == null) error = "Valeur de note absente ou invalide.";
      else if (value.signum() < 0 || value.compareTo((BigDecimal) evaluation.get("bareme")) > 0)
        error = "La note est hors du barème de l’évaluation.";
      else if (enrollmentCourseId == null) error = "Aucune inscription validée à cet enseignement.";
      Map<String, Object> existingGrade = enrollmentCourseId == null ? null : jdbc.query("""
          select id, valeur, statut_note from note
          where inscription_ec_id = ? and evaluation_id = ? and composante_id is null
          """, rs -> rs.next() ? Map.of(
              "id", (UUID) rs.getObject("id"),
              "value", rs.getBigDecimal("valeur"),
              "status", rs.getString("statut_note")) : null, enrollmentCourseId, evaluationId);
      if (error == null && existingGrade != null && !"REJETEE".equals(existingGrade.get("status"))) {
        error = "Une note existe déjà et ne peut pas être écrasée par un nouvel import.";
      }

      UUID lineId = UUID.randomUUID();
      UUID noteId = null;
      if (error == null) {
        if (existingGrade == null) {
          noteId = UUID.randomUUID();
          jdbc.update("""
              insert into note (id, inscription_ec_id, evaluation_id, valeur, statut_note, source_saisie,
                                utilisateur_saisie_id, ligne_import_id)
              values (?, ?, ?, ?, 'A_VALIDER', 'IMPORT', ?, ?)
              """, noteId, enrollmentCourseId, evaluationId, value, actorId, lineId);
        } else {
          noteId = (UUID) existingGrade.get("id");
          jdbc.update("""
              insert into revision_note
                (note_id, ancienne_valeur, nouvelle_valeur, ancien_statut, nouveau_statut,
                 importation_id, utilisateur_id, motif)
              values (?, ?, ?, ?, 'A_VALIDER', ?, ?, 'Nouvel import après rejet de la soumission précédente')
              """, noteId, existingGrade.get("value"), value, existingGrade.get("status"), importId, actorId);
          jdbc.update("""
              update note set valeur = ?, statut_note = 'A_VALIDER', source_saisie = 'IMPORT',
                              utilisateur_saisie_id = ?, date_saisie = now(), ligne_import_id = ?
              where id = ?
              """, value, actorId, lineId, noteId);
        }
        jdbc.update("""
            insert into ligne_importation (id, import_id, numero_ligne, matricule_brut, etudiant_resolu_id,
                                          valeur_note_lue, statut_ligne, note_creee_id)
            values (?, ?, ?, ?, ?, ?, 'VALIDE', ?)
            """, lineId, importId, lineNumber, matricule, studentId, value, noteId);
        valid++;
      } else {
        jdbc.update("""
            insert into ligne_importation (id, import_id, numero_ligne, matricule_brut, etudiant_resolu_id,
                                          valeur_note_lue, statut_ligne)
            values (?, ?, ?, ?, ?, ?, 'ERREUR')
            """, lineId, importId, lineNumber, matricule, studentId, value);
        jdbc.update("""
            insert into anomalie_import (import_id, ligne_import_id, code_anomalie, gravite, message,
                                         valeur_observee, statut_resolution)
            values (?, ?, 'LIGNE_INVALIDE', 'ERREUR', ?, ?, 'A_TRAITER')
            """, importId, lineId, error, line);
        rejected++;
      }
    }
    if (valid + rejected == 0) throw badRequest("Le CSV ne contient aucune ligne de notes exploitable.");
    String status = rejected == 0 ? "SOUMISE" : "A_CORRIGER";
    jdbc.update("update importation set statut = ? where id = ?", status, importId);
    jdbc.update("""
        insert into rapport_import
          (import_id, nb_lignes_lues, nb_lignes_valides, nb_lignes_erreur, decision_traitement, resume)
        values (?, ?, ?, ?, ?, ?)
        """, importId, valid + rejected, valid, rejected,
        rejected == 0 ? "A_VALIDER" : "A_CORRIGER", "Import CSV départemental");
    audit(actorId, "DEPARTMENT_GRADES_IMPORTED", "importation", importId,
        "Notes importées, en attente de validation académique");
    return Map.of("importId", importId, "status", status, "validLines", valid, "rejectedLines", rejected);
  }

  @GetMapping("/soumissions")
  public List<Map<String, Object>> submissions(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select i.id, i.statut, i.date_depot, i.numero_version, i.campagne_id,
               c.libelle as campagne, ev.libelle as evaluation, ec.code_ec as course_code,
               e.nom || ' ' || e.prenoms as teacher,
               coalesce(r.nb_lignes_lues, 0) as lines_read,
               coalesce(r.nb_lignes_valides, 0) as valid_lines,
               coalesce(r.nb_lignes_erreur, 0) as error_lines
        from importation i
        join evaluation ev on ev.id = i.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join enseignant e on e.id = ae.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        left join campagne_saisie c on c.id = i.campagne_id
        left join lateral (
          select ri.nb_lignes_lues, ri.nb_lignes_valides, ri.nb_lignes_erreur
          from rapport_import ri where ri.import_id = i.id order by ri.date_rapport desc limit 1
        ) r on true
        where f.departement_id = ? and i.archive_le is null
        order by i.date_depot desc
        """, departmentId);
  }

  @PutMapping("/soumissions/{importId}/decision")
  @Transactional
  public Map<String, Object> decideSubmission(
      @PathVariable UUID departmentId,
      @PathVariable UUID importId,
      @RequestBody DecisionCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    String decision = normalize(input.decision());
    if (!List.of("VALIDER", "REJETER").contains(decision)) {
      throw badRequest("La décision doit être VALIDER ou REJETER.");
    }
    var submission = jdbc.query("""
        select i.statut from importation i
        join evaluation ev on ev.id = i.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where i.id = ? and f.departement_id = ?
        """, rs -> rs.next() ? rs.getString("statut") : null, importId, departmentId);
    if (submission == null) throw notFound("Soumission introuvable dans ce département.");
    if (!List.of("SOUMISE", "A_CORRIGER").contains(submission)) {
      throw conflict("Seules les soumissions en attente peuvent être validées ou rejetées.");
    }
    Integer errors = jdbc.queryForObject(
        "select count(*) from ligne_importation where import_id = ? and statut_ligne = 'ERREUR'",
        Integer.class, importId);
    if ("VALIDER".equals(decision) && errors != null && errors > 0) {
      throw conflict("Corrigez les lignes en erreur avant de valider la soumission.");
    }
    String status = "VALIDER".equals(decision) ? "VALIDEE" : "REJETEE";
    UUID actorId = userId(authentication);
    jdbc.update("update importation set statut = ? where id = ?", status, importId);
    jdbc.update("update note set statut_note = ? where ligne_import_id in (select id from ligne_importation where import_id = ?)",
        "VALIDEE".equals(status) ? "VALIDEE" : "REJETEE", importId);
    jdbc.update("""
        insert into validation (objet_type, objet_id, utilisateur_id, decision, commentaire)
        values ('IMPORTATION', ?, ?, ?, ?)
        """, importId, actorId, status, input.comment() == null ? "" : input.comment().trim());
    audit(actorId, "DEPARTMENT_GRADE_SUBMISSION_DECIDED", "importation", importId,
        "Soumission " + status);
    return Map.of("id", importId, "status", status);
  }

  @GetMapping("/planification/options")
  public Map<String, Object> planningOptions(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return Map.of(
        "academicYears", jdbc.queryForList(
            "select id, libelle as label from annee_academique order by date_debut desc"),
        "promotions", jdbc.queryForList("""
            select distinct pr.id, pr.code, pr.libelle as label, pr.annee_id
            from promotion pr
            join programme_pedagogique p on p.classe_id = pr.classe_id
            join filiere f on f.id = p.filiere_id
            where f.departement_id = ? and pr.statut = 'ACTIVE' and p.statut = 'ACTIF'
            order by pr.code
            """, departmentId),
        "teachers", jdbc.queryForList("""
            select distinct e.id, e.matricule_enseignant as code, e.nom, e.prenoms
            from enseignant e join intervention_departement i on i.enseignant_id = e.id
            where i.departement_id = ? and i.statut = 'ACTIVE' and e.statut = 'ACTIF'
              and i.date_debut <= current_date and (i.date_fin is null or i.date_fin >= current_date)
            order by e.nom, e.prenoms
            """, departmentId),
        "courseUnits", jdbc.queryForList("""
            select distinct ec.id, ec.code_ec as code, ec.intitule as label
            from element_constitutif ec join ue_element ue on ue.ec_id = ec.id
            join programme_ue pu on pu.id = ue.programme_ue_id
            join programme_pedagogique p on p.id = pu.programme_id
            join filiere f on f.id = p.filiere_id
            where f.departement_id = ? and p.statut = 'ACTIF' and ec.actif = true
            order by ec.code_ec
            """, departmentId),
        "rooms", jdbc.queryForList("""
            select s.id, s.code_salle as code, s.nom as label, s.capacite as capacity
            from salle s where s.statut = 'DISPONIBLE' order by s.code_salle
            """),
        "timeSlots", jdbc.queryForList("""
            select id, jour_semaine as weekday, heure_debut as starts_at,
                   heure_fin as ends_at, coalesce(libelle, 'Créneau') as label
            from creneau_horaire where actif = true order by jour_semaine, heure_debut
            """));
  }

  @GetMapping("/seances")
  public List<Map<String, Object>> sessions(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select s.id, s.date_seance, s.type_seance, s.statut, c.heure_debut, c.heure_fin,
               ec.code_ec as course_code, ec.intitule as course, pr.libelle as promotion,
               e.nom || ' ' || e.prenoms as teacher, sa.code_salle as room
        from seance_cours s join emploi_temps et on et.id = s.emploi_temps_id
        join creneau_horaire c on c.id = s.creneau_id
        join element_constitutif ec on ec.id = s.element_constitutif_id
        join promotion pr on pr.id = s.promotion_id
        join enseignant e on e.id = s.enseignant_id join salle sa on sa.id = s.salle_id
        where et.departement_id = ? order by s.date_seance, c.heure_debut
        """, departmentId);
  }

  @PutMapping("/seances/{sessionId}/publication")
  @Transactional
  public Map<String, Object> publishSession(
      @PathVariable UUID departmentId,
      @PathVariable UUID sessionId,
      @RequestBody SessionPublicationCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    String next = input == null || input.status() == null
        ? "" : input.status().trim().toUpperCase(Locale.ROOT);
    if (!List.of("CONFIRMEE", "PUBLIEE").contains(next)) {
      throw badRequest("Le statut doit être CONFIRMEE ou PUBLIEE.");
    }
    int updated = jdbc.update("""
        update seance_cours s set statut = ?
        from emploi_temps et
        where s.id = ? and s.emploi_temps_id = et.id
          and et.departement_id = ? and s.statut = 'PLANIFIEE'
        """, next, sessionId, departmentId);
    if (updated != 1) throw notFound("Séance planifiée introuvable dans ce département.");
    audit(userId(authentication), "DEPARTMENT_SESSION_PUBLISHED", "seance_cours", sessionId,
        "Séance rendue visible aux étudiants : " + next);
    return Map.of("id", sessionId, "status", next);
  }

  @PostMapping("/seances")
  @Transactional
  public Map<String, Object> createSession(
      @PathVariable UUID departmentId,
      @RequestBody SessionCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    if (input.academicYearId() == null || input.promotionId() == null || input.teacherId() == null
        || input.courseUnitId() == null || input.roomId() == null || input.timeSlotId() == null
        || input.date() == null) {
      throw badRequest("Année, promotion, enseignant, cours, salle, créneau et date sont requis.");
    }
    requireExists("""
        select count(*) from promotion pr
        join programme_pedagogique p on p.classe_id = pr.classe_id
        join filiere f on f.id = p.filiere_id
        where pr.id = ? and pr.annee_id = ? and f.departement_id = ?
          and pr.statut = 'ACTIVE' and p.statut = 'ACTIF'
        """, "Promotion inactive, hors département ou hors de l’année choisie.",
        input.promotionId(), input.academicYearId(), departmentId);
    requireExists("""
        select count(*) from creneau_horaire
        where id = ? and actif = true and jour_semaine = ?
        """, "La date ne correspond pas au jour de la semaine du créneau.",
        input.timeSlotId(), input.date().getDayOfWeek().getValue());
    var assignment = jdbc.query("""
        select ae.id, ec.id as ec_id
        from affectation_enseignement ae
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        join intervention_departement i on i.enseignant_id = ae.enseignant_id
        where ae.enseignant_id = ? and ae.ue_element_id = ? and ae.statut = 'ACTIVE'
          and ae.date_debut <= ? and (ae.date_fin is null or ae.date_fin >= ?)
          and p.statut = 'ACTIF' and f.departement_id = ? and i.departement_id = ?
          and i.statut = 'ACTIVE' and i.date_debut <= ? and (i.date_fin is null or i.date_fin >= ?)
        """, rs -> rs.next() ? Map.of("id", (UUID) rs.getObject("id"), "ecId", (UUID) rs.getObject("ec_id")) : null,
        input.teacherId(), input.courseUnitId(), input.date(), input.date(), departmentId,
        departmentId, input.date(), input.date());
    if (assignment == null) throw badRequest("L’enseignant n’est pas affecté à cet élément de cours dans le département.");
    var room = jdbc.query("""
        select id, capacite from salle where id = ? and statut = 'DISPONIBLE'
        """, rs -> rs.next() ? Map.of("id", (UUID) rs.getObject("id"), "capacity", rs.getInt("capacite")) : null,
        input.roomId());
    if (room == null) throw badRequest("La salle n’est pas disponible.");
    Integer enrollmentCount = jdbc.queryForObject("""
        select count(*) from inscription_pedagogique
        where promotion_id = ? and statut = 'VALIDEE'
        """, Integer.class, input.promotionId());
    if (enrollmentCount != null && enrollmentCount > (Integer) room.get("capacity")) {
      throw conflict("La capacité de la salle est inférieure à l’effectif inscrit.");
    }
    String[] lockKeys = { "teacher:" + input.teacherId(), "room:" + input.roomId(),
        "promotion:" + input.promotionId() };
    java.util.Arrays.sort(lockKeys);
    for (String lockKey : lockKeys) {
      jdbc.execute((ConnectionCallback<Void>) connection -> {
        try (PreparedStatement statement = connection.prepareStatement(
            "select pg_advisory_xact_lock(hashtextextended(?, 0))")) {
          statement.setString(1, lockKey);
          statement.execute();
        }
        return null;
      });
    }
    Integer conflictCount = jdbc.queryForObject("""
        select count(*) from seance_cours existing
        join emploi_temps et on et.id = existing.emploi_temps_id
        join creneau_horaire old_slot on old_slot.id = existing.creneau_id
        join creneau_horaire new_slot on new_slot.id = ?
        where existing.date_seance = ?
          and existing.statut in ('PLANIFIEE', 'CONFIRMEE', 'PUBLIEE')
          and (existing.salle_id = ? or existing.enseignant_id = ? or existing.promotion_id = ?)
          and old_slot.heure_debut < new_slot.heure_fin
          and old_slot.heure_fin > new_slot.heure_debut
        """, Integer.class, input.timeSlotId(), input.date(), input.roomId(),
        input.teacherId(), input.promotionId());
    if (conflictCount != null && conflictCount > 0) {
      throw conflict("Le créneau chevauche une séance de la salle, de l’enseignant ou de la promotion.");
    }
    String yearLabel = jdbc.queryForObject(
        "select libelle from annee_academique where id = ?", String.class, input.academicYearId());
    String departmentCode = jdbc.queryForObject(
        "select code from departement where id = ?", String.class, departmentId);
    String promotionCode = jdbc.queryForObject(
        "select code from promotion where id = ?", String.class, input.promotionId());
    UUID scheduleId = UUID.randomUUID();
    String reference = "EDT-" + departmentCode + "-" + yearLabel + "-"
        + promotionCode + "-" + scheduleId.toString().substring(0, 8);
    jdbc.update("""
        insert into emploi_temps (id, reference, departement_id, promotion_id, annee_academique_id,
                                  version, date_effet, statut)
        values (?, ?, ?, ?, ?, '1', ?, 'BROUILLON')
        """, scheduleId, reference, departmentId, input.promotionId(), input.academicYearId(), input.date());
    UUID sessionId = UUID.randomUUID();
    jdbc.update("""
        insert into seance_cours (id, emploi_temps_id, affectation_enseignement_id, element_constitutif_id,
                                  promotion_id, enseignant_id, creneau_id, salle_id, date_seance,
                                  type_seance, statut)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANIFIEE')
        """, sessionId, scheduleId, assignment.get("id"), assignment.get("ecId"), input.promotionId(),
        input.teacherId(), input.timeSlotId(), input.roomId(), input.date(),
        input.sessionType() == null || input.sessionType().isBlank() ? "COURS" : normalize(input.sessionType()));
    audit(userId(authentication), "DEPARTMENT_SESSION_CREATED", "seance_cours", sessionId,
        "Séance planifiée avec verrouillage des ressources");
    return Map.of("id", sessionId, "scheduleId", scheduleId, "status", "PLANIFIEE");
  }

  @GetMapping("/demandes")
  public List<Map<String, Object>> requests(
      @PathVariable UUID departmentId, Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return jdbc.queryForList("""
        select d.id, d.reference_unique, d.objet, d.description, d.date_creation,
               d.priorite, d.statut_courant, td.libelle as type_demande,
               e.matricule, e.nom, e.prenoms
        from demande_etudiant d
        join type_demande td on td.id = d.type_demande_id
        join etudiant e on e.id = d.etudiant_id
        where d.departement_id = ? and d.archive_le is null
        order by d.date_creation desc
        """, departmentId);
  }

  @PutMapping("/demandes/{requestId}/statut")
  @Transactional
  public Map<String, Object> changeRequestStatus(
      @PathVariable UUID departmentId,
      @PathVariable UUID requestId,
      @RequestBody RequestStatusCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    String next = normalize(input.status());
    String current = jdbc.query("""
        select statut_courant from demande_etudiant where id = ? and departement_id = ?
        for update
        """, rs -> rs.next() ? rs.getString(1) : null, requestId, departmentId);
    if (current == null) throw notFound("Demande introuvable dans ce département.");
    Map<String, List<String>> allowed = Map.of(
        "SOUMISE", List.of("EN_COURS", "EN_ATTENTE", "ACCEPTEE", "REFUSEE"),
        "EN_COURS", List.of("EN_ATTENTE", "ACCEPTEE", "REFUSEE"),
        "EN_ATTENTE", List.of("EN_COURS", "ACCEPTEE", "REFUSEE"),
        "ACCEPTEE", List.of("CLOTUREE"),
        "REFUSEE", List.of("CLOTUREE"));
    if (!allowed.getOrDefault(current, List.of()).contains(next)) {
      throw conflict("Transition de demande interdite : " + current + " → " + next + ".");
    }
    UUID actorId = userId(authentication);
    jdbc.update("update demande_etudiant set statut_courant = ? where id = ?", next, requestId);
    jdbc.update("""
        insert into historique_statut_demande (demande_id, ancien_statut, nouveau_statut, auteur_id, motif)
        values (?, ?, ?, ?, ?)
        """, requestId, current, next, actorId, input.reason());
    UUID studentUserId = jdbc.queryForObject("""
        select u.id from demande_etudiant d
        join utilisateur u on u.etudiant_id = d.etudiant_id and u.statut = 'ACTIF'
        where d.id = ?
        """, UUID.class, requestId);
    var reqInfo = jdbc.queryForMap(
        "select reference_unique, objet from demande_etudiant where id = ?", requestId);
    String requestReference = String.valueOf(reqInfo.get("reference_unique"));
    String requestSubject = String.valueOf(reqInfo.get("objet"));
    jdbc.update("""
        insert into notification (destinataire_id, demande_id, canal, contenu, statut)
        values (?, ?, 'PORTAIL', ?, 'NON_LUE')
        """, studentUserId, requestId,
        "Demande " + requestReference + " (« " + requestSubject + " ») : statut passé à " + next + ".");
    audit(actorId, "DEPARTMENT_REQUEST_STATUS_CHANGED", "demande_etudiant", requestId,
        requestReference + " (" + requestSubject + ") : " + current + " → " + next);
    return Map.of("id", requestId, "reference", requestReference, "subject", requestSubject, "status", next);
  }

  @GetMapping("/rapports")
  public Map<String, Object> reports(
      @PathVariable UUID departmentId,
      @RequestParam(required = false) UUID academicYearId,
      @RequestParam(required = false) UUID semesterId,
      @RequestParam(required = false) UUID filiereId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    return buildReport(departmentId, academicYearId, semesterId, filiereId);
  }

  @PostMapping("/rapports/archives")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public Map<String, Object> archiveReport(
      @PathVariable UUID departmentId,
      @RequestBody(required = false) ArchiveReportCommand input,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    UUID academicYearId = input == null ? null : input.academicYearId();
    UUID semesterId = input == null ? null : input.semesterId();
    UUID filiereId = input == null ? null : input.filiereId();
    Map<String, Object> snapshot = buildReport(departmentId, academicYearId, semesterId, filiereId);

    String yearLabel = academicYearId == null ? "Toutes années" : jdbc.query(
        "select libelle from annee_academique where id = ?",
        rs -> rs.next() ? rs.getString(1) : "Année", academicYearId);
    String semLabel = semesterId == null ? "Tous semestres" : jdbc.query(
        "select libelle from semestre where id = ?",
        rs -> rs.next() ? rs.getString(1) : "Semestre", semesterId);
    String filiereLabel = filiereId == null ? "Toutes filières" : jdbc.query(
        "select code from filiere where id = ?",
        rs -> rs.next() ? rs.getString(1) : "Filière", filiereId);
    String periodLabel = yearLabel + " · " + semLabel + " · " + filiereLabel;

    String rawTitle = input == null || input.title() == null ? "" : input.title().trim();
    String title = rawTitle.isBlank() ? "Bilan départemental — " + periodLabel : rawTitle;
    if (title.length() > 200) title = title.substring(0, 200);

    var versionSql = new StringBuilder("""
        select coalesce(max(version_num), 0) from rapport_departement
        where departement_id = ?
        """);
    var versionParams = new ArrayList<Object>();
    versionParams.add(departmentId);
    if (academicYearId != null) {
      versionSql.append(" and annee_id = ? ");
      versionParams.add(academicYearId);
    } else {
      versionSql.append(" and annee_id is null ");
    }
    if (semesterId != null) {
      versionSql.append(" and semestre_id = ? ");
      versionParams.add(semesterId);
    } else {
      versionSql.append(" and semestre_id is null ");
    }
    if (filiereId != null) {
      versionSql.append(" and filiere_id = ? ");
      versionParams.add(filiereId);
    } else {
      versionSql.append(" and filiere_id is null ");
    }
    Integer maxVer = jdbc.queryForObject(versionSql.toString(), Integer.class, versionParams.toArray());
    int versionNum = (maxVer == null ? 0 : maxVer) + 1;

    UUID reportId = UUID.randomUUID();
    UUID actorId = userId(authentication);
    String json = objectMapper.writeValueAsString(snapshot);
    jdbc.update("""
        insert into rapport_departement
          (id, departement_id, titre, annee_id, semestre_id, filiere_id, periode_libelle,
           version_num, genere_par_id, donnees_json)
        values (?, ?, ?, ?, ?, ?, ?, ?, ?, cast(? as jsonb))
        """, reportId, departmentId, title, academicYearId, semesterId, filiereId, periodLabel,
        versionNum, actorId, json);
    audit(actorId, "REPORT_ARCHIVED", "rapport_departement", reportId,
        title + " (v" + versionNum + ")");
    return Map.of(
        "id", reportId,
        "titre", title,
        "version_num", versionNum,
        "periode_libelle", periodLabel);
  }

  @GetMapping("/rapports/archives")
  public List<Map<String, Object>> archivedReports(
      @PathVariable UUID departmentId,
      @RequestParam(required = false) UUID academicYearId,
      @RequestParam(required = false) UUID semesterId,
      @RequestParam(required = false) UUID filiereId,
      @RequestParam(required = false, defaultValue = "TOUTES") String periode,
      @RequestParam(required = false) LocalDate dateDebut,
      @RequestParam(required = false) LocalDate dateFin,
      @RequestParam(required = false, defaultValue = "") String q,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var sql = new StringBuilder("""
        select r.id, r.titre, r.annee_id, aa.libelle as annee_libelle,
               r.semestre_id, s.libelle as semestre_libelle,
               r.filiere_id, f.code as filiere_code,
               r.periode_libelle, r.version_num, r.date_generation, r.archive_le,
               coalesce(u.login, '—') as author_login,
               coalesce((r.donnees_json ->> 'gradeCompletionRate')::int, 0) as grade_completion_rate,
               coalesce((r.donnees_json ->> 'deliberationSuccessRate')::int, 0) as deliberation_success_rate
        from rapport_departement r
        left join annee_academique aa on aa.id = r.annee_id
        left join semestre s on s.id = r.semestre_id
        left join filiere f on f.id = r.filiere_id
        left join utilisateur u on u.id = r.genere_par_id
        where r.departement_id = ?
        """);
    var params = new ArrayList<Object>();
    params.add(departmentId);
    if (academicYearId != null) {
      sql.append(" and r.annee_id = ? ");
      params.add(academicYearId);
    }
    if (semesterId != null) {
      sql.append(" and r.semestre_id = ? ");
      params.add(semesterId);
    }
    if (filiereId != null) {
      sql.append(" and r.filiere_id = ? ");
      params.add(filiereId);
    }

    ZoneId zone = ZoneId.systemDefault();
    LocalDate today = LocalDate.now(zone);
    Instant fromTs = null;
    Instant toTs = null;
    switch (normalize(periode)) {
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
        // TOUTES
      }
    }
    if (fromTs != null) {
      sql.append(" and r.date_generation >= ? ");
      params.add(Timestamp.from(fromTs));
    }
    if (toTs != null) {
      sql.append(" and r.date_generation < ? ");
      params.add(Timestamp.from(toTs));
    }
    if (q != null && !q.isBlank()) {
      String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
      sql.append(" and (lower(r.titre) like ? or lower(coalesce(r.periode_libelle, '')) like ? or lower(coalesce(u.login, '')) like ?) ");
      params.add(pattern);
      params.add(pattern);
      params.add(pattern);
    }
    sql.append(" order by r.date_generation desc ");
    return jdbc.queryForList(sql.toString(), params.toArray());
  }

  @GetMapping("/rapports/archives/{reportId}")
  public Map<String, Object> archivedReportDetail(
      @PathVariable UUID departmentId,
      @PathVariable UUID reportId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var rows = jdbc.queryForList("""
        select r.id, r.titre, r.periode_libelle, r.version_num, r.date_generation,
               coalesce(u.login, '—') as author_login,
               r.donnees_json::text as donnees_json
        from rapport_departement r
        left join utilisateur u on u.id = r.genere_par_id
        where r.id = ? and r.departement_id = ?
        """, reportId, departmentId);
    if (rows.isEmpty()) throw notFound("Rapport archivé introuvable dans ce département.");
    var row = rows.getFirst();
    Map<?, ?> parsed = objectMapper.readValue(String.valueOf(row.get("donnees_json")), Map.class);
    return Map.of(
        "id", row.get("id"),
        "titre", row.get("titre"),
        "periode_libelle", row.get("periode_libelle"),
        "version_num", row.get("version_num"),
        "date_generation", row.get("date_generation"),
        "author_login", row.get("author_login"),
        "report", parsed);
  }

  public record ArchiveReportCommand(String title, UUID academicYearId, UUID semesterId, UUID filiereId) {}

  private Map<String, Object> buildReport(
      UUID departmentId, UUID academicYearId, UUID semesterId, UUID filiereId) {
    Map<String, Object> report = new LinkedHashMap<>();
    report.put("generatedAt", Instant.now());
    report.put("department", jdbc.queryForMap(
        "select id, code, libelle as label from departement where id = ?", departmentId));
    report.put("students", count("""
        select count(distinct ip.etudiant_id) from inscription_pedagogique ip
        join programme_pedagogique p on p.id = ip.programme_id
        join filiere f on f.id = p.filiere_id where f.departement_id = ?
        """, departmentId));
    report.put("validatedEnrollments", count("""
        select count(*) from inscription_pedagogique ip
        join programme_pedagogique p on p.id = ip.programme_id
        join filiere f on f.id = p.filiere_id
        where f.departement_id = ? and ip.statut = 'VALIDEE'
        """, departmentId));
    report.put("activeTeachers", count("""
        select count(distinct enseignant_id) from intervention_departement
        where departement_id = ? and statut = 'ACTIVE'
          and date_debut <= current_date and (date_fin is null or date_fin >= current_date)
        """, departmentId));
    report.put("activePrograms", count("""
        select count(*) from programme_pedagogique p join filiere f on f.id = p.filiere_id
        where f.departement_id = ? and p.statut = 'ACTIF'
        """, departmentId));
    report.put("plannedSessions", count("""
        select count(*) from seance_cours s join emploi_temps et on et.id = s.emploi_temps_id
        where et.departement_id = ? and s.statut = 'PLANIFIEE' and s.date_seance >= current_date
        """, departmentId));
    report.put("openRequests", count("""
        select count(*) from demande_etudiant
        where departement_id = ? and archive_le is null and statut_courant in ('SOUMISE', 'EN_COURS', 'EN_ATTENTE')
        """, departmentId));
    report.put("gradeSubmissionsPending", count("""
        select count(*) from importation i
        join evaluation ev on ev.id = i.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where f.departement_id = ? and i.archive_le is null and i.statut in ('SOUMISE', 'A_CORRIGER')
        """, departmentId));

    var academicYears = jdbc.queryForList("""
        select aa.id, aa.libelle as label
        from annee_academique aa
        where exists (
          select 1
          from semestre s
          join unite_enseignement unite on unite.semestre_id = s.id
          join programme_ue pu on pu.ue_id = unite.id
          join programme_pedagogique p on p.id = pu.programme_id and p.statut = 'ACTIF'
          join filiere f on f.id = p.filiere_id
          where s.annee_id = aa.id and f.departement_id = ?
        ) or exists (
          select 1 from deliberation d where d.annee_id = aa.id and d.departement_id = ?
        )
        order by aa.date_debut desc
        """, departmentId, departmentId);
    var semesters = jdbc.queryForList("""
        select distinct s.id, s.code, s.libelle as label, s.ordre
        from semestre s
        where exists (
          select 1
          from unite_enseignement unite
          join programme_ue pu on pu.ue_id = unite.id
          join programme_pedagogique p on p.id = pu.programme_id and p.statut = 'ACTIF'
          join filiere f on f.id = p.filiere_id
          where unite.semestre_id = s.id and f.departement_id = ?
        ) or exists (
          select 1 from deliberation d where d.semestre_id = s.id and d.departement_id = ?
        )
        order by s.ordre
        """, departmentId, departmentId);
    var filieres = jdbc.queryForList(
        "select id, code, libelle as label from filiere where departement_id = ? order by libelle",
        departmentId);
    report.put("filterOptions", Map.of(
        "academicYears", academicYears,
        "semesters", semesters,
        "filieres", filieres));

    var progressSql = new StringBuilder("""
        select ec.code_ec,
               ec.intitule as course_title,
               e.nom || ' ' || e.prenoms as teacher_name,
               f.code as filiere_code,
               s.libelle as semester_label,
               count(distinct ev.id) as evaluations_count,
               count(distinct ie.id) * count(distinct ev.id) as expected_grades,
               count(distinct case when n.id is not null and n.statut_note <> 'REJETEE' then n.id end) as entered_grades,
               count(distinct case when n.statut_note = 'VALIDEE' then n.id end) as validated_grades
        from affectation_enseignement ae
        join enseignant e on e.id = ae.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join unite_enseignement unite on unite.id = pu.ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        left join semestre s on s.id = unite.semestre_id
        left join evaluation ev on ev.affectation_id = ae.id
        left join inscription_pedagogique ip on ip.programme_id = p.id and ip.statut = 'VALIDEE'
        left join promotion pr on pr.id = ip.promotion_id
        """);
    var progressParams = new ArrayList<Object>();
    if (academicYearId != null) {
      progressSql.append(" and pr.annee_id = ? ");
      progressParams.add(academicYearId);
    }
    progressSql.append("""
        left join inscription_ec ie on ie.inscription_id = ip.id
          and ie.ue_element_id = ue.id and ie.statut in ('INSCRIT', 'INSCRITE', 'VALIDEE')
        left join note n on n.evaluation_id = ev.id and n.inscription_ec_id = ie.id and n.composante_id is null
        where f.departement_id = ?
          and ae.statut = 'ACTIVE'
        """);
    progressParams.add(departmentId);
    if (academicYearId != null) {
      progressSql.append(" and s.annee_id = ? ");
      progressParams.add(academicYearId);
    }
    if (semesterId != null) {
      progressSql.append(" and unite.semestre_id = ? ");
      progressParams.add(semesterId);
    }
    if (filiereId != null) {
      progressSql.append(" and f.id = ? ");
      progressParams.add(filiereId);
    }
    progressSql.append("""
        group by ec.code_ec, ec.intitule, e.nom, e.prenoms, f.code, s.libelle
        order by ec.code_ec, teacher_name
        """);
    var courseProgress = jdbc.queryForList(progressSql.toString(), progressParams.toArray());

    long totalExpectedGrades = 0;
    long totalValidatedGrades = 0;
    for (var row : courseProgress) {
      long exp = ((Number) row.get("expected_grades")).longValue();
      long val = ((Number) row.get("validated_grades")).longValue();
      totalExpectedGrades += exp;
      totalValidatedGrades += val;
      int rate = exp > 0 ? (int) Math.min(100, Math.round((val * 100.0) / exp)) : 0;
      row.put("completion_rate", rate);
    }
    report.put("courseProgress", courseProgress);
    report.put("gradeCompletionRate", totalExpectedGrades > 0
        ? (int) Math.min(100, Math.round((totalValidatedGrades * 100.0) / totalExpectedGrades))
        : 0);

    var delibSql = new StringBuilder("""
        select d.id,
               aa.libelle as academic_year,
               coalesce(s.libelle, 'Semestre') as semester_label,
               coalesce(d.type_session, 'NORMALE') as session_type,
               d.statut as status,
               d.date_deliberation,
               count(distinct dd.id) as total_students,
               count(distinct case when upper(dd.decision) in ('ADMIS', 'VALIDE', 'VALIDEE', 'COMPENSE') then dd.id end) as validated_students,
               count(distinct case when upper(dd.decision) in ('AJOURNE', 'RATTRAPAGE', 'NON_VALIDE') then dd.id end) as retake_students
        from deliberation d
        join annee_academique aa on aa.id = d.annee_id
        left join semestre s on s.id = d.semestre_id
        left join decision_deliberation dd on dd.deliberation_id = d.id
        left join inscription_pedagogique ip on ip.id = dd.inscription_id
        left join programme_pedagogique p on p.id = ip.programme_id
        left join filiere f on f.id = p.filiere_id
        where d.departement_id = ?
        """);
    var delibParams = new ArrayList<Object>();
    delibParams.add(departmentId);
    if (academicYearId != null) {
      delibSql.append(" and d.annee_id = ? ");
      delibParams.add(academicYearId);
    }
    if (semesterId != null) {
      delibSql.append(" and d.semestre_id = ? ");
      delibParams.add(semesterId);
    }
    if (filiereId != null) {
      delibSql.append(" and (f.id = ? or dd.id is null) ");
      delibParams.add(filiereId);
    }
    delibSql.append("""
        group by d.id, aa.libelle, s.libelle, d.type_session, d.statut, d.date_deliberation
        order by d.date_deliberation desc
        """);
    var deliberationsSummary = jdbc.queryForList(delibSql.toString(), delibParams.toArray());

    long totalDelibStudents = 0;
    long totalValidatedStudents = 0;
    for (var row : deliberationsSummary) {
      long tot = ((Number) row.get("total_students")).longValue();
      long val = ((Number) row.get("validated_students")).longValue();
      totalDelibStudents += tot;
      totalValidatedStudents += val;
      row.put("success_rate", tot > 0 ? (int) Math.round((val * 100.0) / tot) : 0);
    }
    report.put("deliberationsSummary", deliberationsSummary);
    report.put("deliberationSuccessRate", totalDelibStudents > 0
        ? (int) Math.round((totalValidatedStudents * 100.0) / totalDelibStudents)
        : 0);

    long reqTotal = count("select count(*) from demande_etudiant where departement_id = ?", departmentId);
    long reqResolved = count("""
        select count(*) from demande_etudiant
        where departement_id = ? and statut_courant in ('ACCEPTEE', 'REFUSEE', 'CLOTUREE')
        """, departmentId);
    long reqOpen = count("""
        select count(*) from demande_etudiant
        where departement_id = ? and archive_le is null and statut_courant in ('SOUMISE', 'EN_COURS', 'EN_ATTENTE')
        """, departmentId);
    long appealsTotal = count("""
        select count(*) from reclamation_note r
        join deliberation d on d.id = r.deliberation_id
        where d.departement_id = ?
        """, departmentId);
    long appealsPending = count("""
        select count(*) from reclamation_note r
        join deliberation d on d.id = r.deliberation_id
        where d.departement_id = ? and r.statut = 'SOUMISE'
        """, departmentId);
    long appealsAccepted = count("""
        select count(*) from reclamation_note r
        join deliberation d on d.id = r.deliberation_id
        where d.departement_id = ? and r.statut = 'ACCEPTEE'
        """, departmentId);
    long appealsRejected = count("""
        select count(*) from reclamation_note r
        join deliberation d on d.id = r.deliberation_id
        where d.departement_id = ? and r.statut = 'REJETEE'
        """, departmentId);

    report.put("requestsSummary", Map.of(
        "total", reqTotal,
        "open", reqOpen,
        "resolved", reqResolved,
        "resolutionRate", reqTotal > 0 ? (int) Math.round((reqResolved * 100.0) / reqTotal) : 0));
    report.put("appealsSummary", Map.of(
        "total", appealsTotal,
        "pending", appealsPending,
        "accepted", appealsAccepted,
        "rejected", appealsRejected));

    return report;
  }

  @PutMapping("/campagnes/{campaignId}/archivage")
  @Transactional
  public Map<String, Object> archiveCampaign(
      @PathVariable UUID departmentId,
      @PathVariable UUID campaignId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var campaign = findCampaign(departmentId, campaignId);
    if (campaign == null) throw notFound("Campagne introuvable dans ce département.");
    if (!"FERMEE".equals(campaign.get("statut"))) {
      throw conflict("Fermez d’abord la campagne avant de l’archiver.");
    }
    UUID actorId = userId(authentication);
    int updated = jdbc.update(
        "update campagne_saisie set archive_le = now(), archive_par_id = ? where id = ? and archive_le is null",
        actorId, campaignId);
    if (updated != 1) throw notFound("Campagne introuvable ou déjà archivée.");
    audit(actorId, "CAMPAIGN_ARCHIVED", "campagne_saisie", campaignId, "Campagne archivée : " + campaign.get("libelle"));
    return Map.of("id", campaignId, "archived", true);
  }

  @PutMapping("/campagnes/{campaignId}/restauration")
  @Transactional
  public Map<String, Object> restoreCampaign(
      @PathVariable UUID departmentId,
      @PathVariable UUID campaignId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var campaign = findCampaign(departmentId, campaignId);
    if (campaign == null) throw notFound("Campagne introuvable dans ce département.");
    UUID actorId = userId(authentication);
    int updated = jdbc.update(
        "update campagne_saisie set archive_le = null, archive_par_id = null where id = ? and archive_le is not null",
        campaignId);
    if (updated != 1) throw notFound("Campagne archivée introuvable.");
    audit(actorId, "CAMPAIGN_RESTORED", "campagne_saisie", campaignId, "Campagne restaurée : " + campaign.get("libelle"));
    return Map.of("id", campaignId, "archived", false);
  }

  @PutMapping("/soumissions/{importId}/archivage")
  @Transactional
  public Map<String, Object> archiveImport(
      @PathVariable UUID departmentId,
      @PathVariable UUID importId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    var status = jdbc.query("""
        select i.statut from importation i
        join evaluation ev on ev.id = i.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where i.id = ? and f.departement_id = ? and i.archive_le is null
        """, rs -> rs.next() ? rs.getString("statut") : null, importId, departmentId);
    if (status == null) throw notFound("Import introuvable ou déjà archivé.");
    if (!List.of("VALIDEE", "REJETEE").contains(status)) {
      throw conflict("Seul un import validé ou rejeté peut être archivé.");
    }
    UUID actorId = userId(authentication);
    jdbc.update("update importation set archive_le = now(), archive_par_id = ? where id = ?", actorId, importId);
    audit(actorId, "IMPORT_ARCHIVED", "importation", importId, "Import archivé (" + status + ")");
    return Map.of("id", importId, "archived", true);
  }

  @PutMapping("/soumissions/{importId}/restauration")
  @Transactional
  public Map<String, Object> restoreImport(
      @PathVariable UUID departmentId,
      @PathVariable UUID importId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    UUID actorId = userId(authentication);
    int updated = jdbc.update("""
        update importation i
        set archive_le = null, archive_par_id = null
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        where i.id = ? and ev.id = i.evaluation_id
          and f.departement_id = ? and i.archive_le is not null
        """, importId, departmentId);
    if (updated != 1) throw notFound("Import archivé introuvable.");
    audit(actorId, "IMPORT_RESTORED", "importation", importId, "Import restauré depuis les archives");
    return Map.of("id", importId, "archived", false);
  }

  @PutMapping("/demandes/{requestId}/archivage")
  @Transactional
  public Map<String, Object> archiveRequest(
      @PathVariable UUID departmentId,
      @PathVariable UUID requestId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    String current = jdbc.query("""
        select statut_courant from demande_etudiant
        where id = ? and departement_id = ? and archive_le is null
        for update
        """, rs -> rs.next() ? rs.getString(1) : null, requestId, departmentId);
    if (current == null) throw notFound("Demande introuvable ou déjà archivée.");
    if (!List.of("CLOTUREE", "ACCEPTEE", "REFUSEE").contains(current)) {
      throw conflict("Clôturez ou traitez d’abord cette demande avant de l’archiver.");
    }
    UUID actorId = userId(authentication);
    jdbc.update("update demande_etudiant set archive_le = now(), archive_par_id = ? where id = ?", actorId, requestId);
    audit(actorId, "REQUEST_ARCHIVED", "demande_etudiant", requestId, "Demande archivée (" + current + ")");
    return Map.of("id", requestId, "archived", true);
  }

  @PutMapping("/demandes/{requestId}/restauration")
  @Transactional
  public Map<String, Object> restoreRequest(
      @PathVariable UUID departmentId,
      @PathVariable UUID requestId,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    UUID actorId = userId(authentication);
    int updated = jdbc.update("""
        update demande_etudiant set archive_le = null, archive_par_id = null
        where id = ? and departement_id = ? and archive_le is not null
        """, requestId, departmentId);
    if (updated != 1) throw notFound("Demande archivée introuvable.");
    audit(actorId, "REQUEST_RESTORED", "demande_etudiant", requestId, "Demande restaurée depuis les archives");
    return Map.of("id", requestId, "archived", false);
  }

  @GetMapping("/archives")
  public Map<String, Object> archives(
      @PathVariable UUID departmentId,
      @RequestParam(required = false, defaultValue = "TOUS") String type,
      @RequestParam(required = false, defaultValue = "TOUTES") String periode,
      @RequestParam(required = false, defaultValue = "ACTION") String dateCible,
      @RequestParam(required = false) LocalDate dateDebut,
      @RequestParam(required = false) LocalDate dateFin,
      @RequestParam(required = false, defaultValue = "") String q,
      Authentication authentication) {
    verifyDepartmentAccess(departmentId, authentication);
    String normalizedType = normalize(type);
    String normalizedPeriode = normalize(periode);
    String normalizedDateField = "ARCHIVAGE".equals(normalize(dateCible)) ? "archived_at" : "created_at";
    String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

    ZoneId zone = ZoneId.systemDefault();
    LocalDate today = LocalDate.now(zone);
    Instant fromTs = null;
    Instant toTs = null;
    switch (normalizedPeriode) {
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

    List<Map<String, Object>> all = jdbc.queryForList("""
        select 'ANNONCE' as type,
               'Annonce' as type_label,
               a.id,
               a.titre as title,
               coalesce(left(a.contenu, 140), '') as subtitle,
               a.statut as status,
               a.date_creation as created_at,
               a.archive_le as archived_at,
               coalesce(u.login, '—') as archived_by
        from annonce a
        left join utilisateur u on u.id = a.archive_par_id
        where a.departement_id = ? and a.archive_le is not null

        union all

        select 'AUTORISATION' as type,
               'Autorisation temporaire' as type_label,
               ac.id,
               ec.code_ec || ' · ' || ev.libelle as title,
               e.nom || ' ' || e.prenoms || ' — ' || ac.motif as subtitle,
               case when ac.date_fermeture is not null then 'FERMEE' else 'EXPIREE' end as status,
               ac.date_debut as created_at,
               ac.archive_le as archived_at,
               coalesce(u.login, '—') as archived_by
        from autorisation_correction_enseignant ac
        join evaluation ev on ev.id = ac.evaluation_id
        join enseignant e on e.id = ac.enseignant_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        left join utilisateur u on u.id = ac.archive_par_id
        where f.departement_id = ? and ac.archive_le is not null

        union all

        select 'CAMPAGNE' as type,
               'Campagne de notes' as type_label,
               c.id,
               c.libelle as title,
               'Année ' || aa.libelle as subtitle,
               c.statut as status,
               c.date_ouverture as created_at,
               c.archive_le as archived_at,
               coalesce(u.login, '—') as archived_by
        from campagne_saisie c
        join annee_academique aa on aa.id = c.annee_id
        left join utilisateur u on u.id = c.archive_par_id
        where c.archive_le is not null
          and (c.perimetre_json ->> 'departmentId' = ?
               or exists (
                 select 1 from importation i
                 join evaluation ev on ev.id = i.evaluation_id
                 join affectation_enseignement ae on ae.id = ev.affectation_id
                 join ue_element ue on ue.id = ae.ue_element_id
                 join programme_ue pu on pu.id = ue.programme_ue_id
                 join programme_pedagogique p on p.id = pu.programme_id
                 join filiere f on f.id = p.filiere_id
                 where i.campagne_id = c.id and f.departement_id = ?
               ))

        union all

        select 'IMPORT' as type,
               'Import de notes' as type_label,
               i.id,
               ec.code_ec || ' · ' || ev.libelle as title,
               coalesce(c.libelle, 'Hors campagne') || ' — ' || e.nom || ' ' || e.prenoms as subtitle,
               i.statut as status,
               i.date_depot as created_at,
               i.archive_le as archived_at,
               coalesce(u.login, '—') as archived_by
        from importation i
        join evaluation ev on ev.id = i.evaluation_id
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join enseignant e on e.id = ae.enseignant_id
        join ue_element ue on ue.id = ae.ue_element_id
        join element_constitutif ec on ec.id = ue.ec_id
        join programme_ue pu on pu.id = ue.programme_ue_id
        join programme_pedagogique p on p.id = pu.programme_id
        join filiere f on f.id = p.filiere_id
        left join campagne_saisie c on c.id = i.campagne_id
        left join utilisateur u on u.id = i.archive_par_id
        where f.departement_id = ? and i.archive_le is not null

        union all

        select 'DEMANDE' as type,
               'Demande étudiante' as type_label,
               d.id,
               d.reference_unique || ' · ' || d.objet as title,
               et.prenoms || ' ' || et.nom || ' (' || et.matricule || ')' as subtitle,
               d.statut_courant as status,
               d.date_creation as created_at,
               d.archive_le as archived_at,
               coalesce(u.login, '—') as archived_by
        from demande_etudiant d
        join etudiant et on et.id = d.etudiant_id
        left join utilisateur u on u.id = d.archive_par_id
        where d.departement_id = ? and d.archive_le is not null
        """,
        departmentId,
        departmentId,
        departmentId.toString(),
        departmentId,
        departmentId,
        departmentId);

    Map<String, Integer> countsByType = new LinkedHashMap<>();
    countsByType.put("TOUS", 0);
    countsByType.put("ANNONCE", 0);
    countsByType.put("AUTORISATION", 0);
    countsByType.put("CAMPAGNE", 0);
    countsByType.put("IMPORT", 0);
    countsByType.put("DEMANDE", 0);

    List<Map<String, Object>> filtered = new ArrayList<>();
    Instant finalFrom = fromTs;
    Instant finalTo = toTs;
    all.stream()
        .sorted((a, b) -> ((Timestamp) b.get("archived_at")).compareTo((Timestamp) a.get("archived_at")))
        .filter(item -> {
          Instant targetDate = ((Timestamp) item.get(normalizedDateField)).toInstant();
          if (finalFrom != null && targetDate.isBefore(finalFrom)) return false;
          if (finalTo != null && !targetDate.isBefore(finalTo)) return false;
          if (!search.isBlank()) {
            String hay = (String.valueOf(item.get("title")) + " "
                + String.valueOf(item.get("subtitle")) + " "
                + String.valueOf(item.get("archived_by")) + " "
                + String.valueOf(item.get("type_label"))).toLowerCase(Locale.ROOT);
            if (!hay.contains(search)) return false;
          }
          return true;
        })
        .forEach(item -> {
          String itemType = String.valueOf(item.get("type"));
          countsByType.put("TOUS", countsByType.get("TOUS") + 1);
          countsByType.computeIfPresent(itemType, (k, v) -> v + 1);
          if ("TOUS".equals(normalizedType) || normalizedType.equals(itemType)) {
            filtered.add(item);
          }
        });

    return Map.of(
        "items", filtered,
        "countsByType", countsByType);
  }

  private Map<String, Object> findCampaign(UUID departmentId, UUID campaignId) {
    return jdbc.query("""
        select id, libelle, annee_id, statut, date_ouverture, date_fermeture
        from campagne_saisie
        where id = ? and perimetre_json ->> 'departmentId' = ?
        """, rs -> rs.next() ? Map.of(
            "id", (UUID) rs.getObject("id"),
            "libelle", rs.getString("libelle"),
            "annee_id", (UUID) rs.getObject("annee_id"),
            "statut", rs.getString("statut"),
            "date_ouverture", rs.getTimestamp("date_ouverture").toInstant(),
            "date_fermeture", rs.getTimestamp("date_fermeture").toInstant()) : null,
        campaignId, departmentId.toString());
  }

  private void verifyDepartmentAccess(UUID departmentId, Authentication authentication) {
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    if (authentication.getAuthorities().stream()
        .anyMatch(authority -> "ADMIN".equals(authority.getAuthority()))) return;
    Integer permitted = jdbc.queryForObject("""
        select count(*) from responsabilite_departement rd
        join utilisateur u on u.id = rd.utilisateur_id
        where u.login = ? and rd.departement_id = ? and rd.statut = 'ACTIVE'
          and rd.date_debut <= current_date and (rd.date_fin is null or rd.date_fin >= current_date)
        """, Integer.class, authentication.getName(), departmentId);
    if (permitted == null || permitted == 0) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN,
          "Accès non autorisé à ce département.");
    }
  }

  private UUID userId(Authentication authentication) {
    return jdbc.query("select id from utilisateur where login = ?",
        rs -> rs.next() ? (UUID) rs.getObject(1) : null, authentication.getName());
  }

  private void audit(UUID actorId, String action, String objectType, UUID objectId, String reason) {
    jdbc.update("""
        insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
        values (?, ?, ?, ?, ?)
        """, actorId, action, objectType, objectId, reason);
  }

  private long count(String sql, UUID departmentId) {
    Long value = jdbc.queryForObject(sql, Long.class, departmentId);
    return value == null ? 0 : value;
  }

  private void requireExists(String sql, String message, Object... args) {
    Integer value = jdbc.queryForObject(sql, Integer.class, args);
    if (value == null || value == 0) throw badRequest(message);
  }

  private List<String> parseCsvLine(String line) {
    List<String> cells = new ArrayList<>();
    StringBuilder cell = new StringBuilder();
    boolean quoted = false;
    char delimiter = line.indexOf(';') >= 0 ? ';' : ',';
    for (int i = 0; i < line.length(); i++) {
      char current = line.charAt(i);
      if (current == '"') {
        if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
          cell.append('"');
          i++;
        } else {
          quoted = !quoted;
        }
      } else if (current == delimiter && !quoted) {
        cells.add(cell.toString());
        cell.setLength(0);
      } else {
        cell.append(current);
      }
    }
    if (quoted) return List.of();
    cells.add(cell.toString());
    return cells;
  }

  private String normalize(String value) {
    return value == null ? "" : value.trim().toUpperCase();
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

  public record CampaignCommand(String label, UUID academicYearId, Instant opensAt, Instant closesAt) {}
  public record EvaluationCommand(
      UUID assignmentId, UUID typeId, String title, Instant date, BigDecimal scale, String session) {}
  public record CourseBundleCommand(UUID assignmentId, Instant date, String session) {}
  public record StatusCommand(String status) {}
  public record DecisionCommand(String decision, String comment) {}
  public record SessionCommand(
      UUID academicYearId, UUID promotionId, UUID teacherId, UUID courseUnitId, UUID roomId,
      UUID timeSlotId, LocalDate date, String sessionType) {}
  public record RequestStatusCommand(String status, String reason) {}
  public record SessionPublicationCommand(String status) {}
}
