package ml.eniabt.si.teacher;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class TeacherAccessGuard {
  private final JdbcTemplate jdbc;

  public TeacherAccessGuard(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public UUID teacherId(Authentication authentication) {
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    if (authentication.getAuthorities().stream()
        .noneMatch(authority -> "ENSEIGNANT".equals(authority.getAuthority()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Le rôle enseignant est requis.");
    }
    UUID teacherId = jdbc.query("""
        select e.id from utilisateur u
        join enseignant e on e.id = u.enseignant_id
        where u.login = ? and u.statut = 'ACTIF' and e.statut = 'ACTIF'
        """, rs -> rs.next() ? (UUID) rs.getObject(1) : null, authentication.getName());
    if (teacherId == null) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Aucune fiche enseignant active n’est liée à ce compte.");
    }
    return teacherId;
  }
}
