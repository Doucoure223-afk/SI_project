package ml.eniabt.si.department;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Departmental academic steering indicators and server-paginated student lists (PA-03). */
@RestController
@RequestMapping("/api/departements/{departmentId}/pilotage")
public class DepartmentPilotageController {
  private final JdbcTemplate jdbc;
  private final DepartmentAccessGuard accessGuard;

  public DepartmentPilotageController(JdbcTemplate jdbc, DepartmentAccessGuard accessGuard) {
    this.jdbc = jdbc;
    this.accessGuard = accessGuard;
  }

  @GetMapping("/effectifs")
  public Map<String, Object> headcounts(
      @PathVariable UUID departmentId,
      @RequestParam(required = false) UUID anneeId,
      @RequestParam(required = false) UUID filiereId,
      @RequestParam(required = false) UUID classeId,
      @RequestParam(required = false) String statut,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    String effectiveStatus = (statut == null || statut.isBlank()) ? "VALIDEE" : statut.trim().toUpperCase();

    var filters = new StringBuilder(" where f.departement_id = ? and et.statut = 'ACTIF' and ip.statut = ? ");
    var args = new ArrayList<Object>(List.of(departmentId, effectiveStatus));
    if (anneeId != null) {
      filters.append(" and pr.annee_id = ? ");
      args.add(anneeId);
    }
    if (filiereId != null) {
      filters.append(" and f.id = ? ");
      args.add(filiereId);
    }
    if (classeId != null) {
      filters.append(" and pr.classe_id = ? ");
      args.add(classeId);
    }

    String baseJoin = """
        from inscription_pedagogique ip
        join etudiant et on et.id = ip.etudiant_id
        join promotion pr on pr.id = ip.promotion_id
        join classe c on c.id = pr.classe_id
        join annee_academique ay on ay.id = pr.annee_id
        join programme_pedagogique pp on pp.id = ip.programme_id
        join filiere f on f.id = pp.filiere_id
        left join parcours pa on pa.id = coalesce(pr.parcours_id, pp.parcours_id)
        left join affectation_classe ac on ac.inscription_id = ip.id and ac.date_fin is null
        left join affectation_groupe ag on ag.affectation_classe_id = ac.id and ag.date_fin is null
        left join groupe_pedagogique gp on gp.id = ag.groupe_id
        """;

    Integer totalActifs = jdbc.queryForObject(
        "select count(distinct ip.etudiant_id) " + baseJoin + filters,
        Integer.class, args.toArray());

    Integer dossiersIncomplets = jdbc.queryForObject("""
        select count(distinct et.id)
        from etudiant et
        join inscription_pedagogique ip on ip.etudiant_id = et.id
        join programme_pedagogique pp on pp.id = ip.programme_id
        join filiere f on f.id = pp.filiere_id
        where f.departement_id = ? and et.statut = 'ACTIF' and ip.statut = 'BROUILLON'
          and not exists (
            select 1 from inscription_pedagogique ip2
            join promotion pr2 on pr2.id = ip2.promotion_id
            join annee_academique ay2 on ay2.id = pr2.annee_id
            where ip2.etudiant_id = et.id and ip2.statut = 'VALIDEE' and ay2.statut = 'OUVERTE'
          )
        """, Integer.class, departmentId);

    var byFiliere = jdbc.queryForList(
        "select f.id, f.code, f.libelle as label, count(distinct ip.etudiant_id) as total "
            + baseJoin + filters + " group by f.id, f.code, f.libelle order by f.libelle",
        args.toArray());

    var byClasse = jdbc.queryForList(
        "select c.id, c.code, c.libelle as label, c.niveau, count(distinct ip.etudiant_id) as total "
            + baseJoin + filters + " group by c.id, c.code, c.libelle, c.niveau order by c.niveau, c.code",
        args.toArray());

    var byGroupe = jdbc.queryForList(
        "select coalesce(gp.code, 'NON_AFFECTE') as code, coalesce(gp.libelle, 'Non affecté') as label, count(distinct ip.etudiant_id) as total "
            + baseJoin + filters + " group by gp.code, gp.libelle order by code",
        args.toArray());

    var evolutionAnnuelle = jdbc.queryForList("""
        select ay.id, ay.libelle as annee, count(distinct ip.etudiant_id) as total
        from inscription_pedagogique ip
        join etudiant et on et.id = ip.etudiant_id
        join promotion pr on pr.id = ip.promotion_id
        join annee_academique ay on ay.id = pr.annee_id
        join programme_pedagogique pp on pp.id = ip.programme_id
        join filiere f on f.id = pp.filiere_id
        where f.departement_id = ? and et.statut = 'ACTIF' and ip.statut = 'VALIDEE'
        group by ay.id, ay.libelle, ay.date_debut
        order by ay.date_debut desc
        """, departmentId);

    var result = new LinkedHashMap<String, Object>();
    result.put("totalActifs", totalActifs == null ? 0 : totalActifs);
    result.put("dossiersIncomplets", dossiersIncomplets == null ? 0 : dossiersIncomplets);
    result.put("statutFiltre", effectiveStatus);
    result.put("parFiliere", byFiliere);
    result.put("parClasse", byClasse);
    result.put("parGroupe", byGroupe);
    result.put("evolutionAnnuelle", evolutionAnnuelle);
    return result;
  }

