package ml.eniabt.si.dashboard;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class DashboardController {
  private final JdbcTemplate jdbc;

  public DashboardController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

  @GetMapping("/dashboard")
  public Map<String, Object> dashboard() {
    return Map.of(
        "academicYear", one("select coalesce(max(libelle) filter (where statut = 'OUVERTE'), max(libelle), '') from annee_academique"),
        "students", count("etudiant"),
        "teachers", count("enseignant"),
        "programmes", count("programme_pedagogique where statut = 'ACTIF'"),
        "plannedCourses", count("seance_cours where statut = 'PLANIFIEE'"),
        "agenda", upcomingAgenda());
  }

  @GetMapping("/referentiel/departements")
  public List<Map<String, Object>> departments() {
    return jdbc.queryForList("select id, code, libelle, actif from departement order by libelle");
  }

  @GetMapping("/referentiel/programmes")
  public List<Map<String, Object>> programmes() {
    return jdbc.queryForList("select p.id, p.code, p.version, p.statut, f.libelle as filiere, c.libelle as classe from programme_pedagogique p join filiere f on f.id=p.filiere_id join classe c on c.id=p.classe_id order by p.code");
  }

  @GetMapping("/etudiants")
  public List<Map<String, Object>> students() {
    return jdbc.queryForList("select id, matricule, nom, prenoms, email, statut from etudiant order by nom, prenoms");
  }

  @GetMapping("/agenda")
  public List<Map<String, Object>> agenda() { return upcomingAgenda(); }

  private List<Map<String, Object>> upcomingAgenda() {
    return jdbc.queryForList("""
        select s.id, s.date_seance as date, c.heure_debut as start_time, c.heure_fin as end_time,
               ec.intitule as title, p.libelle as promotion, sa.nom as room,
               e.nom || ' ' || e.prenoms as teacher, s.type_seance as type, s.statut
        from seance_cours s join creneau_horaire c on c.id=s.creneau_id
        join element_constitutif ec on ec.id=s.element_constitutif_id
        join promotion p on p.id=s.promotion_id join salle sa on sa.id=s.salle_id
        join enseignant e on e.id=s.enseignant_id
        where s.date_seance >= current_date order by s.date_seance, c.heure_debut limit 10
        """);
  }

  private long count(String table) { return jdbc.queryForObject("select count(*) from " + table, Long.class); }
  private String one(String sql) { return jdbc.queryForObject(sql, String.class); }
}
