package ml.eniabt.si.admin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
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

/** Administrative CRUD gateway. Table names and column names are whitelisted from PostgreSQL metadata. */
@RestController
@RequestMapping("/api/admin")
public class AdministrationController {
  private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");
  private static final Set<String> RESOURCES = Set.of(
      "etablissement", "departement", "annee_academique", "semestre", "domaine", "mention", "filiere", "specialite", "parcours", "classe", "promotion", "programme_pedagogique",
      "unite_enseignement", "element_constitutif", "programme_ue", "ue_element", "etudiant", "inscription_pedagogique", "inscription_ec", "alias_ec",
      "enseignant", "utilisateur", "role", "utilisateur_role", "responsabilite_pedagogique", "intervention_departement", "responsabilite_departement",
      "type_salle", "salle", "equipement", "salle_equipement", "affectation_salle_departement", "creneau_horaire", "affectation_enseignement", "emploi_temps", "seance_cours", "indisponibilite", "reservation_salle", "regle_planification",
      "type_evaluation", "evaluation", "composante_evaluation", "note", "regle_calcul", "resultat_ec", "tentative_evaluation", "resultat_ue", "resultat_semestre",
      "modele_import", "modele_colonne", "fichier_document", "campagne_saisie", "generation_modele", "importation", "ligne_importation", "anomalie_import", "rapport_import", "version_soumission",
      "validation", "demande_correction", "autorisation_exceptionnelle", "deliberation", "participation_jury", "decision_deliberation", "releve_notes", "journal_audit",
      "type_demande", "modele_demande", "demande_etudiant", "affectation_demande", "historique_statut_demande", "echange_demande", "piece_jointe_demande", "decision_demande", "accuse_reception", "verification_piece", "notification",
      "espace_communication_departement", "message", "participation_espace");

  private final JdbcTemplate jdbc;
  public AdministrationController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  @GetMapping("/resources")
  public List<Map<String, String>> resources() {
    return RESOURCES.stream().sorted().map(name -> Map.of("name", name, "label", name.replace('_', ' '))).toList();
  }

  @GetMapping("/{resource}/columns")
  public List<Map<String, Object>> columns(@PathVariable String resource) {
    verify(resource);
    String passwordFilter = "utilisateur".equals(resource) ? " and column_name <> 'mot_de_passe_hash'" : "";
    return jdbc.queryForList("select column_name as name, data_type as type, is_nullable = 'YES' as nullable, column_default as default_value from information_schema.columns where table_schema = current_schema() and table_name = ?" + passwordFilter + " order by ordinal_position", resource);
  }

  @GetMapping("/{resource}")
  public List<Map<String, Object>> list(@PathVariable String resource, @RequestParam(defaultValue = "100") int limit) {
    verify(resource);
    if ("utilisateur".equals(resource)) {
      return jdbc.queryForList("""
          select id, enseignant_id, etudiant_id, login, email, statut, derniere_connexion
          from utilisateur order by id desc limit ?
          """, Math.min(Math.max(limit, 1), 500));
    }
    return jdbc.queryForList("select * from " + resource + " order by id desc limit ?", Math.min(Math.max(limit, 1), 500));
  }

  @PostMapping("/{resource}")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(
      @PathVariable String resource, @RequestBody Map<String, Object> values, Authentication authentication) {
    verify(resource);
    verifyWritable(resource);
    var safe = safeValues(resource, values, true);
    if (safe.isEmpty()) throw badRequest("Aucune donnée valide à enregistrer.");
    var columns = String.join(", ", safe.keySet());
    var placeholders = String.join(", ", safe.keySet().stream().map(key -> "?").toList());
    jdbc.update("insert into " + resource + " (" + columns + ") values (" + placeholders + ")", safe.values().toArray());
    audit(authentication, "ADMIN_REFERENTIEL_CREATE", resource, null, "Création dans " + resource);
    return Map.of("status", "created");
  }

  @PutMapping("/{resource}/{id}")
  public Map<String, Object> update(
      @PathVariable String resource,
      @PathVariable UUID id,
      @RequestBody Map<String, Object> values,
      Authentication authentication) {
    verify(resource);
    verifyWritable(resource);
    var safe = safeValues(resource, values, false);
    if (safe.isEmpty()) throw badRequest("Aucune donnée modifiable fournie.");
    var assignments = String.join(", ", safe.keySet().stream().map(key -> key + " = ?").toList());
    var args = new java.util.ArrayList<>(safe.values()); args.add(id);
    if (jdbc.update("update " + resource + " set " + assignments + " where id = ?", args.toArray()) == 0) throw notFound(resource, id);
    audit(authentication, "ADMIN_REFERENTIEL_UPDATE", resource, id, "Mise à jour dans " + resource);
    return Map.of("status", "updated");
  }

  @DeleteMapping("/{resource}/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable String resource, @PathVariable UUID id, Authentication authentication) {
    verify(resource);
    verifyWritable(resource);
    if (jdbc.update("delete from " + resource + " where id = ?", id) == 0) throw notFound(resource, id);
    audit(authentication, "ADMIN_REFERENTIEL_DELETE", resource, id, "Suppression dans " + resource);
  }

  private void audit(Authentication authentication, String action, String resource, UUID objectId, String motif) {
    if (authentication == null) return;
    UUID actorId = jdbc.query(
        "select id from utilisateur where login = ?",
        rs -> rs.next() ? (UUID) rs.getObject(1) : null,
        authentication.getName());
    if (actorId != null) {
      jdbc.update(
          "insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif) values (?, ?, ?, ?, ?)",
          actorId, action, resource, objectId, motif);
    }
  }

  private Map<String, Object> safeValues(String resource, Map<String, Object> input, boolean insert) {
    var known = jdbc.queryForList("select column_name from information_schema.columns where table_schema = current_schema() and table_name = ?", String.class, resource);
    var values = new LinkedHashMap<String, Object>();
    input.forEach((key, value) -> {
      if (!"id".equals(key) && known.contains(key) && IDENTIFIER.matcher(key).matches() && value != null) values.put(key, value);
    });
    return values;
  }

  private void verify(String resource) { if (!RESOURCES.contains(resource)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ressource inconnue."); }
  private void verifyWritable(String resource) {
    if ("utilisateur".equals(resource) || "utilisateur_role".equals(resource)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Utilisez les opérations sécurisées de gestion des comptes.");
    }
    if ("journal_audit".equals(resource)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Le journal d’audit est en lecture seule.");
    }
  }
  private ResponseStatusException notFound(String resource, UUID id) { return new ResponseStatusException(HttpStatus.NOT_FOUND, resource + " " + id + " introuvable."); }
  private ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