  @GetMapping("/etudiants")
  public Map<String, Object> students(
      @PathVariable UUID departmentId,
      @RequestParam(required = false) UUID anneeId,
      @RequestParam(required = false) UUID filiereId,
      @RequestParam(required = false) UUID classeId,
      @RequestParam(required = false) UUID groupeId,
      @RequestParam(required = false) String statut,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    int safePage = Math.max(page, 0);
    int safeSize = Math.min(Math.max(size, 1), 100);

    var where = new StringBuilder(" where f.departement_id = ? ");
    var args = new ArrayList<Object>(List.of(departmentId));
    if (anneeId != null) { where.append(" and pr.annee_id = ? "); args.add(anneeId); }
    if (filiereId != null) { where.append(" and f.id = ? "); args.add(filiereId); }
    if (classeId != null) { where.append(" and pr.classe_id = ? "); args.add(classeId); }
    if (groupeId != null) { where.append(" and gp.id = ? "); args.add(groupeId); }
    if (statut != null && !statut.isBlank()) { where.append(" and ip.statut = ? "); args.add(statut.trim().toUpperCase()); }
    if (q != null && !q.isBlank()) {
      where.append(" and (lower(et.matricule) like ? or lower(et.nom) like ? or lower(et.prenoms) like ?) ");
      String pattern = "%" + q.trim().toLowerCase() + "%";
      args.add(pattern); args.add(pattern); args.add(pattern);
    }

    String fromSql = """
        from inscription_pedagogique ip
        join etudiant et on et.id = ip.etudiant_id
        join promotion pr on pr.id = ip.promotion_id
        join annee_academique ay on ay.id = pr.annee_id
        join classe c on c.id = pr.classe_id
        join programme_pedagogique pp on pp.id = ip.programme_id
        join filiere f on f.id = pp.filiere_id
        left join parcours pa on pa.id = coalesce(pr.parcours_id, pp.parcours_id)
        left join affectation_classe ac on ac.inscription_id = ip.id and ac.date_fin is null
        left join affectation_groupe ag on ag.affectation_classe_id = ac.id and ag.date_fin is null
        left join groupe_pedagogique gp on gp.id = ag.groupe_id
        """;

    Integer total = jdbc.queryForObject("select count(*) " + fromSql + where, Integer.class, args.toArray());
    var pagedArgs = new ArrayList<Object>(args);
    pagedArgs.add(safeSize);
    pagedArgs.add(safePage * safeSize);

    var items = jdbc.queryForList("""
        select ip.id as inscription_id, ip.numero_inscription, ip.statut as statut_inscription,
               et.id as etudiant_id, et.matricule, et.nom, et.prenoms,
               ay.libelle as annee, f.libelle as filiere, pa.libelle as parcours,
               c.code as classe_code, c.libelle as classe, c.niveau,
               gp.code as groupe_code, pp.code as programme_code
        """ + fromSql + where + " order by ay.date_debut desc, et.nom, et.prenoms limit ? offset ?",
        pagedArgs.toArray());

    return Map.of("items", items, "total", total == null ? 0 : total, "page", safePage, "size", safeSize);
  }

  @GetMapping("/progression-notes")
  public Map<String, Object> gradeProgression(
      @PathVariable UUID departmentId,
      @RequestParam(required = false) UUID campagneId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size,
      Authentication authentication) {
    accessGuard.verify(departmentId, authentication);
    int safePage = Math.max(page, 0);
    int safeSize = Math.min(Math.max(size, 1), 100);

    var where = new StringBuilder(" where f.departement_id = ? ");
    var args = new ArrayList<Object>(List.of(departmentId));
    if (campagneId != null) {
      where.append(" and latest_sub.campagne_id = ? ");
      args.add(campagneId);
    }

    String fromSql = """
        from evaluation ev
        join affectation_enseignement ae on ae.id = ev.affectation_id
        join enseignant ens on ens.id = ae.enseignant_id
        join ue_element uel on uel.id = ae.ue_element_id
        join element_constitutif ec on ec.id = uel.ec_id
        join programme_ue pu on pu.id = uel.programme_ue_id
        join programme_pedagogique pp on pp.id = pu.programme_id
        join filiere f on f.id = pp.filiere_id
        left join lateral (
          select sn.statut, sn.campagne_id, sn.date_soumission
          from soumission_note sn
          where sn.evaluation_id = ev.id
          order by sn.date_soumission desc
          limit 1
        ) latest_sub on true
        """;

    Integer total = jdbc.queryForObject("select count(*) " + fromSql + where, Integer.class, args.toArray());
    var pagedArgs = new ArrayList<Object>(args);
    pagedArgs.add(safeSize);
    pagedArgs.add(safePage * safeSize);

    var items = jdbc.queryForList("""
        select ev.id as evaluation_id, ev.libelle as evaluation_libelle, ev.date_evaluation,
               ec.code_ec, ec.intitule as ec_intitule, pp.code as programme_code,
               ens.nom || ' ' || ens.prenoms as enseignant,
               coalesce(latest_sub.statut, 'NON_SOUMISE') as statut_soumission,
               (select count(distinct iec.id)
                from inscription_ec iec
                join inscription_pedagogique ip on ip.id = iec.inscription_id
                where iec.ue_element_id = uel.id and iec.statut = 'INSCRITE' and ip.statut = 'VALIDEE') as attendus,
               (select count(distinct n.id)
                from note n
                where n.evaluation_id = ev.id) as recus,
               (select count(distinct abs.id)
                from absence_evaluation abs
                where abs.evaluation_id = ev.id and abs.statut = 'JUSTIFIEE') as absences_justifiees
        """ + fromSql + where + " order by ev.date_evaluation desc, ec.code_ec limit ? offset ?",
        pagedArgs.toArray());

    return Map.of("items", items, "total", total == null ? 0 : total, "page", safePage, "size", safeSize);
  }
}
