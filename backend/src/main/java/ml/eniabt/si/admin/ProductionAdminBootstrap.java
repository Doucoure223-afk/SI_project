package ml.eniabt.si.admin;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.EmptyResultDataAccessException;

@Component
@Profile("production")
public class ProductionAdminBootstrap implements ApplicationRunner {
  private static final String DEMO_PASSWORD_HASH = "{noop}change-me";

  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;
  private final String initialPassword;

  public ProductionAdminBootstrap(
      JdbcTemplate jdbc,
      PasswordEncoder passwordEncoder,
      @Value("${app.bootstrap.admin-password:}") String initialPassword) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
    this.initialPassword = initialPassword;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    String passwordHash;
    try {
      passwordHash = jdbc.queryForObject(
          "select mot_de_passe_hash from utilisateur where login = 'admin'", String.class);
    } catch (EmptyResultDataAccessException error) {
      throw new IllegalStateException(
          "Le compte administrateur doit être provisionné avant le démarrage.", error);
    }
    if (DEMO_PASSWORD_HASH.equals(passwordHash)) {
      if (initialPassword == null || initialPassword.isBlank()) {
        throw new IllegalStateException(
            "BOOTSTRAP_ADMIN_PASSWORD est requis pour remplacer le mot de passe de démonstration.");
      }
      AccountProvisioningPolicy.initialPassword(initialPassword);
      UUID adminId = jdbc.queryForObject(
          "select id from utilisateur where login = 'admin'", UUID.class);
      if (jdbc.update("update utilisateur set mot_de_passe_hash = ? where id = ? and mot_de_passe_hash = ?",
          passwordEncoder.encode(initialPassword), adminId, DEMO_PASSWORD_HASH) != 1) {
        throw new IllegalStateException("Le compte administrateur a changé pendant son initialisation.");
      }
      jdbc.update("""
          insert into journal_audit (utilisateur_id, action, objet_type, objet_id, motif)
          values (?, 'PRODUCTION_ADMIN_BOOTSTRAPPED', 'utilisateur', ?,
                  'Mot de passe initial remplacé depuis la configuration de déploiement')
          """, adminId, adminId);
    } else if (passwordHash.startsWith("{noop}")) {
      throw new IllegalStateException("Les mots de passe en clair sont interdits en production.");
    }
  }
}
