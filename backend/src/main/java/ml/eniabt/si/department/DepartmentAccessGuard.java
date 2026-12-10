package ml.eniabt.si.department;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class DepartmentAccessGuard {
  private final JdbcTemplate jdbc;

  public DepartmentAccessGuard(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void verify(UUID departmentId, Authentication authentication) {
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    if (authentication.getAuthorities().stream()
        .anyMatch(authority -> "ADMIN".equals(authority.getAuthority()))) {
      return;
    }
    Integer permitted = jdbc.queryForObject("""
        select count(*) from responsabilite_departement rd
        join utilisateur u on u.id = rd.utilisateur_id
        where u.login = ? and rd.departement_id = ? and rd.statut = 'ACTIVE'
          and rd.date_debut <= current_date and (rd.date_fin is null or rd.date_fin >= current_date)
        """, Integer.class, authentication.getName(), departmentId);
    if (permitted == null || permitted == 0) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès non autorisé à ce département.");
    }
  }
}
